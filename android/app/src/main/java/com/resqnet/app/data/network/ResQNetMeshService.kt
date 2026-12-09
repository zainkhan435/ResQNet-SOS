package com.resqnet.app.data.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.resqnet.app.MainActivity
import com.resqnet.app.R
import com.resqnet.app.ResQNetApplication
import com.resqnet.app.data.local.SosEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ResQNetMeshService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): ResQNetMeshService = this@ResQNetMeshService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val app = application as ResQNetApplication
        val controller = app.container.meshController
        val repo = app.container.repository

        controller.initialize()
        controller.setForegroundServiceRunning(true)

        val notif = buildNotification(controller.transportState.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }

        serviceScope.launch {
            controller.transportState.collect { state ->
                updateNotification(state)
            }
        }

        serviceScope.launch {
            repo.incomingSosAlerts.collect { sos ->
                if (app.container.preferences.settings.value.notificationsEnabled) {
                    showEmergencyAlertNotification(sos)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        (application as? ResQNetApplication)?.container?.meshController?.refreshEnvironmentState()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        (application as? ResQNetApplication)?.container?.meshController?.setForegroundServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ResQNet Offline Radio",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Wi-Fi Direct and TCP emergency communication active"
        }
        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "ResQNet Incoming SOS Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts when an offline SOS arrives from a nearby peer"
        }
        mgr.createNotificationChannel(channel)
        mgr.createNotificationChannel(alertChannel)
    }

    private fun showEmergencyAlertNotification(sos: SosEntity) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            sos.id.hashCode(),
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("SOS [P${sos.priority}] ${sos.category.label} (${sos.peopleCount} affected)")
            .setContentText(sos.description)
            .setStyle(NotificationCompat.BigTextStyle().bigText(sos.description))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(ALERT_NOTIFICATION_BASE_ID + (sos.id.hashCode() and 0x7FFF), notif)
    }

    private fun updateNotification(state: MeshTransportState) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: MeshTransportState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val statusText = when {
            state.tcpConnectedPeers.isNotEmpty() ->
                "Connected to ${state.tcpConnectedPeers.size} peer(s) via Wi-Fi Direct"
            state.isGroupFormed ->
                "P2P Group active (${state.role.name}), opening TCP port 8888"
            state.isDiscovering ->
                "Scanning for nearby ResQNet devices..."
            !state.isWifiAdapterEnabled ->
                "Wi-Fi disabled — enable Wi-Fi for offline SOS"
            else ->
                "Offline SOS radio standby"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ResQNet Emergency Mesh Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "resqnet_mesh_channel"
        const val ALERT_CHANNEL_ID = "resqnet_sos_alert_channel"
        const val NOTIFICATION_ID = 4101
        const val ALERT_NOTIFICATION_BASE_ID = 4200

        fun start(context: Context) {
            val intent = Intent(context, ResQNetMeshService::class.java)
            context.startForegroundService(intent)
        }
    }
}

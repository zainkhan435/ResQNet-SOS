package com.resqnet.app.data.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.resqnet.app.MainActivity
import com.resqnet.app.R
import com.resqnet.app.ResQNetApplication
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.domain.model.BleEmergencyDetection
import com.resqnet.app.domain.model.SeverityCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResQNetMeshService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): ResQNetMeshService = this@ResQNetMeshService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
        val app = application as ResQNetApplication
        val controller = app.container.meshController
        val repo = app.container.repository

        controller.initialize()
        controller.setForegroundServiceRunning(true)
        controller.ensureBleMonitoringActive()
        serviceScope.launch { repo.syncActiveEmergencyBeacons() }

        val notif = buildForegroundNotification(controller.transportState.value)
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
                updateForegroundNotification(state)
            }
        }

        serviceScope.launch {
            controller.bleManager.emergencyDetections.collect { detection ->
                val cfg = app.container.preferences.settings.value
                if (cfg.notificationsEnabled && cfg.bleReceiveAlertsEnabled) {
                    showBleEmergencyAlertNotification(detection)
                }
            }
        }

        serviceScope.launch {
            repo.incomingSosAlerts.collect { sos ->
                val cfg = app.container.preferences.settings.value
                if (cfg.notificationsEnabled) {
                    val alreadyAlertedViaBle = repo.wasBeaconDetectedBeforeSos(sos.id)
                    showCompleteSosReceivedNotification(sos, quietUpdate = alreadyAlertedViaBle)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? ResQNetApplication
        app?.container?.meshController?.refreshEnvironmentState()
        app?.container?.meshController?.ensureBleMonitoringActive()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        (application as? ResQNetApplication)?.container?.meshController?.setForegroundServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val meshChannel = NotificationChannel(
            CHANNEL_ID,
            "ResQNet Offline Emergency Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps BLE emergency beacon detection and Wi-Fi Direct TCP relay active"
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val bleAlertChannel = NotificationChannel(
            BLE_ALERT_CHANNEL_ID,
            "ResQNet Urgent SOS Beacon Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Loud emergency sound and vibration when a nearby BLE SOS beacon is detected"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 450L, 150L, 450L, 150L, 650L)
            setSound(alarmSound, audioAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableLights(true)
        }

        val softReceivedChannel = NotificationChannel(
            COMPLETE_SOS_CHANNEL_ID,
            "ResQNet Complete SOS Saved",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Confirmation notification when the full SOS message is saved locally"
        }

        mgr.createNotificationChannel(meshChannel)
        mgr.createNotificationChannel(bleAlertChannel)
        mgr.createNotificationChannel(softReceivedChannel)
    }

    private fun showBleEmergencyAlertNotification(detection: BleEmergencyDetection) {
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_EMERGENCY_RECEIVE, true)
            putExtra(MainActivity.EXTRA_BEACON_TAG, detection.beaconTagHex)
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            detection.beaconTagHex.hashCode(),
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(detection.detectedAtMs))
        val prioLabel = SeverityCalculator.labelForPriority(detection.priority)
        val relayHint = if (detection.isRelayed) " • Relayed (TTL ${detection.ttl})" else ""

        val expandedBody = buildString {
            appendLine("Someone nearby is requesting emergency assistance.")
            appendLine()
            appendLine("A nearby emergency has been detected.")
            appendLine("Tap to open ResQNet and receive the complete SOS message.")
            appendLine()
            append("Category: ${detection.category.label} • Priority: P${detection.priority} ($prioLabel)$relayHint\n")
            append("Beacon: ${detection.senderTag} • Detected: $timeStr")
        }

        val notif = NotificationCompat.Builder(this, BLE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🚨 RESQNET EMERGENCY ALERT")
            .setContentText("Someone nearby is requesting emergency assistance (${detection.category.label} P${detection.priority}).")
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(longArrayOf(0L, 450L, 150L, 450L, 150L, 650L))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(BLE_NOTIFICATION_BASE_ID + (detection.beaconTagHex.hashCode() and 0x7FFF), notif)
        triggerSosVibrationPulse()
    }

    @Suppress("DEPRECATION")
    private fun triggerSosVibrationPulse() {
        runCatching {
            val pattern = longArrayOf(0L, 400L, 120L, 400L, 120L, 600L)
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
    }

    private fun showCompleteSosReceivedNotification(sos: SosEntity, quietUpdate: Boolean) {
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_SOS_ID, sos.id)
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            sos.id.hashCode(),
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val channelId = if (quietUpdate) COMPLETE_SOS_CHANNEL_ID else BLE_ALERT_CHANNEL_ID
        val title = if (quietUpdate) {
            "Complete SOS Saved [P${sos.priority}] ${sos.category.label}"
        } else {
            "🚨 RESQNET EMERGENCY ALERT • [P${sos.priority}] ${sos.category.label}"
        }
        val body = "${sos.senderName ?: sos.originDeviceId} (${sos.peopleCount} affected): ${sos.description}"

        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (quietUpdate) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSilent(quietUpdate)
            .setContentIntent(openAppIntent)
            .build()

        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(ALERT_NOTIFICATION_BASE_ID + (sos.id.hashCode() and 0x7FFF), notif)
    }

    private fun updateForegroundNotification(state: MeshTransportState) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIFICATION_ID, buildForegroundNotification(state))
    }

    private fun buildForegroundNotification(state: MeshTransportState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val statusText = when {
            state.bleDetectedBeacons.isNotEmpty() ->
                "${state.bleDetectedBeacons.size} nearby emergency beacon(s) detected — tap to receive"
            state.tcpConnectedPeers.isNotEmpty() ->
                "Connected to ${state.tcpConnectedPeers.size} peer(s) • Offline relay active"
            state.activeBroadcastBeaconCount > 0 && state.isBleAdvertising ->
                "Broadcasting ${state.activeBroadcastBeaconCount} SOS BLE beacon(s)"
            state.isBleScanning ->
                "BLE emergency monitor ON • Wi-Fi Direct standby"
            !state.isWifiAdapterEnabled ->
                "Wi-Fi disabled — enable Wi-Fi for full SOS transfer"
            else ->
                "Offline SOS radio & BLE monitor standby"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ResQNet Emergency Protection")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "resqnet_mesh_channel"
        const val BLE_ALERT_CHANNEL_ID = "resqnet_emergency_beacon_channel_v2"
        const val COMPLETE_SOS_CHANNEL_ID = "resqnet_complete_sos_channel"
        const val NOTIFICATION_ID = 4101
        const val ALERT_NOTIFICATION_BASE_ID = 4200
        const val BLE_NOTIFICATION_BASE_ID = 4500

        fun start(context: Context) {
            val intent = Intent(context, ResQNetMeshService::class.java)
            context.startForegroundService(intent)
        }
    }
}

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
import com.resqnet.app.ResQNetFlutterActivity
import com.resqnet.app.data.local.ChatMessageEntity
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.BleEmergencyBeaconCodec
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
import java.util.concurrent.ConcurrentHashMap

class ResQNetMeshService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): ResQNetMeshService = this@ResQNetMeshService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val silencedKeys = ConcurrentHashMap.newKeySet<String>()
    private val notifiedKeys = ConcurrentHashMap.newKeySet<String>()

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

        serviceScope.launch {
            repo.incomingNormalMessages.collect { msg ->
                val cfg = app.container.preferences.settings.value
                if (cfg.notificationsEnabled) {
                    showNormalMessageNotification(msg)
                }
            }
        }

        // Disaster Mode adaptive heartbeat + missing device monitor loop
        serviceScope.launch {
            while (true) {
                val cfg = app.container.preferences.settings.value
                val battery = com.resqnet.app.util.LocationHelper.getBatteryPercentage(this@ResQNetMeshService)
                if (cfg.disasterModeEnabled) {
                    val loc = com.resqnet.app.util.LocationHelper.getBestLastKnownLocation(this@ResQNetMeshService)
                    repo.broadcastHeartbeat(loc, battery)
                    val missingList = repo.checkMissingDevices()
                    missingList.forEach { missing ->
                        if (cfg.notificationsEnabled) {
                            showMissingDeviceNotification(missing.deviceId, missing.displayName, missing.lastLat, missing.lastLng)
                        }
                    }
                    kotlinx.coroutines.delay(if ((battery ?: 50) <= 20) 60_000L else 30_000L)
                } else {
                    kotlinx.coroutines.delay(60_000L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_SILENCE_ALERT) {
            val sosId = intent.getStringExtra(MainActivity.EXTRA_SOS_ID)
            val beaconTag = intent.getStringExtra(MainActivity.EXTRA_BEACON_TAG)
            silenceEmergencyAlert(sosId, beaconTag)
            return START_STICKY
        }
        if (action == ACTION_ACKNOWLEDGE_SOS) {
            val sosId = intent.getStringExtra(MainActivity.EXTRA_SOS_ID)
            val beaconTag = intent.getStringExtra(MainActivity.EXTRA_BEACON_TAG)
            silenceEmergencyAlert(sosId, beaconTag)
            if (!sosId.isNullOrBlank()) {
                val repo = (application as? ResQNetApplication)?.container?.repository
                serviceScope.launch {
                    repo?.sendAcknowledgement(sosId, AckStatus.RESPONDER_ACK, "Acknowledged from alert")
                }
            }
            return START_STICKY
        }
        val app = application as? ResQNetApplication
        app?.container?.meshController?.refreshEnvironmentState()
        app?.container?.meshController?.ensureBleMonitoringActive()
        return START_STICKY
    }

    fun silenceEmergencyAlert(sosId: String?, beaconTag: String?) {
        stopVibrationNow()
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!beaconTag.isNullOrBlank()) {
            silencedKeys.add("BLE:$beaconTag")
            mgr.cancel(BLE_NOTIFICATION_BASE_ID + (beaconTag.hashCode() and 0x7FFF))
        }
        if (!sosId.isNullOrBlank()) {
            silencedKeys.add("SOS:$sosId")
            val derivedTag = BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId)
            silencedKeys.add("BLE:$derivedTag")
            mgr.cancel(ALERT_NOTIFICATION_BASE_ID + (sosId.hashCode() and 0x7FFF))
            mgr.cancel(BLE_NOTIFICATION_BASE_ID + (derivedTag.hashCode() and 0x7FFF))
        }
    }

    @Suppress("DEPRECATION")
    private fun stopVibrationNow() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        }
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

        val normalMsgChannel = NotificationChannel(
            NORMAL_MESSAGE_CHANNEL_ID,
            "ResQNet Messages & Wi-Fi Direct",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Normal message & Wi-Fi Direct emergency text notifications without SOS alarm vibration"
            enableVibration(false)
        }

        mgr.createNotificationChannel(meshChannel)
        mgr.createNotificationChannel(bleAlertChannel)
        mgr.createNotificationChannel(softReceivedChannel)
        mgr.createNotificationChannel(normalMsgChannel)
    }

    private fun showBleEmergencyAlertNotification(detection: BleEmergencyDetection) {
        val key = "BLE:${detection.beaconTagHex}"
        if (silencedKeys.contains(key) || !notifiedKeys.add(key)) {
            return
        }
        val tapIntent = Intent(this, ResQNetFlutterActivity::class.java).apply {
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
            .setOnlyAlertOnce(true)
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
        if (sos.alertSilenced || silencedKeys.contains("SOS:${sos.id}") || !notifiedKeys.add("SOS:${sos.id}")) {
            return
        }
        val tapIntent = Intent(this, ResQNetFlutterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_SOS_ID, sos.id)
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            sos.id.hashCode(),
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val ackServiceIntent = Intent(this, ResQNetMeshService::class.java).apply {
            action = ACTION_ACKNOWLEDGE_SOS
            putExtra(MainActivity.EXTRA_SOS_ID, sos.id)
            putExtra(MainActivity.EXTRA_BEACON_TAG, BleEmergencyBeaconCodec.deriveBeaconTagHex(sos.id))
        }
        val ackPending = PendingIntent.getService(
            this,
            (sos.id.hashCode() xor 0x5A5A),
            ackServiceIntent,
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
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setSilent(quietUpdate)
            .addAction(0, "Acknowledge & Silence", ackPending)
            .setContentIntent(openAppIntent)
            .build()

        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(ALERT_NOTIFICATION_BASE_ID + (sos.id.hashCode() and 0x7FFF), notif)
    }

    private fun showNormalMessageNotification(msg: ChatMessageEntity) {
        if (!notifiedKeys.add("MSG:${msg.messageId}")) return
        val tapIntent = Intent(this, ResQNetFlutterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, 2)
        }
        val openPending = PendingIntent.getActivity(
            this,
            msg.messageId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val isWifiEmergency = msg.channelType == "WIFI_DIRECT_EMERGENCY"
        val title = if (isWifiEmergency) {
            "Wi-Fi Direct Emergency • ${msg.senderName ?: msg.senderDeviceId}"
        } else {
            "New Offline Message • ${msg.senderName ?: msg.senderDeviceId}"
        }
        val body = msg.textBody?.takeIf { it.isNotBlank() } ?: "Received ${msg.contentType.lowercase()}"
        val notif = NotificationCompat.Builder(this, NORMAL_MESSAGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(MSG_NOTIFICATION_BASE_ID + (msg.messageId.hashCode() and 0x7FFF), notif)
    }

    private fun showMissingDeviceNotification(deviceId: String, displayName: String, lat: Double?, lng: Double?) {
        val locInfo = if (lat != null && lng != null) {
            "Last known GPS: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}."
        } else {
            "Last known location unavailable."
        }
        val body = "EMERGENCY: Previously detected ResQNet device ($displayName) is no longer reachable. $locInfo Please investigate if safe."
        val notif = NotificationCompat.Builder(this, BLE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🚨 MISSING DEVICE DETECTED: $displayName")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(MISSING_NOTIFICATION_BASE_ID + (deviceId.hashCode() and 0x7FFF), notif)
    }

    private fun updateForegroundNotification(state: MeshTransportState) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIFICATION_ID, buildForegroundNotification(state))
    }

    private fun buildForegroundNotification(state: MeshTransportState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, ResQNetFlutterActivity::class.java),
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
        const val NORMAL_MESSAGE_CHANNEL_ID = "resqnet_normal_messages_channel"
        const val NOTIFICATION_ID = 4101
        const val ALERT_NOTIFICATION_BASE_ID = 4200
        const val BLE_NOTIFICATION_BASE_ID = 4500
        const val MISSING_NOTIFICATION_BASE_ID = 4700
        const val MSG_NOTIFICATION_BASE_ID = 4900
        const val ACTION_SILENCE_ALERT = "com.resqnet.app.ACTION_SILENCE_ALERT"
        const val ACTION_ACKNOWLEDGE_SOS = "com.resqnet.app.ACTION_ACKNOWLEDGE_SOS"
        const val EXTRA_OPEN_TAB = "extra_open_tab"

        fun start(context: Context) {
            val intent = Intent(context, ResQNetMeshService::class.java)
            context.startForegroundService(intent)
        }

        fun silenceAlert(context: Context, sosId: String?, beaconTag: String?) {
            val intent = Intent(context, ResQNetMeshService::class.java).apply {
                action = ACTION_SILENCE_ALERT
                putExtra(MainActivity.EXTRA_SOS_ID, sosId)
                putExtra(MainActivity.EXTRA_BEACON_TAG, beaconTag)
            }
            runCatching { context.startService(intent) }
        }
    }
}

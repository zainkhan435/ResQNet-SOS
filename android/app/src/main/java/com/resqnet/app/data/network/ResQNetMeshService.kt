package com.resqnet.app.data.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.p2p.WifiP2pInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.resqnet.app.MainActivity
import com.resqnet.app.R
import com.resqnet.app.ResQNetApplication
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ResQNetMeshService : Service(), MeshTransportBridge {

    inner class LocalBinder : Binder() {
        fun getService(): ResQNetMeshService = this@ResQNetMeshService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var wifiDirectManager: WifiDirectManager
    private lateinit var tcpEngine: TcpTransportEngine

    private val _transportState = MutableStateFlow(MeshTransportState())
    override val transportState: StateFlow<MeshTransportState> = _transportState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val app = application as ResQNetApplication
        val repo = app.container.repository

        tcpEngine = TcpTransportEngine(
            deviceIdProvider = { app.container.preferences.settings.value.deviceId },
            displayNameProvider = { app.container.preferences.settings.value.displayName },
            knownIdsProvider = { repo.getRecentKnownIds() },
            onHandshakeSyncNeeded = { socketId, missingIds ->
                val messages = repo.getMessagesForSync(missingIds)
                messages.forEach { msg ->
                    tcpEngine.sendToSocket(socketId, msg)
                }
            }
        )

        wifiDirectManager = WifiDirectManager(
            context = this,
            onConnectionInfoUpdated = { info: WifiP2pInfo ->
                if (info.groupFormed) {
                    if (info.isGroupOwner) {
                        tcpEngine.startGroupOwnerServer()
                    } else {
                        val goHost = info.groupOwnerAddress?.hostAddress
                        if (!goHost.isNullOrBlank()) {
                            tcpEngine.connectToGroupOwner(goHost)
                        }
                    }
                } else {
                    tcpEngine.stopAllConnections()
                }
            },
            onDisconnected = {
                tcpEngine.stopAllConnections()
            }
        )

        wifiDirectManager.initialize()
        app.container.attachTransportService(this)

        serviceScope.launch {
            combine(wifiDirectManager.snapshot, tcpEngine.status) { p2p, tcp ->
                MeshTransportState(
                    isWifiP2pEnabled = p2p.isP2pEnabled,
                    isDiscovering = p2p.isDiscovering,
                    isGroupFormed = p2p.isGroupFormed,
                    role = when {
                        !p2p.isGroupFormed -> P2pConnectionRole.NONE
                        p2p.isGroupOwner -> P2pConnectionRole.GROUP_OWNER
                        else -> P2pConnectionRole.GROUP_CLIENT
                    },
                    groupOwnerIp = p2p.groupOwnerAddress,
                    thisDeviceName = p2p.thisDeviceName,
                    thisDeviceAddress = p2p.thisDeviceAddress,
                    discoveredPeers = p2p.peers,
                    tcpServerListening = tcp.serverListening,
                    tcpConnectedPeers = tcp.connectedPeers,
                    packetsSent = tcp.packetsSent,
                    packetsReceived = tcp.packetsReceived,
                    packetsForwarded = tcp.packetsForwarded,
                    lastTransportEvent = tcp.lastEvent.ifBlank { p2p.statusMessage },
                    lastError = tcp.lastError ?: p2p.lastError
                )
            }.collect { merged ->
                _transportState.value = merged
                updateNotification(merged)
            }
        }

        serviceScope.launch {
            tcpEngine.inboundPackets.collect { packet ->
                repo.onInboundProtocolMessage(packet.message, packet.fromSocketId, packet.fromIp)
            }
        }

        serviceScope.launch {
            repo.incomingSosAlerts.collect { sos ->
                showEmergencyAlertNotification(sos)
            }
        }

        val notif = buildNotification(_transportState.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        (application as? ResQNetApplication)?.container?.detachTransportService(this)
        tcpEngine.shutdown()
        wifiDirectManager.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun discoverPeers() = wifiDirectManager.discoverPeers()
    override fun stopDiscovery() = wifiDirectManager.stopDiscovery()
    override fun connectToPeer(address: String, preferGroupOwner: Boolean) =
        wifiDirectManager.connectToPeer(address, preferGroupOwner)
    override fun disconnectP2p() {
        tcpEngine.stopAllConnections()
        wifiDirectManager.disconnect()
    }
    override fun refreshConnectionInfo() = wifiDirectManager.requestConnectionInfoInternal()

    override fun broadcast(message: ProtocolMessage, excludeSocketId: String?, isForward: Boolean): Int =
        tcpEngine.broadcast(message, excludeSocketId = excludeSocketId, isForward = isForward)

    override fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean =
        tcpEngine.sendToSocket(socketId, message)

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
            .setContentTitle("SOS [P${sos.priority}] ${sos.category.name} (${sos.peopleCount} affected)")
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
                "P2P Group active (${state.role.name}), waiting for TCP socket"
            state.isDiscovering ->
                "Scanning for nearby ResQNet devices..."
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

package com.resqnet.app.data.network

import android.content.Context
import android.net.wifi.p2p.WifiP2pInfo
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MeshController(
    context: Context,
    private val preferences: AppPreferences,
    private val repositoryProvider: () -> ResQNetRepository
) : MeshTransportBridge {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _foregroundRunning = MutableStateFlow(false)
    private val _transportState = MutableStateFlow(MeshTransportState())
    override val transportState: StateFlow<MeshTransportState> = _transportState.asStateFlow()

    val tcpEngine: TcpTransportEngine = TcpTransportEngine(
        deviceIdProvider = { preferences.settings.value.deviceId },
        displayNameProvider = { preferences.settings.value.displayName },
        knownIdsProvider = { repositoryProvider().getRecentKnownIds() },
        onHandshakeSyncNeeded = { socketId, missingIds ->
            val messages = repositoryProvider().getMessagesForSync(missingIds)
            messages.forEach { msg ->
                tcpEngine.sendToSocket(socketId, msg)
            }
        },
        onRetryPendingNeeded = {
            repositoryProvider().retryPendingOutboundOverTcp()
        }
    )

    val bleManager: BleDiscoveryManager = BleDiscoveryManager(
        context = appContext,
        callsignProvider = { preferences.settings.value.displayName }
    )

    val wifiDirectManager: WifiDirectManager = WifiDirectManager(
        context = appContext,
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

    @Volatile
    private var initialized = false

    @Synchronized
    fun initialize() {
        if (initialized) {
            wifiDirectManager.refreshEnvironmentState()
            bleManager.refreshState()
            return
        }
        initialized = true
        wifiDirectManager.initialize()
        bleManager.refreshState()

        scope.launch {
            combine(
                wifiDirectManager.snapshot,
                tcpEngine.status,
                bleManager.snapshot,
                _foregroundRunning
            ) { p2p, tcp, ble, fgRunning ->
                MeshTransportState(
                    isWifiAdapterEnabled = p2p.isWifiAdapterEnabled,
                    isWifiP2pEnabled = p2p.isP2pEnabled,
                    isLocationServiceEnabled = p2p.isLocationServiceEnabled,
                    isP2pHardwareSupported = p2p.isP2pHardwareSupported,
                    isP2pChannelInitialized = p2p.isP2pChannelInitialized,
                    hasP2pPermissions = p2p.hasP2pPermissions,
                    hasLocationPermission = p2p.hasLocationPermission,
                    hasNotificationPermission = p2p.hasNotificationPermission,
                    isDiscovering = p2p.isDiscovering,
                    discoveryStatus = p2p.discoveryStatus,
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
                    lastTransportEvent = if (tcp.connectedPeers.isNotEmpty() || tcp.serverListening) {
                        tcp.lastEvent.ifBlank { p2p.statusMessage }
                    } else {
                        p2p.statusMessage
                    },
                    lastError = p2p.lastError ?: tcp.lastError,
                    lastFailureCode = p2p.lastFailureCode,
                    foregroundServiceRunning = fgRunning,
                    diagnosticLogs = p2p.diagnosticLogs,
                    bleSupported = ble.bleSupported,
                    isBluetoothEnabled = ble.isBluetoothEnabled,
                    hasBlePermissions = ble.hasBlePermissions,
                    isBleScanning = ble.isScanning,
                    isBleAdvertising = ble.isAdvertising,
                    blePeers = ble.peers,
                    bleStatusMessage = ble.statusMessage
                )
            }.collect { merged ->
                _transportState.value = merged
            }
        }

        scope.launch {
            tcpEngine.inboundPackets.collect { packet ->
                repositoryProvider().onInboundProtocolMessage(
                    packet.message,
                    packet.fromSocketId,
                    packet.fromIp
                )
            }
        }
    }

    fun setForegroundServiceRunning(running: Boolean) {
        _foregroundRunning.value = running
    }

    fun refreshEnvironmentState() {
        initialize()
        wifiDirectManager.refreshEnvironmentState()
        bleManager.refreshState()
    }

    override fun discoverPeers() {
        initialize()
        wifiDirectManager.discoverPeers()
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startDiscoveryAndBeacon()
        }
    }

    override fun refreshPeers() {
        initialize()
        wifiDirectManager.refreshPeers()
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startDiscoveryAndBeacon()
        }
    }

    override fun stopDiscovery() {
        wifiDirectManager.stopDiscovery()
        bleManager.stopAll()
    }

    override fun connectToPeer(address: String, preferGroupOwner: Boolean) {
        initialize()
        wifiDirectManager.connectToPeer(address, preferGroupOwner)
    }

    override fun disconnectP2p() {
        tcpEngine.stopAllConnections()
        wifiDirectManager.disconnect()
    }

    override fun refreshConnectionInfo() {
        initialize()
        wifiDirectManager.refreshEnvironmentState()
        wifiDirectManager.requestConnectionInfoInternal()
    }

    override fun broadcast(message: ProtocolMessage, excludeSocketId: String?, isForward: Boolean): Int =
        tcpEngine.broadcast(message, excludeSocketId = excludeSocketId, isForward = isForward)

    override fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean =
        tcpEngine.sendToSocket(socketId, message)
}

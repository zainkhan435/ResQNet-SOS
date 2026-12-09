package com.resqnet.app.data.network

import android.content.Context
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.BleBeaconBroadcastSpec
import com.resqnet.app.domain.model.BleEmergencyDetection
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.util.BatteryAndGeoHelper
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
    private val _autoTransferMessage = MutableStateFlow<String?>(null)
    private val _batteryOptIgnored = MutableStateFlow(true)
    private val _transportState = MutableStateFlow(MeshTransportState())
    override val transportState: StateFlow<MeshTransportState> = _transportState.asStateFlow()

    @Volatile
    private var lastAutoDiscoveryMs: Long = 0L

    @Volatile
    private var lastAutoConnectMs: Long = 0L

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
        deviceIdProvider = { preferences.settings.value.deviceId },
        emergencyAlertsEnabledProvider = {
            preferences.settings.value.bleDiscoveryEnabled &&
                preferences.settings.value.bleReceiveAlertsEnabled
        }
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
            _batteryOptIgnored.value = BatteryAndGeoHelper.isIgnoringBatteryOptimizations(appContext)
            return
        }
        initialized = true
        wifiDirectManager.initialize()
        bleManager.refreshState()
        _batteryOptIgnored.value = BatteryAndGeoHelper.isIgnoringBatteryOptimizations(appContext)
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startBackgroundMonitoring()
        }

        scope.launch {
            val baseRadio = combine(
                wifiDirectManager.snapshot,
                tcpEngine.status,
                bleManager.snapshot
            ) { p2p, tcp, ble -> Triple(p2p, tcp, ble) }

            val extras = combine(
                _foregroundRunning,
                _autoTransferMessage,
                _batteryOptIgnored
            ) { fg, autoMsg, batt -> Triple(fg, autoMsg, batt) }

            combine(baseRadio, extras) { (p2p, tcp, ble), (fgRunning, autoMsg, battOk) ->
                val resolvedAutoMsg = when {
                    tcp.connectedPeers.isNotEmpty() && ble.detectedEmergencies.isEmpty() -> null
                    tcp.connectedPeers.isNotEmpty() ->
                        "TCP linked (${tcp.connectedPeers.size} peer) — receiving complete SOS payload..."
                    else -> autoMsg
                }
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
                    bleDetectedBeacons = ble.detectedEmergencies,
                    activeBroadcastBeaconCount = ble.activeBeaconCount,
                    bleStatusMessage = ble.statusMessage,
                    autoTransferMessage = resolvedAutoMsg,
                    isBatteryOptimizationIgnored = battOk
                )
            }.collect { merged ->
                _transportState.value = merged
            }
        }

        // Automatically process incoming BLE emergency beacons & start P2P receive flow
        scope.launch {
            bleManager.emergencyDetections.collect { detection ->
                repositoryProvider().onBleEmergencyDetected(detection)
                if (preferences.settings.value.bleReceiveAlertsEnabled) {
                    maybeStartAutoReceiveForBeacon(detection)
                }
            }
        }

        // Attempt automatic Wi-Fi Direct connection if a BLE emergency is unresolved & peers appear
        scope.launch {
            wifiDirectManager.snapshot.collect { p2p ->
                if (!p2p.isGroupFormed &&
                    bleManager.hasUnresolvedDetections() &&
                    preferences.settings.value.autoConnectOnBeaconEnabled &&
                    p2p.isWifiAdapterEnabled &&
                    p2p.hasP2pPermissions
                ) {
                    val availablePeer = p2p.peers.firstOrNull { it.status == WifiP2pDevice.AVAILABLE }
                    if (availablePeer != null) {
                        val now = System.currentTimeMillis()
                        if (now - lastAutoConnectMs >= 25_000L) {
                            lastAutoConnectMs = now
                            _autoTransferMessage.value =
                                "Connecting to ${availablePeer.deviceName} to download full SOS — tap Accept if Android prompts."
                            wifiDirectManager.connectToPeer(availablePeer.deviceAddress, preferGroupOwner = false)
                        }
                    }
                }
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

    private fun maybeStartAutoReceiveForBeacon(detection: BleEmergencyDetection) {
        val now = System.currentTimeMillis()
        val p2pSnap = wifiDirectManager.snapshot.value
        if (p2pSnap.isGroupFormed) {
            _autoTransferMessage.value =
                "Emergency beacon (${detection.category.label} P${detection.priority}) detected — syncing over linked group."
            return
        }
        if (!p2pSnap.isWifiAdapterEnabled) {
            _autoTransferMessage.value =
                "Emergency detected via BLE! Enable Wi-Fi to receive the full SOS message."
            return
        }
        if (!p2pSnap.hasP2pPermissions) {
            _autoTransferMessage.value =
                "Emergency detected via BLE! Open Nearby Devices to grant Wi-Fi Direct permission."
            return
        }
        if (now - lastAutoDiscoveryMs >= 12_000L) {
            lastAutoDiscoveryMs = now
            _autoTransferMessage.value =
                "BLE alert (${detection.category.label} P${detection.priority}) detected — searching nearby Wi-Fi Direct to receive full SOS..."
            wifiDirectManager.discoverPeers()
        }
    }

    fun triggerReceiveAfterNotificationTap() {
        initialize()
        val p2pSnap = wifiDirectManager.snapshot.value
        if (p2pSnap.isGroupFormed) {
            wifiDirectManager.requestConnectionInfoInternal()
            scope.launch { repositoryProvider().retryPendingOutboundOverTcp() }
        } else {
            lastAutoDiscoveryMs = System.currentTimeMillis()
            _autoTransferMessage.value =
                "Scanning nearby Wi-Fi Direct peers to retrieve complete SOS message..."
            wifiDirectManager.refreshPeers()
        }
    }

    fun setForegroundServiceRunning(running: Boolean) {
        _foregroundRunning.value = running
    }

    fun refreshEnvironmentState() {
        initialize()
        wifiDirectManager.refreshEnvironmentState()
        bleManager.refreshState()
        _batteryOptIgnored.value = BatteryAndGeoHelper.isIgnoringBatteryOptimizations(appContext)
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startBackgroundMonitoring()
        }
    }

    override fun ensureBleMonitoringActive() {
        initialize()
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startBackgroundMonitoring()
        }
    }

    override fun updateEmergencyBeacons(specs: List<BleBeaconBroadcastSpec>) {
        bleManager.setActiveEmergencyBeacons(specs)
    }

    override fun markLocalBeaconTag(tagHex: String) {
        bleManager.markOwnBeaconTag(tagHex)
    }

    override fun syncKnownBeaconTags(tagHexes: Collection<String>) {
        bleManager.syncKnownLocalBeaconTags(tagHexes)
    }

    override fun markBeaconResolvedOrDownloaded(tagHex: String) {
        bleManager.markBeaconResolvedOrDownloaded(tagHex)
    }

    override fun discoverPeers() {
        initialize()
        wifiDirectManager.discoverPeers()
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startBackgroundMonitoring()
        }
    }

    override fun refreshPeers() {
        initialize()
        wifiDirectManager.refreshPeers()
        if (preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.startBackgroundMonitoring()
        }
    }

    override fun stopDiscovery() {
        wifiDirectManager.stopDiscovery()
        if (!preferences.settings.value.bleDiscoveryEnabled) {
            bleManager.stopAll()
        }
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

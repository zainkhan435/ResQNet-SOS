package com.resqnet.app.data.network

import android.net.wifi.p2p.WifiP2pDevice
import com.resqnet.app.domain.model.BleEmergencyDetection

enum class P2pConnectionRole {
    NONE,
    GROUP_OWNER,
    GROUP_CLIENT
}

enum class DiscoveryStatus {
    IDLE,
    SCANNING,
    ACTIVE,
    FAILED
}

data class DiscoveredPeer(
    val deviceName: String,
    val deviceAddress: String,
    val status: Int,
    val primaryDeviceType: String = ""
) {
    val statusLabel: String
        get() = when (status) {
            WifiP2pDevice.CONNECTED -> "Connected"
            WifiP2pDevice.INVITED -> "Invited"
            WifiP2pDevice.FAILED -> "Failed"
            WifiP2pDevice.AVAILABLE -> "Available"
            WifiP2pDevice.UNAVAILABLE -> "Unavailable"
            else -> "Unknown ($status)"
        }
}

data class ConnectedTcpPeer(
    val socketId: String,
    val remoteIp: String,
    val deviceId: String?,
    val displayName: String?,
    val connectedAtMs: Long
)

data class MeshTransportState(
    val isWifiAdapterEnabled: Boolean = false,
    val isWifiP2pEnabled: Boolean = false,
    val isLocationServiceEnabled: Boolean = false,
    val isP2pHardwareSupported: Boolean = true,
    val isP2pChannelInitialized: Boolean = false,
    val hasP2pPermissions: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveryStatus: DiscoveryStatus = DiscoveryStatus.IDLE,
    val isGroupFormed: Boolean = false,
    val role: P2pConnectionRole = P2pConnectionRole.NONE,
    val groupOwnerIp: String? = null,
    val thisDeviceName: String = "",
    val thisDeviceAddress: String = "",
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val tcpServerListening: Boolean = false,
    val tcpConnectedPeers: List<ConnectedTcpPeer> = emptyList(),
    val packetsSent: Long = 0,
    val packetsReceived: Long = 0,
    val packetsForwarded: Long = 0,
    val lastTransportEvent: String = "Standby",
    val lastError: String? = null,
    val lastFailureCode: Int? = null,
    val foregroundServiceRunning: Boolean = false,
    val diagnosticLogs: List<String> = emptyList(),
    // Automatic BLE beacon detection & nearby radar
    val bleSupported: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val hasBlePermissions: Boolean = false,
    val isBleScanning: Boolean = false,
    val isBleAdvertising: Boolean = false,
    val blePeers: List<BlePeer> = emptyList(),
    val bleDetectedBeacons: List<BleEmergencyDetection> = emptyList(),
    val activeBroadcastBeaconCount: Int = 0,
    val bleStatusMessage: String = "BLE standby",
    val autoTransferMessage: String? = null,
    val isBatteryOptimizationIgnored: Boolean = true
) {
    val isTcpReady: Boolean
        get() = tcpConnectedPeers.isNotEmpty()
}

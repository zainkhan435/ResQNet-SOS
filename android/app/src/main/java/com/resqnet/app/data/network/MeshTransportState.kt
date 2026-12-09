package com.resqnet.app.data.network

import android.net.wifi.p2p.WifiP2pDevice

enum class P2pConnectionRole {
    NONE,
    GROUP_OWNER,
    GROUP_CLIENT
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
    val isWifiP2pEnabled: Boolean = false,
    val isDiscovering: Boolean = false,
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
    val lastTransportEvent: String = "Idle",
    val lastError: String? = null
) {
    val isTcpReady: Boolean
        get() = tcpConnectedPeers.isNotEmpty()
}

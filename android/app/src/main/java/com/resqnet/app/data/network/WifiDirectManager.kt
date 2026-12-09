package com.resqnet.app.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WifiDirectSnapshot(
    val isP2pEnabled: Boolean = false,
    val isDiscovering: Boolean = false,
    val isGroupFormed: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerAddress: String? = null,
    val thisDeviceName: String = "",
    val thisDeviceAddress: String = "",
    val peers: List<DiscoveredPeer> = emptyList(),
    val statusMessage: String = "Wi-Fi Direct initialized",
    val lastError: String? = null
)

class WifiDirectManager(
    private val context: Context,
    private val onConnectionInfoUpdated: (WifiP2pInfo) -> Unit,
    private val onDisconnected: () -> Unit
) {
    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false

    private val _snapshot = MutableStateFlow(WifiDirectSnapshot())
    val snapshot: StateFlow<WifiDirectSnapshot> = _snapshot.asStateFlow()

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    private val peerListListener = WifiP2pManager.PeerListListener { peerList: WifiP2pDeviceList ->
        val mapped = peerList.deviceList.map { device ->
            DiscoveredPeer(
                deviceName = device.deviceName.ifBlank { "Unnamed Device" },
                deviceAddress = device.deviceAddress,
                status = device.status,
                primaryDeviceType = device.primaryDeviceType ?: ""
            )
        }
        _snapshot.update {
            it.copy(
                peers = mapped,
                statusMessage = "Found ${mapped.size} nearby device(s)",
                lastError = null
            )
        }
    }

    private val connectionInfoListener = WifiP2pManager.ConnectionInfoListener { info: WifiP2pInfo ->
        val goAddr = info.groupOwnerAddress?.hostAddress
        _snapshot.update {
            it.copy(
                isGroupFormed = info.groupFormed,
                isGroupOwner = info.isGroupOwner,
                groupOwnerAddress = goAddr,
                statusMessage = if (info.groupFormed) {
                    if (info.isGroupOwner) "Group Owner ready (${goAddr ?: "192.168.49.1"})"
                    else "Connected to Group Owner ($goAddr)"
                } else {
                    "Not in a P2P group"
                },
                lastError = null
            )
        }
        onConnectionInfoUpdated(info)
    }

    private val receiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _snapshot.update {
                        it.copy(
                            isP2pEnabled = enabled,
                            statusMessage = if (enabled) "Wi-Fi Direct ready" else "Enable Wi-Fi to use Wi-Fi Direct"
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    requestPeersInternal()
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    val p2pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO, WifiP2pInfo::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO)
                    }

                    if (p2pInfo != null && p2pInfo.groupFormed) {
                        connectionInfoListener.onConnectionInfoAvailable(p2pInfo)
                    } else if (networkInfo?.isConnected == true) {
                        requestConnectionInfoInternal()
                    } else {
                        _snapshot.update {
                            it.copy(
                                isGroupFormed = false,
                                isGroupOwner = false,
                                groupOwnerAddress = null,
                                statusMessage = "Wi-Fi Direct disconnected"
                            )
                        }
                        onDisconnected()
                    }
                }

                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    }
                    if (device != null) {
                        _snapshot.update {
                            it.copy(
                                thisDeviceName = device.deviceName ?: "",
                                thisDeviceAddress = device.deviceAddress ?: ""
                            )
                        }
                    }
                }
            }
        }
    }

    fun initialize() {
        if (manager == null) {
            _snapshot.update {
                it.copy(lastError = "Device hardware does not support Wi-Fi Direct")
            }
            return
        }
        if (channel == null) {
            channel = manager.initialize(context, Looper.getMainLooper()) {
                _snapshot.update {
                    it.copy(
                        isGroupFormed = false,
                        isDiscovering = false,
                        lastError = "Wi-Fi Direct channel disconnected"
                    )
                }
                onDisconnected()
            }
        }
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, intentFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, intentFilter)
            }
            receiverRegistered = true
        }
        requestConnectionInfoInternal()
    }

    fun release() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            channel?.close()
        }
        channel = null
    }

    fun hasRequiredPermissions(): Boolean = missingPermissions(context).isEmpty()

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        val mgr = manager ?: return
        val ch = channel ?: run {
            initialize()
            channel
        } ?: return
        if (!hasRequiredPermissions()) {
            _snapshot.update {
                it.copy(lastError = "Missing Nearby Wi-Fi / Location permission")
            }
            return
        }
        _snapshot.update { it.copy(isDiscovering = true, statusMessage = "Scanning for nearby devices...", lastError = null) }
        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _snapshot.update { it.copy(isDiscovering = true, statusMessage = "Peer discovery active") }
                requestPeersInternal()
            }

            override fun onFailure(reason: Int) {
                _snapshot.update {
                    it.copy(
                        isDiscovering = false,
                        lastError = "Discovery failed: ${reasonMessage(reason)}"
                    )
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _snapshot.update { it.copy(isDiscovering = false, statusMessage = "Discovery stopped") }
            }

            override fun onFailure(reason: Int) {
                _snapshot.update { it.copy(isDiscovering = false) }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String, preferGroupOwner: Boolean = false) {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) {
            _snapshot.update { it.copy(lastError = "Permissions required to connect") }
            return
        }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = if (preferGroupOwner) 15 else 1
        }
        _snapshot.update { it.copy(statusMessage = "Connecting to $deviceAddress...", lastError = null) }
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _snapshot.update { it.copy(statusMessage = "Connection invitation sent to $deviceAddress") }
            }

            override fun onFailure(reason: Int) {
                _snapshot.update {
                    it.copy(lastError = "Connect failed: ${reasonMessage(reason)}")
                }
            }
        })
    }

    fun disconnect() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.cancelConnect(ch, null)
        mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _snapshot.update {
                    it.copy(
                        isGroupFormed = false,
                        isGroupOwner = false,
                        groupOwnerAddress = null,
                        statusMessage = "Disconnected from P2P group",
                        lastError = null
                    )
                }
                onDisconnected()
            }

            override fun onFailure(reason: Int) {
                _snapshot.update {
                    it.copy(
                        isGroupFormed = false,
                        isGroupOwner = false,
                        groupOwnerAddress = null,
                        statusMessage = "Group closed (${reasonMessage(reason)})"
                    )
                }
                onDisconnected()
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun requestConnectionInfoInternal() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) return
        mgr.requestConnectionInfo(ch, connectionInfoListener)
    }

    @SuppressLint("MissingPermission")
    private fun requestPeersInternal() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) return
        mgr.requestPeers(ch, peerListListener)
    }

    companion object {
        fun requiredPermissions(): List<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        fun missingPermissions(context: Context): List<String> =
            requiredPermissions().filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }

        fun reasonMessage(reason: Int): String = when (reason) {
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported on device"
            WifiP2pManager.ERROR -> "Internal Wi-Fi P2P error (ensure Wi-Fi and Location are ON)"
            WifiP2pManager.BUSY -> "Wi-Fi system busy; retrying shortly"
            WifiP2pManager.NO_SERVICE_REQUESTS -> "No service requests"
            else -> "Error code $reason"
        }
    }
}

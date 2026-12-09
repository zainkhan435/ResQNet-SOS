package com.resqnet.app.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WifiDirectSnapshot(
    val isWifiAdapterEnabled: Boolean = false,
    val isP2pEnabled: Boolean = false,
    val isLocationServiceEnabled: Boolean = false,
    val isP2pHardwareSupported: Boolean = true,
    val isP2pChannelInitialized: Boolean = false,
    val hasP2pPermissions: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveryStatus: DiscoveryStatus = DiscoveryStatus.IDLE,
    val isGroupFormed: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerAddress: String? = null,
    val thisDeviceName: String = "",
    val thisDeviceAddress: String = "",
    val peers: List<DiscoveredPeer> = emptyList(),
    val statusMessage: String = "Wi-Fi Direct initializing",
    val lastError: String? = null,
    val lastFailureCode: Int? = null,
    val diagnosticLogs: List<String> = emptyList()
)

class WifiDirectManager(
    private val context: Context,
    private val onConnectionInfoUpdated: (WifiP2pInfo) -> Unit,
    private val onDisconnected: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val manager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private var discoveryRetryPending = false

    private val _snapshot = MutableStateFlow(WifiDirectSnapshot())
    val snapshot: StateFlow<WifiDirectSnapshot> = _snapshot.asStateFlow()

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
        addAction(LocationManager.MODE_CHANGED_ACTION)
    }

    private fun appendLog(entry: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$stamp] $entry"
        _snapshot.update { cur ->
            cur.copy(diagnosticLogs = (cur.diagnosticLogs + line).takeLast(40))
        }
    }

    private val peerListListener = WifiP2pManager.PeerListListener { peerList: WifiP2pDeviceList ->
        val mapped = peerList.deviceList.map { device ->
            DiscoveredPeer(
                deviceName = device.deviceName.ifBlank { "ResQNet Peer" },
                deviceAddress = device.deviceAddress.orEmpty(),
                status = device.status,
                primaryDeviceType = device.primaryDeviceType ?: ""
            )
        }
        appendLog("PeerListListener: ${mapped.size} peer(s) found")
        _snapshot.update {
            it.copy(
                peers = mapped,
                statusMessage = if (mapped.isEmpty()) {
                    if (it.isDiscovering) "Scanning... no nearby peers visible yet" else "No nearby peers found"
                } else {
                    "Found ${mapped.size} nearby device(s)"
                },
                lastError = null,
                lastFailureCode = null
            )
        }
    }

    private val connectionInfoListener = WifiP2pManager.ConnectionInfoListener { info: WifiP2pInfo ->
        val goAddr = info.groupOwnerAddress?.hostAddress
        appendLog("ConnectionInfo: groupFormed=${info.groupFormed}, isGO=${info.isGroupOwner}, goIp=${goAddr ?: "none"}")
        _snapshot.update {
            it.copy(
                isGroupFormed = info.groupFormed,
                isGroupOwner = info.isGroupOwner,
                groupOwnerAddress = goAddr,
                isDiscovering = if (info.groupFormed) false else it.isDiscovering,
                discoveryStatus = if (info.groupFormed) DiscoveryStatus.IDLE else it.discoveryStatus,
                statusMessage = if (info.groupFormed) {
                    if (info.isGroupOwner) "Group Owner ready (${goAddr ?: "192.168.49.1"})"
                    else "Connected to Group Owner ($goAddr)"
                } else {
                    "Not in a Wi-Fi Direct group"
                },
                lastError = null,
                lastFailureCode = null
            )
        }
        onConnectionInfoUpdated(info)
    }

    private val receiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                    refreshEnvironmentState()
                    val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                    if (state == WifiManager.WIFI_STATE_ENABLED) {
                        appendLog("System Wi-Fi turned ON")
                        if (channel == null) initializeChannel()
                    } else if (state == WifiManager.WIFI_STATE_DISABLED) {
                        appendLog("System Wi-Fi turned OFF")
                        _snapshot.update {
                            it.copy(
                                isP2pEnabled = false,
                                isDiscovering = false,
                                discoveryStatus = DiscoveryStatus.IDLE,
                                peers = emptyList(),
                                statusMessage = "Wi-Fi is disabled"
                            )
                        }
                    }
                }

                LocationManager.MODE_CHANGED_ACTION -> {
                    refreshEnvironmentState()
                    appendLog("Location mode changed: enabled=${isLocationEnabled()}")
                }

                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    appendLog("WIFI_P2P_STATE_CHANGED: enabled=$enabled")
                    _snapshot.update {
                        it.copy(
                            isP2pEnabled = enabled,
                            isWifiAdapterEnabled = isWifiEnabled() || enabled,
                            statusMessage = if (enabled) "Wi-Fi Direct ready" else "Enable Wi-Fi to use Wi-Fi Direct",
                            lastError = if (enabled && it.lastFailureCode == WifiP2pManager.ERROR) null else it.lastError
                        )
                    }
                    if (enabled && channel == null) {
                        initializeChannel()
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    appendLog("WIFI_P2P_PEERS_CHANGED received")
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

                    appendLog("WIFI_P2P_CONNECTION_CHANGED: groupFormed=${p2pInfo?.groupFormed}, netConnected=${networkInfo?.isConnected}")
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

    @Synchronized
    fun initialize() {
        val hardwareSupported = manager != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        _snapshot.update { it.copy(isP2pHardwareSupported = hardwareSupported) }

        if (manager == null || !hardwareSupported) {
            appendLog("Hardware check: Wi-Fi Direct unsupported")
            _snapshot.update {
                it.copy(
                    isP2pHardwareSupported = false,
                    statusMessage = "Device does not support Wi-Fi Direct",
                    lastError = "Device hardware does not support Wi-Fi Direct"
                )
            }
            return
        }

        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                intentFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
            appendLog("BroadcastReceiver registered (RECEIVER_EXPORTED)")
        }

        if (channel == null) {
            initializeChannel()
        }
        refreshEnvironmentState()
        requestConnectionInfoInternal()
    }

    private fun initializeChannel() {
        val mgr = manager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching { channel?.close() }
        }
        channel = mgr.initialize(appContext, Looper.getMainLooper()) {
            appendLog("P2P Channel disconnected by system; resetting")
            channel = null
            _snapshot.update {
                it.copy(
                    isP2pChannelInitialized = false,
                    isGroupFormed = false,
                    isDiscovering = false,
                    discoveryStatus = DiscoveryStatus.IDLE,
                    lastError = "Wi-Fi Direct channel disconnected — tap Retry"
                )
            }
            onDisconnected()
        }
        val ready = channel != null
        appendLog("WifiP2pManager.initialize => channelReady=$ready")
        _snapshot.update { it.copy(isP2pChannelInitialized = ready) }
    }

    fun refreshEnvironmentState() {
        val wifiOn = isWifiEnabled()
        val locOn = isLocationEnabled()
        val p2pPerm = hasP2pPermissions()
        val locPerm = hasLocationPermissions()
        val notifPerm = hasNotificationPermission()

        _snapshot.update { cur ->
            val p2pReady = cur.isP2pEnabled || wifiOn
            cur.copy(
                isWifiAdapterEnabled = wifiOn,
                isP2pEnabled = p2pReady,
                isLocationServiceEnabled = locOn,
                hasP2pPermissions = p2pPerm,
                hasLocationPermission = locPerm,
                hasNotificationPermission = notifPerm,
                lastError = if (wifiOn && p2pPerm && cur.lastError?.contains("Wi-Fi is disabled") == true) {
                    null
                } else {
                    cur.lastError
                }
            )
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching { channel?.close() }
        }
        channel = null
        _snapshot.update { it.copy(isP2pChannelInitialized = false) }
    }

    fun isWifiEnabled(): Boolean = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)

    fun isLocationEnabled(): Boolean = locationManager?.let {
        runCatching { LocationManagerCompat.isLocationEnabled(it) }.getOrDefault(false)
    } ?: false

    fun hasP2pPermissions(): Boolean = missingP2pPermissions(appContext).isEmpty()
    fun hasLocationPermissions(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    fun discoverPeers(isRetry: Boolean = false) {
        if (!receiverRegistered || channel == null) {
            initialize()
        } else {
            refreshEnvironmentState()
        }

        val mgr = manager ?: return
        val snap = _snapshot.value

        if (!snap.isP2pHardwareSupported) {
            _snapshot.update {
                it.copy(
                    isDiscovering = false,
                    discoveryStatus = DiscoveryStatus.FAILED,
                    lastError = "Wi-Fi Direct is not supported on this hardware."
                )
            }
            return
        }

        if (!snap.isWifiAdapterEnabled) {
            appendLog("discoverPeers aborted: Wi-Fi adapter is OFF")
            _snapshot.update {
                it.copy(
                    isDiscovering = false,
                    discoveryStatus = DiscoveryStatus.FAILED,
                    statusMessage = "Wi-Fi is OFF",
                    lastError = "Wi-Fi must be switched ON to discover nearby devices."
                )
            }
            return
        }

        if (!hasP2pPermissions()) {
            val missing = missingP2pPermissions(appContext).joinToString()
            appendLog("discoverPeers aborted: missing P2P permissions [$missing]")
            _snapshot.update {
                it.copy(
                    isDiscovering = false,
                    discoveryStatus = DiscoveryStatus.FAILED,
                    statusMessage = "Permissions required",
                    lastError = "Grant Nearby Wi-Fi / Location permissions to scan peers."
                )
            }
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !snap.isLocationServiceEnabled) {
            appendLog("discoverPeers aborted: System Location OFF on Android < 13")
            _snapshot.update {
                it.copy(
                    isDiscovering = false,
                    discoveryStatus = DiscoveryStatus.FAILED,
                    statusMessage = "Location is OFF",
                    lastError = "Turn ON Location Services in Android settings — required for Wi-Fi Direct peer scanning."
                )
            }
            return
        }

        val ch = channel ?: run {
            initializeChannel()
            channel
        } ?: return

        appendLog("Calling discoverPeers(sdk=${Build.VERSION.SDK_INT}, locOn=${snap.isLocationServiceEnabled}, retry=$isRetry)")
        _snapshot.update {
            it.copy(
                isDiscovering = true,
                discoveryStatus = DiscoveryStatus.SCANNING,
                statusMessage = "Scanning for nearby ResQNet devices...",
                lastError = null,
                lastFailureCode = null
            )
        }

        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                discoveryRetryPending = false
                appendLog("discoverPeers => onSuccess")
                _snapshot.update {
                    it.copy(
                        isDiscovering = true,
                        discoveryStatus = DiscoveryStatus.ACTIVE,
                        statusMessage = "Peer discovery active — waiting for nearby devices",
                        lastError = null,
                        lastFailureCode = null
                    )
                }
                requestPeersInternal()
            }

            override fun onFailure(reason: Int) {
                appendLog("discoverPeers => onFailure(reason=$reason, retry=$isRetry)")
                if (!isRetry && (reason == WifiP2pManager.BUSY || reason == WifiP2pManager.ERROR) && !discoveryRetryPending) {
                    discoveryRetryPending = true
                    appendLog("Scheduling P2P channel recovery + retry in 750ms...")
                    mainHandler.postDelayed({
                        discoveryRetryPending = false
                        if (reason == WifiP2pManager.ERROR) {
                            initializeChannel()
                        } else {
                            runCatching { mgr.stopPeerDiscovery(ch, null) }
                        }
                        discoverPeers(isRetry = true)
                    }, 750L)
                    return
                }

                val hint = if (reason == WifiP2pManager.ERROR && !isLocationEnabled()) {
                    "Wi-Fi P2P failed (code 0). Many devices also require System Location ON — please enable Location and tap Retry."
                } else {
                    "Discovery failed: ${reasonMessage(reason)}"
                }
                _snapshot.update {
                    it.copy(
                        isDiscovering = false,
                        discoveryStatus = DiscoveryStatus.FAILED,
                        statusMessage = "Discovery failed (code $reason)",
                        lastError = hint,
                        lastFailureCode = reason
                    )
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun refreshPeers() {
        refreshEnvironmentState()
        requestPeersInternal()
        discoverPeers(isRetry = false)
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                appendLog("Peer discovery stopped")
                _snapshot.update {
                    it.copy(
                        isDiscovering = false,
                        discoveryStatus = DiscoveryStatus.IDLE,
                        statusMessage = "Discovery stopped"
                    )
                }
            }

            override fun onFailure(reason: Int) {
                _snapshot.update {
                    it.copy(isDiscovering = false, discoveryStatus = DiscoveryStatus.IDLE)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String, preferGroupOwner: Boolean = false) {
        val mgr = manager ?: return
        val ch = channel ?: run {
            initializeChannel()
            channel
        } ?: return

        if (!hasP2pPermissions()) {
            _snapshot.update { it.copy(lastError = "Permissions required to connect") }
            return
        }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = if (preferGroupOwner) 15 else 1
        }
        appendLog("Connecting to $deviceAddress (goIntent=${config.groupOwnerIntent})")
        _snapshot.update { it.copy(statusMessage = "Connecting to $deviceAddress...", lastError = null) }
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                appendLog("Connection invitation sent to $deviceAddress")
                _snapshot.update {
                    it.copy(statusMessage = "Invitation sent — accept prompt on peer device if shown")
                }
            }

            override fun onFailure(reason: Int) {
                appendLog("connectToPeer failed: reason=$reason")
                _snapshot.update {
                    it.copy(
                        lastError = "Connect failed: ${reasonMessage(reason)}",
                        lastFailureCode = reason
                    )
                }
            }
        })
    }

    fun disconnect() {
        val mgr = manager ?: return
        val ch = channel ?: return
        appendLog("Disconnecting Wi-Fi Direct group")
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
        if (!hasP2pPermissions()) return
        mgr.requestConnectionInfo(ch, connectionInfoListener)
    }

    @SuppressLint("MissingPermission")
    private fun requestPeersInternal() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasP2pPermissions()) return
        mgr.requestPeers(ch, peerListListener)
    }

    companion object {
        fun p2pRequiredPermissions(): List<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }

        fun allRecommendedPermissions(): List<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        fun missingP2pPermissions(context: Context): List<String> =
            p2pRequiredPermissions().filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }

        fun missingRecommendedPermissions(context: Context): List<String> =
            allRecommendedPermissions().filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }

        fun reasonMessage(reason: Int): String = when (reason) {
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported on device"
            WifiP2pManager.ERROR -> "Internal Wi-Fi P2P error (code 0 — ensure Wi-Fi & Location are ON, then retry)"
            WifiP2pManager.BUSY -> "Wi-Fi system busy — retrying shortly"
            WifiP2pManager.NO_SERVICE_REQUESTS -> "No service requests"
            else -> "Error code $reason"
        }
    }
}

package com.resqnet.app.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.resqnet.app.domain.model.BleBeaconBroadcastSpec
import com.resqnet.app.domain.model.BleEmergencyBeaconCodec
import com.resqnet.app.domain.model.BleEmergencyDetection
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BlePeer(
    val deviceName: String,
    val deviceAddress: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val isEmergencyBeacon: Boolean = false,
    val senderTag: String = "",
    val categoryLabel: String? = null,
    val priority: Int = 0,
    val beaconTagHex: String? = null
)

data class BleDiscoverySnapshot(
    val bleSupported: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val hasBlePermissions: Boolean = false,
    val isScanning: Boolean = false,
    val isAdvertising: Boolean = false,
    val peers: List<BlePeer> = emptyList(),
    val detectedEmergencies: List<BleEmergencyDetection> = emptyList(),
    val activeBeaconCount: Int = 0,
    val statusMessage: String = "BLE standby"
)

class BleDiscoveryManager(
    context: Context,
    private val deviceIdProvider: () -> String,
    private val emergencyAlertsEnabledProvider: () -> Boolean
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val seenPeers = ConcurrentHashMap<String, BlePeer>()
    private val activeDetections = ConcurrentHashMap<String, BleEmergencyDetection>()
    private val resolvedBeaconTags = ConcurrentHashMap.newKeySet<String>()
    private val ownCreatedBeaconTags = ConcurrentHashMap.newKeySet<String>()
    private val alertedBeaconTags = ConcurrentHashMap.newKeySet<String>()

    private var activeEmergencySpecs: List<BleBeaconBroadcastSpec> = emptyList()
    private var beaconRotateIndex = 0
    private var lastAdvertisedKey: String? = null
    private var receiverRegistered = false
    private var monitoringRequested = false

    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null

    private val _snapshot = MutableStateFlow(BleDiscoverySnapshot())
    val snapshot: StateFlow<BleDiscoverySnapshot> = _snapshot.asStateFlow()

    private val _emergencyDetections = MutableSharedFlow<BleEmergencyDetection>(extraBufferCapacity = 32)
    val emergencyDetections: SharedFlow<BleEmergencyDetection> = _emergencyDetections.asSharedFlow()

    private val rotateRunnable = object : Runnable {
        override fun run() {
            if (activeEmergencySpecs.size > 1 && monitoringRequested) {
                beaconRotateIndex = (beaconRotateIndex + 1) % activeEmergencySpecs.size
                restartAdvertisingPayload()
                mainHandler.postDelayed(this, BEACON_ROTATION_MS)
            }
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val btState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (btState == BluetoothAdapter.STATE_ON && monitoringRequested) {
                    startBackgroundMonitoring()
                } else if (btState == BluetoothAdapter.STATE_OFF) {
                    _snapshot.update {
                        it.copy(
                            isBluetoothEnabled = false,
                            isScanning = false,
                            isAdvertising = false,
                            statusMessage = "Bluetooth OFF (Wi-Fi Direct works independently)"
                        )
                    }
                } else {
                    refreshState()
                }
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        @SuppressLint("MissingPermission")
        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { handleScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            _snapshot.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "BLE scan error ($errorCode)"
                )
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            val count = activeEmergencySpecs.size
            _snapshot.update {
                it.copy(
                    isAdvertising = true,
                    activeBeaconCount = count,
                    statusMessage = if (count > 0) {
                        "Broadcasting $count active SOS BLE beacon(s)"
                    } else {
                        "BLE emergency monitoring active"
                    }
                )
            }
        }

        override fun onStartFailure(errorCode: Int) {
            if (errorCode == ADVERTISE_FAILED_ALREADY_STARTED) {
                _snapshot.update { it.copy(isAdvertising = true) }
            } else {
                _snapshot.update {
                    it.copy(
                        isAdvertising = false,
                        statusMessage = "BLE advertise code $errorCode (scanning still active)"
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val addr = result.device?.address ?: return
        val now = System.currentTimeMillis()
        val rawData = result.scanRecord?.getServiceData(RESQNET_SERVICE_UUID)
        val decoded = BleEmergencyBeaconCodec.decode(rawData)
        val fallbackName = runCatching { result.device.name }.getOrNull()?.takeIf { it.isNotBlank() }

        if (decoded == null) {
            return
        }

        val ownSenderTag = BleEmergencyBeaconCodec.deriveSenderTag(deviceIdProvider())
        if (decoded.senderTag == ownSenderTag) {
            return
        }

        val alreadyKnownLocally = ownCreatedBeaconTags.contains(decoded.beaconTagHex) ||
            resolvedBeaconTags.contains(decoded.beaconTagHex)

        seenPeers[decoded.senderTag] = BlePeer(
            deviceName = fallbackName ?: decoded.senderTag,
            deviceAddress = addr,
            rssi = result.rssi,
            lastSeenMs = now,
            isEmergencyBeacon = decoded.isEmergency && !alreadyKnownLocally,
            senderTag = decoded.senderTag,
            categoryLabel = if (decoded.isEmergency) decoded.category.label else null,
            priority = if (decoded.isEmergency) decoded.priority else 0,
            beaconTagHex = decoded.beaconTagHex
        )

        if (decoded.isEmergency && !alreadyKnownLocally) {
            val detection = BleEmergencyDetection(
                beaconTagHex = decoded.beaconTagHex,
                deviceAddress = addr,
                senderTag = decoded.senderTag,
                category = decoded.category,
                priority = decoded.priority,
                ttl = decoded.ttl,
                isRelayed = decoded.isRelayed,
                rssi = result.rssi,
                detectedAtMs = activeDetections[decoded.beaconTagHex]?.detectedAtMs ?: now,
                matchedDeviceName = fallbackName
            )
            activeDetections[decoded.beaconTagHex] = detection

            if (emergencyAlertsEnabledProvider() && alertedBeaconTags.add(decoded.beaconTagHex)) {
                _emergencyDetections.tryEmit(detection)
            }
        }
        publishPeersAndDetections()
    }

    @Synchronized
    fun ensureReceiverRegistered() {
        if (receiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(appContext, btReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
    }

    fun refreshState() {
        ensureReceiverRegistered()
        val supported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && adapter != null
        val btOn = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        val perms = missingBlePermissions(appContext).isEmpty()
        _snapshot.update {
            it.copy(
                bleSupported = supported,
                isBluetoothEnabled = btOn,
                hasBlePermissions = perms,
                activeBeaconCount = activeEmergencySpecs.size,
                statusMessage = when {
                    !supported -> "BLE not supported on device"
                    !btOn -> "Bluetooth OFF (enable BT for automatic BLE alerts)"
                    !perms -> "Grant Nearby/Bluetooth permissions for BLE alerts"
                    activeEmergencySpecs.isNotEmpty() && it.isAdvertising ->
                        "Broadcasting ${activeEmergencySpecs.size} emergency SOS beacon(s)"
                    it.isScanning ->
                        "BLE emergency monitor ON (${activeDetections.size} alert(s), ${seenPeers.size} nearby)"
                    else -> "BLE ready for automatic SOS monitoring"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startBackgroundMonitoring() {
        monitoringRequested = true
        refreshState()
        val snap = _snapshot.value
        if (!snap.bleSupported || !snap.isBluetoothEnabled || !snap.hasBlePermissions) {
            return
        }
        val ad = adapter ?: return

        if (!snap.isScanning) {
            scanner = ad.bluetoothLeScanner
            val uuidFilter = ScanFilter.Builder().setServiceUuid(RESQNET_SERVICE_UUID).build()
            val dataFilter = ScanFilter.Builder()
                .setServiceData(
                    RESQNET_SERVICE_UUID,
                    byteArrayOf('R'.code.toByte(), 'Q'.code.toByte()),
                    byteArrayOf(0xFF.toByte(), 0xFF.toByte())
                )
                .build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .setNumOfMatches(ScanSettings.MATCH_NUM_ONE_ADVERTISEMENT)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .build()
            runCatching {
                scanner?.startScan(listOf(uuidFilter, dataFilter), settings, scanCallback)
                _snapshot.update {
                    it.copy(
                        isScanning = true,
                        statusMessage = "BLE emergency monitor active"
                    )
                }
            }
        }

        restartAdvertisingPayload()
    }

    fun markOwnBeaconTag(beaconTagHex: String) {
        ownCreatedBeaconTags.add(beaconTagHex)
        alertedBeaconTags.add(beaconTagHex)
        activeDetections.remove(beaconTagHex)
        publishPeersAndDetections()
    }

    fun syncKnownLocalBeaconTags(beaconTags: Collection<String>) {
        if (beaconTags.isEmpty()) return
        ownCreatedBeaconTags.addAll(beaconTags)
        alertedBeaconTags.addAll(beaconTags)
        beaconTags.forEach { activeDetections.remove(it) }
        publishPeersAndDetections()
    }

    fun markBeaconResolvedOrDownloaded(beaconTagHex: String) {
        resolvedBeaconTags.add(beaconTagHex)
        ownCreatedBeaconTags.add(beaconTagHex)
        alertedBeaconTags.add(beaconTagHex)
        activeDetections.remove(beaconTagHex)
        publishPeersAndDetections()
    }

    fun hasUnresolvedDetections(): Boolean {
        val cutoff = System.currentTimeMillis() - 120_000L
        return activeDetections.values.any {
            it.detectedAtMs >= cutoff && !resolvedBeaconTags.contains(it.beaconTagHex)
        }
    }

    fun setActiveEmergencyBeacons(specs: List<BleBeaconBroadcastSpec>) {
        specs.filter { !it.isRelayed }.forEach { ownCreatedBeaconTags.add(it.beaconTagHex) }
        val newKey = specs.joinToString(",") { "${it.beaconTagHex}:${it.ttl}:${it.isRelayed}" }
        val existingKey = activeEmergencySpecs.joinToString(",") { "${it.beaconTagHex}:${it.ttl}:${it.isRelayed}" }
        activeEmergencySpecs = specs
        if (newKey != existingKey) {
            beaconRotateIndex = 0
            lastAdvertisedKey = null
            mainHandler.removeCallbacks(rotateRunnable)
            if (specs.size > 1 && monitoringRequested) {
                mainHandler.postDelayed(rotateRunnable, BEACON_ROTATION_MS)
            }
            if (monitoringRequested) {
                restartAdvertisingPayload()
            } else if (specs.isNotEmpty()) {
                startBackgroundMonitoring()
            }
        }
        _snapshot.update { it.copy(activeBeaconCount = specs.size) }
    }

    @SuppressLint("MissingPermission")
    private fun restartAdvertisingPayload() {
        val ad = adapter ?: return
        if (!_snapshot.value.bleSupported || !_snapshot.value.isBluetoothEnabled || !_snapshot.value.hasBlePermissions) {
            return
        }
        if (!ad.isMultipleAdvertisementSupported) {
            _snapshot.update {
                it.copy(
                    isAdvertising = false,
                    statusMessage = "BLE scanning ON (chipset blocks BLE advertising)"
                )
            }
            return
        }

        val currentSpec = activeEmergencySpecs.getOrNull(beaconRotateIndex.coerceAtLeast(0))
        val targetKey = currentSpec?.let { "SOS:${it.beaconTagHex}:${it.ttl}:${it.isRelayed}" } ?: "STANDBY"
        if (targetKey == lastAdvertisedKey && _snapshot.value.isAdvertising) {
            return
        }

        advertiser = ad.bluetoothLeAdvertiser ?: return
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }

        val advSettings = AdvertiseSettings.Builder()
            .setAdvertiseMode(
                if (currentSpec != null) AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
                else AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
            )
            .setTxPowerLevel(
                if (currentSpec != null) AdvertiseSettings.ADVERTISE_TX_POWER_HIGH
                else AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
            )
            .setConnectable(false)
            .setTimeout(0)
            .build()

        val payload = if (currentSpec != null) {
            BleEmergencyBeaconCodec.encodeEmergencyBeacon(currentSpec)
        } else {
            BleEmergencyBeaconCodec.encodeStandbyPresence(deviceIdProvider())
        }

        val advData = AdvertiseData.Builder()
            .addServiceUuid(RESQNET_SERVICE_UUID)
            .addServiceData(RESQNET_SERVICE_UUID, payload)
            .setIncludeDeviceName(false)
            .build()

        lastAdvertisedKey = targetKey
        runCatching {
            advertiser?.startAdvertising(advSettings, advData, advertiseCallback)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
        monitoringRequested = false
        lastAdvertisedKey = null
        mainHandler.removeCallbacks(rotateRunnable)
        runCatching {
            if (missingBlePermissions(appContext).isEmpty()) {
                scanner?.stopScan(scanCallback)
                advertiser?.stopAdvertising(advertiseCallback)
            }
        }
        _snapshot.update {
            it.copy(isScanning = false, isAdvertising = false, statusMessage = "BLE stopped")
        }
    }

    fun release() {
        stopAll()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(btReceiver) }
            receiverRegistered = false
        }
    }

    private fun publishPeersAndDetections() {
        val now = System.currentTimeMillis()
        val peerCutoff = now - 90_000L
        val active = seenPeers.values.filter { it.lastSeenMs >= peerCutoff }.sortedByDescending { it.rssi }
        val detections = activeDetections.values
            .filter { !resolvedBeaconTags.contains(it.beaconTagHex) }
            .sortedByDescending { it.priority }

        _snapshot.update {
            it.copy(
                peers = active,
                detectedEmergencies = detections,
                activeBeaconCount = activeEmergencySpecs.size,
                statusMessage = when {
                    detections.isNotEmpty() ->
                        "EMERGENCY BEACON DETECTED (${detections.size}) — ready to transfer full SOS"
                    activeEmergencySpecs.isNotEmpty() ->
                        "Broadcasting ${activeEmergencySpecs.size} active SOS beacon(s)"
                    else -> "BLE monitoring: ${active.size} nearby ResQNet device(s)"
                }
            )
        }
    }

    companion object {
        private const val BEACON_ROTATION_MS = 5_500L

        val RESQNET_SERVICE_UUID: ParcelUuid =
            ParcelUuid(UUID.fromString("0000FE99-0000-1000-8000-00805F9B34FB"))

        fun requiredBlePermissions(): List<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

        fun missingBlePermissions(context: Context): List<String> =
            requiredBlePermissions().filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
    }
}

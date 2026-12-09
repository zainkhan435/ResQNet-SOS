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
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BlePeer(
    val deviceName: String,
    val deviceAddress: String,
    val rssi: Int,
    val lastSeenMs: Long
)

data class BleDiscoverySnapshot(
    val bleSupported: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val hasBlePermissions: Boolean = false,
    val isScanning: Boolean = false,
    val isAdvertising: Boolean = false,
    val peers: List<BlePeer> = emptyList(),
    val statusMessage: String = "BLE standby"
)

class BleDiscoveryManager(
    context: Context,
    private val callsignProvider: () -> String
) {
    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val seenPeers = ConcurrentHashMap<String, BlePeer>()
    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null

    private val _snapshot = MutableStateFlow(BleDiscoverySnapshot())
    val snapshot: StateFlow<BleDiscoverySnapshot> = _snapshot.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val addr = result.device?.address ?: return
            val servicePayload = result.scanRecord?.getServiceData(RESQNET_SERVICE_UUID)
                ?.toString(Charsets.UTF_8)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val name = servicePayload
                ?: runCatching { result.device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "ResQNet BLE Peer"

            seenPeers[addr] = BlePeer(
                deviceName = name,
                deviceAddress = addr,
                rssi = result.rssi,
                lastSeenMs = System.currentTimeMillis()
            )
            publishPeers()
        }

        override fun onScanFailed(errorCode: Int) {
            _snapshot.update {
                it.copy(isScanning = false, statusMessage = "BLE scan error ($errorCode)")
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            _snapshot.update { it.copy(isAdvertising = true, statusMessage = "BLE beacon + scan active") }
        }

        override fun onStartFailure(errorCode: Int) {
            _snapshot.update { it.copy(isAdvertising = false) }
        }
    }

    fun refreshState() {
        val supported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && adapter != null
        val btOn = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        val perms = missingBlePermissions(appContext).isEmpty()
        _snapshot.update {
            it.copy(
                bleSupported = supported,
                isBluetoothEnabled = btOn,
                hasBlePermissions = perms,
                statusMessage = when {
                    !supported -> "BLE not supported on device"
                    !btOn -> "Bluetooth OFF (Wi-Fi Direct works independently)"
                    !perms -> "BLE permissions not granted"
                    it.isScanning -> "BLE radar active (${seenPeers.size} nearby)"
                    else -> "BLE ready"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscoveryAndBeacon() {
        refreshState()
        val snap = _snapshot.value
        if (!snap.bleSupported || !snap.isBluetoothEnabled || !snap.hasBlePermissions) {
            return
        }
        val ad = adapter ?: return

        if (!snap.isScanning) {
            scanner = ad.bluetoothLeScanner
            val filter = ScanFilter.Builder().setServiceUuid(RESQNET_SERVICE_UUID).build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()
            runCatching {
                scanner?.startScan(listOf(filter), settings, scanCallback)
                _snapshot.update { it.copy(isScanning = true, statusMessage = "BLE radar scanning") }
            }
        }

        if (!snap.isAdvertising && ad.isMultipleAdvertisementSupported) {
            advertiser = ad.bluetoothLeAdvertiser
            val advSettings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                .setConnectable(false)
                .setTimeout(0)
                .build()
            val shortTag = callsignProvider().take(12).toByteArray(Charsets.UTF_8)
            val advData = AdvertiseData.Builder()
                .addServiceUuid(RESQNET_SERVICE_UUID)
                .addServiceData(RESQNET_SERVICE_UUID, shortTag)
                .setIncludeDeviceName(false)
                .build()
            runCatching {
                advertiser?.startAdvertising(advSettings, advData, advertiseCallback)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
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

    private fun publishPeers() {
        val cutoff = System.currentTimeMillis() - 60_000L
        val active = seenPeers.values.filter { it.lastSeenMs >= cutoff }.sortedByDescending { it.rssi }
        _snapshot.update {
            it.copy(
                peers = active,
                statusMessage = "BLE radar: ${active.size} nearby ResQNet beacon(s)"
            )
        }
    }

    companion object {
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

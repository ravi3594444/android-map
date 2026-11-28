package com.example.data.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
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
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.BleRelayStatus
import com.example.data.model.ScannedBleDevice
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

data class ForeignQuickMapBeaconSighting(
    val deviceToken: String,
    val rssiDbm: Int,
    val seenAtMs: Long = System.currentTimeMillis()
)

data class BluetoothAclDisconnectEvent(
    val deviceName: String,
    val bleAddress: String,
    val disconnectedAtMs: Long = System.currentTimeMillis()
)

/**
 * Android 14/15+ compliant Offline BLE Crowd-Relay & Proximity Radar Engine:
 * - Advertises a custom Quick Map 128-bit Service UUID + 12-byte Service Data carrying the
 *   owner's persistent/rotating deviceToken (immune to Android/iOS 15-min BLE MAC rotation!).
 * - Always passes a non-empty ScanFilter so crowd-relay scanning survives screen-off.
 * - Enforces a sliding-window guard (<= 4 scan starts per 30s) against Android's 5-scans/30s ban.
 * - Listens to BluetoothDevice.ACTION_ACL_DISCONNECTED so standard Bluetooth earbuds/watches
 *   automatically drop a "Last Disconnected" pin when placed back into their charging case.
 * - Gracefully handles emulators, disabled Bluetooth, and missing permissions without crashing.
 */
class BleOfflineBeaconService(context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _status = MutableStateFlow(computeInitialStatus())
    val status: StateFlow<BleRelayStatus> = _status.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedBleDevice>> = _scannedDevices.asStateFlow()

    private val _foreignSightings = MutableSharedFlow<ForeignQuickMapBeaconSighting>(extraBufferCapacity = 32)
    val foreignSightings: SharedFlow<ForeignQuickMapBeaconSighting> = _foreignSightings.asSharedFlow()

    private val _aclDisconnectEvents = MutableSharedFlow<BluetoothAclDisconnectEvent>(extraBufferCapacity = 16)
    val aclDisconnectEvents: SharedFlow<BluetoothAclDisconnectEvent> = _aclDisconnectEvents.asSharedFlow()

    // Sliding-window timestamps guarding Android's 5-scans-per-30-seconds hard limit
    private val recentScanStartTimes = ArrayDeque<Long>()

    private var ownDeviceToken: String = ""
    private var activeScanner: BluetoothLeScanner? = null
    private var activeAdvertiser: BluetoothLeAdvertiser? = null
    private var isAdvertising = false
    private var isScanning = false
    private var receiverRegistered = false
    private val lastForeignEmitByToken = mutableMapOf<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val precisionScanTimeoutRunnable = Runnable {
        if (isScanning) {
            if (_status.value.relayEnabled && ownDeviceToken.isNotBlank()) {
                // Step back down to low-power crowd-relay scan after interactive precision scan window
                startFilteredScan(
                    filters = listOf(ScanFilter.Builder().setServiceUuid(QUICKMAP_SERVICE_UUID).build()),
                    lowLatency = false
                )
            } else {
                stopScanning()
                _status.update { it.copy(statusMessage = "Nearby scan paused to save battery · Tap Rescan") }
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            isAdvertising = true
            _status.update {
                it.copy(
                    advertisingActive = true,
                    statusMessage = if (it.scanningActive) {
                        "Broadcasting beacon & scanning offline relay"
                    } else {
                        "Broadcasting Quick Map BLE beacon"
                    }
                )
            }
        }

        override fun onStartFailure(errorCode: Int) {
            isAdvertising = false
            _status.update {
                it.copy(
                    advertisingActive = false,
                    statusMessage = "BLE advertise unavailable (code $errorCode)"
                )
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = runCatching { device.address }.getOrNull().orEmpty()
            val rssi = result.rssi.coerceIn(-120, 0)
            val record = result.scanRecord

            // Extract MAC-rotation-safe Quick Map deviceToken from Service Data if present
            val serviceBytes = record?.getServiceData(QUICKMAP_SERVICE_UUID)
            val extractedToken = serviceBytes
                ?.takeIf { it.size >= 8 }
                ?.joinToString("") { "%02x".format(it) }
                ?.lowercase(Locale.US)
            val isQuickMapBeacon = extractedToken != null ||
                (record?.serviceUuids?.any { it == QUICKMAP_SERVICE_UUID } == true)

            val friendlyName = runCatching {
                record?.deviceName?.takeIf { it.isNotBlank() }
                    ?: if (hasConnectPermission()) device.name?.takeIf { it.isNotBlank() } else null
            }.getOrNull() ?: if (isQuickMapBeacon) "Quick Map Beacon" else "Bluetooth Device"

            val entry = ScannedBleDevice(
                address = address.ifBlank { extractedToken ?: "ble_unknown" },
                name = friendlyName.take(48),
                rssiDbm = rssi,
                estimatedMeters = estimateDistanceMeters(rssi),
                deviceToken = extractedToken,
                isQuickMapBeacon = isQuickMapBeacon,
                seenAtMs = System.currentTimeMillis()
            )

            _scannedDevices.update { current ->
                val matchKey = entry.deviceToken ?: entry.address
                val filtered = current.filterNot { (it.deviceToken ?: it.address) == matchKey }
                (listOf(entry) + filtered)
                    .filter { System.currentTimeMillis() - it.seenAtMs <= 90_000L }
                    .sortedByDescending { it.rssiDbm }
                    .take(25)
            }

            // If we heard ANOTHER user's Quick Map BLE beacon, emit a crowd-relay sighting (throttled per token)
            if (extractedToken != null && extractedToken != ownDeviceToken.lowercase(Locale.US)) {
                val now = System.currentTimeMillis()
                val lastEmit = lastForeignEmitByToken[extractedToken] ?: 0L
                if (now - lastEmit >= 30_000L) {
                    lastForeignEmitByToken[extractedToken] = now
                    _foreignSightings.tryEmit(
                        ForeignQuickMapBeaconSighting(
                            deviceToken = extractedToken,
                            rssiDbm = rssi,
                            seenAtMs = now
                        )
                    )
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _status.update {
                it.copy(
                    scanningActive = false,
                    statusMessage = "BLE scan paused (code $errorCode)"
                )
            }
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _status.update {
                        it.copy(
                            bluetoothEnabled = enabled,
                            advertisingActive = if (enabled) it.advertisingActive else false,
                            scanningActive = if (enabled) it.scanningActive else false,
                            statusMessage = if (enabled) it.statusMessage else "Bluetooth is turned off"
                        )
                    }
                    if (!enabled) {
                        isAdvertising = false
                        isScanning = false
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val btDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    } ?: return

                    val address = runCatching { btDevice.address }.getOrNull().orEmpty()
                    val name = runCatching {
                        if (hasConnectPermission()) btDevice.name?.takeIf { it.isNotBlank() } else null
                    }.getOrNull() ?: "Bluetooth Accessory"

                    if (address.isNotBlank()) {
                        _aclDisconnectEvents.tryEmit(
                            BluetoothAclDisconnectEvent(
                                deviceName = name,
                                bleAddress = address
                            )
                        )
                    }
                }
            }
        }
    }

    fun registerLifecycleReceivers() {
        if (receiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(bluetoothReceiver, filter)
            }
            receiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register Bluetooth ACL/state receiver: ${e.message}")
        }
    }

    fun refreshCapabilities() {
        val adapter = bluetoothAdapter
        val supported = adapter != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        val perms = hasAllBlePermissions()
        _status.update {
            it.copy(
                bluetoothSupported = supported,
                bluetoothEnabled = enabled,
                hasBluetoothPermissions = perms,
                statusMessage = when {
                    !supported -> "Bluetooth LE hardware unavailable on this device"
                    !perms -> "Grant Bluetooth permissions to enable offline relay"
                    !enabled -> "Turn on Bluetooth to broadcast & scan offline"
                    it.relayEnabled -> "Broadcasting beacon & scanning offline relay"
                    else -> "Ready · Offline BLE relay paused"
                }
            )
        }
    }

    fun requiredRuntimePermissions(): Array<String> {
        return buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    fun hasAllBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    /**
     * Reads already-bonded classic/BLE devices (earbuds, watches, headphones) so users
     * can add them in 1 tap and get automatic ACTION_ACL_DISCONNECTED last-seen pinning!
     */
    @SuppressLint("MissingPermission")
    fun getBondedBluetoothAccessories(): List<Pair<String, String>> {
        if (!hasConnectPermission()) return emptyList()
        return runCatching {
            bluetoothAdapter?.bondedDevices
                ?.mapNotNull { dev ->
                    val addr = dev.address ?: return@mapNotNull null
                    val name = dev.name?.takeIf { it.isNotBlank() } ?: "Paired Accessory"
                    name to addr
                }
                ?.sortedBy { it.first }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startOfflineRelay(deviceToken: String) {
        ownDeviceToken = deviceToken.lowercase(Locale.US)
        refreshCapabilities()
        val adapter = bluetoothAdapter
        if (adapter == null || !_status.value.bluetoothSupported) {
            _status.update {
                it.copy(
                    relayEnabled = false,
                    statusMessage = "Bluetooth LE hardware not present (emulator/unsupported)"
                )
            }
            return
        }
        if (!hasAllBlePermissions()) {
            _status.update {
                it.copy(
                    relayEnabled = false,
                    statusMessage = "Bluetooth permissions required"
                )
            }
            return
        }
        if (!adapter.isEnabled) {
            _status.update {
                it.copy(
                    relayEnabled = false,
                    statusMessage = "Turn on Bluetooth to start offline relay"
                )
            }
            return
        }

        _status.update { it.copy(relayEnabled = true) }
        QuickMapRelayService.start(appContext)
        startBeaconAdvertising(ownDeviceToken)
        // Always pass non-empty ScanFilter (Quick Map Service UUID) so scans survive screen-off
        startFilteredScan(
            filters = listOf(
                ScanFilter.Builder()
                    .setServiceUuid(QUICKMAP_SERVICE_UUID)
                    .build()
            ),
            lowLatency = false
        )
    }

    @SuppressLint("MissingPermission")
    fun stopOfflineRelay() {
        stopBeaconAdvertising()
        stopScanning()
        QuickMapRelayService.stop(appContext)
        _status.update {
            it.copy(
                relayEnabled = false,
                advertisingActive = false,
                scanningActive = false,
                statusMessage = "Offline BLE relay paused"
            )
        }
    }

    /**
     * Foreground-only interactive nearby scan for pairing tags or RSSI precision finding.
     * Uses non-empty ScanFilter when targeting a Quick Map token or known address, and respects
     * the 5-scans-per-30s rate limiter!
     */
    @SuppressLint("MissingPermission")
    fun startNearbyPrecisionScan(targetToken: String? = null, targetAddress: String? = null) {
        refreshCapabilities()
        if (!hasAllBlePermissions() || bluetoothAdapter?.isEnabled != true) return

        val filters = buildList {
            if (!targetToken.isNullOrBlank()) {
                add(ScanFilter.Builder().setServiceUuid(QUICKMAP_SERVICE_UUID).build())
            }
            if (!targetAddress.isNullOrBlank() && BluetoothAdapter.checkBluetoothAddress(targetAddress)) {
                add(ScanFilter.Builder().setDeviceAddress(targetAddress).build())
            }
            if (isEmpty()) {
                // Non-empty filter matching Quick Map Service UUID plus general RSSI-bearing peripherals
                add(ScanFilter.Builder().setServiceUuid(QUICKMAP_SERVICE_UUID).build())
            }
        }
        startFilteredScan(filters = filters, lowLatency = true)
    }

    @SuppressLint("MissingPermission")
    private fun startBeaconAdvertising(tokenHex: String) {
        val advertiser = bluetoothAdapter?.bluetoothLeAdvertiser ?: run {
            _status.update { it.copy(advertisingActive = false, statusMessage = "BLE peripheral advertising unsupported on chip") }
            return
        }
        stopBeaconAdvertising()
        activeAdvertiser = advertiser

        val tokenBytes = hexToBytes(tokenHex).take(12).toByteArray()
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(false)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(QUICKMAP_SERVICE_UUID)
            .addServiceData(QUICKMAP_SERVICE_UUID, tokenBytes)
            .build()

        runCatching {
            advertiser.startAdvertising(settings, data, advertiseCallback)
        }.onFailure { e ->
            Log.w(TAG, "BLE startAdvertising failed: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBeaconAdvertising() {
        if (!isAdvertising) return
        runCatching {
            activeAdvertiser?.stopAdvertising(advertiseCallback)
        }
        isAdvertising = false
    }

    @SuppressLint("MissingPermission")
    private fun startFilteredScan(filters: List<ScanFilter>, lowLatency: Boolean) {
        val scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
        val now = System.currentTimeMillis()

        // Enforce Android's 5-scans-per-30-seconds hard OS limit (cap at 4 per 30s)
        while (recentScanStartTimes.isNotEmpty() && now - recentScanStartTimes.first() > 30_000L) {
            recentScanStartTimes.removeFirst()
        }
        if (recentScanStartTimes.size >= MAX_SCANS_PER_30S) {
            val unlockAt = recentScanStartTimes.first() + 30_000L
            _status.update {
                it.copy(
                    throttledUntilMs = unlockAt,
                    statusMessage = "BLE scan rate-limited briefly to protect battery"
                )
            }
            return
        }

        stopScanning()
        activeScanner = scanner
        recentScanStartTimes.addLast(now)

        val scanMode = if (lowLatency) {
            ScanSettings.SCAN_MODE_LOW_LATENCY
        } else {
            ScanSettings.SCAN_MODE_LOW_POWER
        }
        val settings = ScanSettings.Builder()
            .setScanMode(scanMode)
            .build()

        val safeFilters = filters.ifEmpty {
            listOf(ScanFilter.Builder().setServiceUuid(QUICKMAP_SERVICE_UUID).build())
        }

        runCatching {
            scanner.startScan(safeFilters, settings, scanCallback)
            isScanning = true
            mainHandler.removeCallbacks(precisionScanTimeoutRunnable)
            if (lowLatency) {
                mainHandler.postDelayed(precisionScanTimeoutRunnable, PRECISION_SCAN_TIMEOUT_MS)
            }
            _status.update {
                it.copy(
                    scanningActive = true,
                    throttledUntilMs = 0L,
                    statusMessage = if (it.advertisingActive) {
                        "Broadcasting beacon & scanning offline relay"
                    } else {
                        "Scanning nearby Bluetooth beacons"
                    }
                )
            }
        }.onFailure { e ->
            isScanning = false
            Log.w(TAG, "BLE startScan failed: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        mainHandler.removeCallbacks(precisionScanTimeoutRunnable)
        if (!isScanning) return
        runCatching {
            activeScanner?.stopScan(scanCallback)
        }
        isScanning = false
        _status.update { it.copy(scanningActive = false) }
    }

    fun incrementRelayedCount() {
        _status.update { it.copy(relayedSightingsCount = it.relayedSightingsCount + 1) }
    }

    fun shutdown() {
        stopOfflineRelay()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(bluetoothReceiver) }
            receiverRegistered = false
        }
    }

    private fun computeInitialStatus(): BleRelayStatus {
        val adapter = bluetoothAdapter
        val supported = adapter != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        return BleRelayStatus(
            bluetoothSupported = supported,
            bluetoothEnabled = enabled,
            hasBluetoothPermissions = hasAllBlePermissions(),
            statusMessage = if (supported) "Ready · Offline BLE relay paused" else "Bluetooth LE hardware unavailable"
        )
    }

    private fun estimateDistanceMeters(rssiDbm: Int): Double {
        // Log-distance path loss model (txPower ~ -59 dBm at 1m, indoor path-loss n = 2.4)
        val txPower = -59.0
        val exponent = (txPower - rssiDbm) / (10.0 * 2.4)
        return 10.0.pow(exponent).coerceIn(0.3, 60.0)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        val even = if (clean.length % 2 == 0) clean else "${clean}0"
        return ByteArray(even.length / 2) { i ->
            even.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        private const val TAG = "BleOfflineBeaconService"
        private const val MAX_SCANS_PER_30S = 4
        private const val PRECISION_SCAN_TIMEOUT_MS = 30_000L

        // Custom Quick Map 128-bit BLE Service UUID for screen-off ScanFilter & rotating token payload
        val QUICKMAP_SERVICE_UUID: ParcelUuid =
            ParcelUuid(UUID.fromString("0000F41D-0000-1000-8000-00805F9B34FB"))
    }
}

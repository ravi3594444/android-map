package com.example.data.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.LocationSourceMode
import com.example.data.model.LowBatteryCheckpointEvent
import com.example.data.model.MotionTelemetry
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sqrt

data class RawGpsBreadcrumb(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val speedKmh: Double,
    val accelLinearMs2: Double,
    val timestampMs: Long
)

/**
 * Battery-efficient Hybrid Location & Sensor Engine:
 * - Outdoor / Moving with GPS ON -> Fused PRIORITY_HIGH_ACCURACY (2s)
 * - Indoors / GPS OFF -> Automatic Wi-Fi & Cell fallback via PRIORITY_BALANCED_POWER_ACCURACY
 *   + direct LocationManager.NETWORK_PROVIDER & PASSIVE_PROVIDER
 * - Accelerometer Stillness Gating -> Slows polling to 12s after 30s still, wakes instantly on motion
 * - Low-Battery Checkpoints -> Emits cloud-sync checkpoint events at 15%, 10%, and 5%
 * - Pre-Shutdown Flush -> Dynamic ACTION_SHUTDOWN receiver synchronously commit()s cached fix to disk
 */
class SensorLocationService(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_LAST_LOCATION, Context.MODE_PRIVATE)
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    private val _telemetry = MutableStateFlow(loadInitialTelemetry())
    val telemetry: StateFlow<MotionTelemetry> = _telemetry.asStateFlow()

    private val _recentBreadcrumbs = MutableStateFlow<List<RawGpsBreadcrumb>>(emptyList())
    val recentBreadcrumbs: StateFlow<List<RawGpsBreadcrumb>> = _recentBreadcrumbs.asStateFlow()

    private val _lowBatteryCheckpoints = MutableSharedFlow<LowBatteryCheckpointEvent>(extraBufferCapacity = 8)
    val lowBatteryCheckpoints: SharedFlow<LowBatteryCheckpointEvent> = _lowBatteryCheckpoints.asSharedFlow()

    private var gravity = floatArrayOf(0f, 0f, 9.81f)
    private var lastAccelUpdateNs = 0L
    private var integratedAccelSpeedMs = 0.0
    private var lastLocationFix: Location? = null
    private var lastLocationFixMs = 0L
    private var lastMovementMs = System.currentTimeMillis()
    private var currentPriority = -1
    private var currentIntervalMs = -1L
    private var isStarted = false
    private var inForeground = true
    private var sensorRegistered = false
    private var locationUpdatesActive = false
    private var networkFallbackActive = false
    private var lastDiskPersistMs = 0L
    private var lastTelemetryEmitMs = 0L

    // Deduplicated per discharge cycle for 15%, 10%, 5% low-battery cloud pin checkpoints
    private val firedBatteryThresholds = mutableSetOf<Int>()

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val nowNs = event.timestamp
            val nowMs = System.currentTimeMillis()
            val dtSec = if (lastAccelUpdateNs == 0L) 0.0 else {
                ((nowNs - lastAccelUpdateNs) / 1_000_000_000.0).coerceIn(0.0, 0.25)
            }
            lastAccelUpdateNs = nowNs

            val linX: Float
            val linY: Float
            val linZ: Float
            if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                linX = event.values[0]
                linY = event.values[1]
                linZ = event.values[2]
            } else {
                val alpha = 0.82f
                gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
                gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
                gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]
                linX = event.values[0] - gravity[0]
                linY = event.values[1] - gravity[1]
                linZ = event.values[2] - gravity[2]
            }

            val linearMag = sqrt((linX * linX + linY * linY + linZ * linZ).toDouble())
            val deadbandedAccel = if (linearMag < 0.30) 0.0 else linearMag
            val gForce = linearMag / 9.80665

            val currentGpsSpeedMs = _telemetry.value.gpsSpeedKmh / 3.6
            if (linearMag > 0.48 || currentGpsSpeedMs > 0.7) {
                lastMovementMs = nowMs
            }

            val nowStationary = (nowMs - lastMovementMs) >= STATIONARY_WINDOW_MS && currentGpsSpeedMs < 0.5
            val wasStationary = _telemetry.value.isStationary

            if (currentGpsSpeedMs > 0.6) {
                if (deadbandedAccel > 0.32) {
                    val deltaMs = (deadbandedAccel * dtSec * 0.28).coerceAtMost(2.5)
                    integratedAccelSpeedMs = (integratedAccelSpeedMs * 0.85 + (currentGpsSpeedMs + deltaMs) * 0.15)
                        .coerceIn(0.0, 100.0)
                } else {
                    integratedAccelSpeedMs = integratedAccelSpeedMs * 0.88 + currentGpsSpeedMs * 0.12
                }
            } else {
                if (deadbandedAccel > 0.45) {
                    integratedAccelSpeedMs = (integratedAccelSpeedMs + deadbandedAccel * dtSec * 0.15)
                        .coerceIn(0.0, 1.4)
                } else {
                    integratedAccelSpeedMs *= 0.78
                    if (integratedAccelSpeedMs < 0.08) integratedAccelSpeedMs = 0.0
                }
            }

            val fusedMs = if (currentGpsSpeedMs > 0.6) {
                (currentGpsSpeedMs * 0.82 + integratedAccelSpeedMs * 0.18)
            } else {
                integratedAccelSpeedMs
            }

            val fusedKmh = (fusedMs * 3.6).coerceIn(0.0, 350.0)
            val prevSnapshot = _telemetry.value
            val speedDelta = kotlin.math.abs(fusedKmh - prevSnapshot.fusedSpeedKmh)
            val minEmitIntervalMs = if (nowStationary) 4_000L else 1_200L
            val shouldEmit = (nowStationary != wasStationary) ||
                speedDelta >= 0.8 ||
                (!nowStationary && (nowMs - lastTelemetryEmitMs) >= minEmitIntervalMs)

            if (shouldEmit) {
                lastTelemetryEmitMs = nowMs
                _telemetry.update { current ->
                    val updatedSource = when {
                        nowStationary && current.hasLiveGpsFix -> LocationSourceMode.STATIONARY_POWER_SAVER
                        !nowStationary && current.locationSource == LocationSourceMode.STATIONARY_POWER_SAVER ->
                            if (isSatelliteGpsEnabled()) LocationSourceMode.GPS_SATELLITE else LocationSourceMode.WIFI_CELL_NETWORK
                        else -> current.locationSource
                    }
                    current.copy(
                        accelLinearMs2 = linearMag,
                        accelGForce = gForce,
                        fusedSpeedKmh = fusedKmh,
                        isStationary = nowStationary,
                        locationSource = updatedSource,
                        sampleTimestampMs = nowMs
                    )
                }
            }

            // Reconfigure location polling cadence only when stationary state flips
            if (nowStationary != wasStationary && hasLocationPermission()) {
                reconfigureHybridLocationRequest()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleNewLocation(location)
        }
    }

    private val networkLocationListener = LocationListener { location ->
        // Accept Wi-Fi / cell network fixes whenever GPS is disabled or hasn't given a fresher fix in 8s
        val gpsStale = !isSatelliteGpsEnabled() || (System.currentTimeMillis() - lastLocationFixMs) > 8_000L
        if (gpsStale) {
            handleNewLocation(location, forcedSource = LocationSourceMode.WIFI_CELL_NETWORK)
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateConnectivityState()
        }

        override fun onLost(network: Network) {
            updateConnectivityState()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            _telemetry.update { it.copy(internetActive = hasNet, wifiConnected = isWifi) }
        }
    }

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                LocationManager.PROVIDERS_CHANGED_ACTION -> {
                    val anyProvider = isAnyLocationProviderEnabled()
                    _telemetry.update {
                        it.copy(
                            gpsActive = anyProvider,
                            locationSource = when {
                                isSatelliteGpsEnabled() -> if (it.isStationary) LocationSourceMode.STATIONARY_POWER_SAVER else LocationSourceMode.GPS_SATELLITE
                                isNetworkLocationProviderEnabled() -> LocationSourceMode.WIFI_CELL_NETWORK
                                else -> LocationSourceMode.LAST_KNOWN_CACHE
                            }
                        )
                    }
                    if (hasLocationPermission()) {
                        reconfigureHybridLocationRequest()
                    }
                }

                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    if (level >= 0) {
                        val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                        handleBatteryPercent(pct)
                    }
                }

                Intent.ACTION_SHUTDOWN -> {
                    // Synchronous commit() of already-cached coordinates & battery before power cuts out
                    persistLastKnownFixSync(_telemetry.value)
                }
            }
        }
    }

    fun start() {
        if (isStarted) {
            refreshLocationPermissionAndStartGps()
            return
        }
        isStarted = true

        if (inForeground) {
            registerAccelerometerIfAvailable()
        }

        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register network callback: ${e.message}")
        }

        try {
            val filter = IntentFilter().apply {
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_SHUTDOWN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(systemStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(systemStateReceiver, filter)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register system state receiver: ${e.message}")
        }

        val initialBattery = readCurrentBatteryPercent()
        if (initialBattery >= 0) {
            handleBatteryPercent(initialBattery)
        }

        refreshLocationPermissionAndStartGps()
    }

    @SuppressLint("MissingPermission")
    fun refreshLocationPermissionAndStartGps() {
        val granted = hasLocationPermission()
        _telemetry.update {
            it.copy(
                hasLocationPermission = granted,
                gpsActive = isAnyLocationProviderEnabled(),
                internetActive = isNetworkConnected(),
                wifiConnected = isWifiConnected(),
                batteryPercent = readCurrentBatteryPercent().takeIf { b -> b >= 0 } ?: it.batteryPercent
            )
        }
        if (!granted) return

        // Grab last known fix from Fused, Network, or Passive providers immediately
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                if (lastLoc != null) handleNewLocation(lastLoc)
            }
        } catch (_: Exception) {
        }
        try {
            val netLast = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (netLast != null && lastLocationFix == null) {
                handleNewLocation(netLast, forcedSource = LocationSourceMode.WIFI_CELL_NETWORK)
            }
        } catch (_: Exception) {
        }

        reconfigureHybridLocationRequest()
        startNetworkFallbackProviderIfAvailable()
    }

    @SuppressLint("MissingPermission")
    private fun reconfigureHybridLocationRequest() {
        if (!hasLocationPermission()) return

        val satGpsOn = isSatelliteGpsEnabled()
        val stationary = _telemetry.value.isStationary

        val desiredPriority = when {
            !inForeground -> Priority.PRIORITY_BALANCED_POWER_ACCURACY // Background battery protection
            !satGpsOn -> Priority.PRIORITY_BALANCED_POWER_ACCURACY // Wi-Fi & Cell triangulation without GPS
            stationary -> Priority.PRIORITY_BALANCED_POWER_ACCURACY // Stationary battery saver
            else -> Priority.PRIORITY_HIGH_ACCURACY // Full outdoor satellite GPS
        }
        val desiredIntervalMs = when {
            !inForeground -> 30_000L
            stationary -> 12_000L
            !satGpsOn -> 5_000L
            else -> 2_000L
        }

        if (locationUpdatesActive && currentPriority == desiredPriority && currentIntervalMs == desiredIntervalMs) {
            return
        }

        try {
            if (locationUpdatesActive) {
                fusedLocationClient.removeLocationUpdates(locationCallback)
            }
            val request = LocationRequest.Builder(desiredPriority, desiredIntervalMs)
                .setMinUpdateIntervalMillis(if (stationary) 6_000L else 1_200L)
                .setMinUpdateDistanceMeters(if (stationary) 8f else 1f)
                .build()
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
            currentPriority = desiredPriority
            currentIntervalMs = desiredIntervalMs
            locationUpdatesActive = true
        } catch (e: Exception) {
            locationUpdatesActive = false
            Log.e(TAG, "Failed to start hybrid fused location updates", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startNetworkFallbackProviderIfAvailable() {
        if (networkFallbackActive || !hasLocationPermission()) return
        try {
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    6_000L,
                    10f,
                    networkLocationListener,
                    Looper.getMainLooper()
                )
                networkFallbackActive = true
            } else if (locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.PASSIVE_PROVIDER,
                    10_000L,
                    15f,
                    networkLocationListener,
                    Looper.getMainLooper()
                )
                networkFallbackActive = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network/Passive location provider fallback unavailable: ${e.message}")
        }
    }

    private fun handleBatteryPercent(pct: Int) {
        _telemetry.update { it.copy(batteryPercent = pct) }

        // Reset fired thresholds if device is recharged above threshold + 3%
        LOW_BATTERY_THRESHOLDS.forEach { threshold ->
            if (pct > threshold + 3) {
                firedBatteryThresholds.remove(threshold)
            }
        }

        // Fire deduplicated cloud checkpoint events at 15%, 10%, and 5%
        for (threshold in LOW_BATTERY_THRESHOLDS) {
            if (pct <= threshold && firedBatteryThresholds.add(threshold)) {
                val snap = _telemetry.value
                persistLastKnownFixAsync(snap)
                _lowBatteryCheckpoints.tryEmit(
                    LowBatteryCheckpointEvent(
                        thresholdPercent = threshold,
                        batteryPercent = pct,
                        latitude = snap.latitude,
                        longitude = snap.longitude,
                        accuracyMeters = snap.accuracyMeters,
                        locationSource = snap.locationSource
                    )
                )
                break
            }
        }
    }

    private fun handleNewLocation(
        location: Location,
        forcedSource: LocationSourceMode? = null
    ) {
        val nowMs = System.currentTimeMillis()
        val accMeters = if (location.hasAccuracy()) location.accuracy.toDouble().coerceAtLeast(0.0) else 25.0

        val resolvedSource = forcedSource ?: when {
            _telemetry.value.isStationary -> LocationSourceMode.STATIONARY_POWER_SAVER
            !isSatelliteGpsEnabled() -> LocationSourceMode.WIFI_CELL_NETWORK
            location.provider == LocationManager.NETWORK_PROVIDER -> LocationSourceMode.WIFI_CELL_NETWORK
            accMeters > 45.0 && !location.hasSpeed() -> LocationSourceMode.WIFI_CELL_NETWORK
            else -> LocationSourceMode.GPS_SATELLITE
        }

        val fallbackGpsKmh = run {
            val prev = lastLocationFix
            val dtSec = (nowMs - lastLocationFixMs) / 1000.0
            if (prev != null && dtSec in 0.8..30.0 && accMeters <= 45.0) {
                val distMeters = prev.distanceTo(location).toDouble()
                if (distMeters > maxOf(4.0, accMeters * 0.35)) {
                    ((distMeters / dtSec) * 3.6).coerceIn(0.0, 360.0)
                } else 0.0
            } else 0.0
        }

        val gpsKmh = if (location.hasSpeed() && location.speed >= 0f) {
            (location.speed * 3.6).toDouble().coerceIn(0.0, 360.0)
        } else {
            fallbackGpsKmh
        }

        val bearing = when {
            location.hasBearing() -> location.bearing.toDouble().coerceIn(0.0, 360.0)
            lastLocationFix != null && lastLocationFix!!.distanceTo(location) > 6f ->
                GeoMath.bearingDegrees(lastLocationFix!!.latitude, lastLocationFix!!.longitude, location.latitude, location.longitude)
            else -> _telemetry.value.headingDegrees
        }

        lastLocationFix = location
        lastLocationFixMs = nowMs

        val currentAccel = _telemetry.value.accelLinearMs2
        val fusedKmh = if (gpsKmh > 1.2) {
            gpsKmh * 0.82 + _telemetry.value.fusedSpeedKmh * 0.18
        } else {
            maxOf(gpsKmh, _telemetry.value.fusedSpeedKmh * 0.45)
        }

        val updated = _telemetry.value.copy(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = accMeters,
            gpsSpeedKmh = gpsKmh,
            fusedSpeedKmh = fusedKmh,
            headingDegrees = bearing,
            gpsActive = isAnyLocationProviderEnabled(),
            internetActive = isNetworkConnected(),
            wifiConnected = isWifiConnected(),
            hasLocationPermission = true,
            hasLiveGpsFix = true,
            locationSource = resolvedSource,
            batteryPercent = readCurrentBatteryPercent().takeIf { it >= 0 } ?: _telemetry.value.batteryPercent,
            sampleTimestampMs = nowMs
        )
        _telemetry.value = updated

        if (nowMs - lastDiskPersistMs >= 8_000L) {
            lastDiskPersistMs = nowMs
            persistLastKnownFixAsync(updated)
        }

        val crumb = RawGpsBreadcrumb(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = accMeters,
            speedKmh = fusedKmh,
            accelLinearMs2 = currentAccel,
            timestampMs = nowMs
        )
        _recentBreadcrumbs.update { existing -> (existing + crumb).takeLast(12) }
    }

    fun applyAiSmoothedCoordinate(lat: Double, lng: Double, estimatedErrorMeters: Double) {
        _telemetry.update {
            it.copy(
                latitude = lat,
                longitude = lng,
                accuracyMeters = estimatedErrorMeters
            )
        }
        persistLastKnownFixAsync(_telemetry.value)
    }

    /**
     * Lifecycle-aware battery saver called on Activity ON_START / ON_STOP.
     * Unregisters continuous accelerometer updates and throttles location cadence while backgrounded.
     */
    fun setForegroundActive(active: Boolean) {
        if (inForeground == active) return
        inForeground = active
        if (!isStarted) return

        if (active) {
            registerAccelerometerIfAvailable()
            if (hasLocationPermission()) {
                reconfigureHybridLocationRequest()
                startNetworkFallbackProviderIfAvailable()
            }
        } else {
            persistLastKnownFixAsync(_telemetry.value)
            unregisterAccelerometer()
            if (networkFallbackActive) {
                runCatching { locationManager.removeUpdates(networkLocationListener) }
                networkFallbackActive = false
            }
            if (hasLocationPermission()) {
                reconfigureHybridLocationRequest()
            }
        }
    }

    fun clearCachedLocation() {
        prefs.edit().clear().apply()
        _recentBreadcrumbs.value = emptyList()
    }

    private fun registerAccelerometerIfAvailable() {
        if (sensorRegistered) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor != null) {
            sensorManager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            sensorRegistered = true
        } else {
            Log.w(TAG, "No hardware accelerometer sensor available on device.")
        }
    }

    private fun unregisterAccelerometer() {
        if (!sensorRegistered) return
        runCatching { sensorManager.unregisterListener(sensorListener) }
        sensorRegistered = false
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        persistLastKnownFixAsync(_telemetry.value)
        unregisterAccelerometer()
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        try {
            appContext.unregisterReceiver(systemStateReceiver)
        } catch (_: Exception) {
        }
        if (locationUpdatesActive) {
            try {
                fusedLocationClient.removeLocationUpdates(locationCallback)
            } catch (_: Exception) {
            }
            locationUpdatesActive = false
        }
        if (networkFallbackActive) {
            try {
                locationManager.removeUpdates(networkLocationListener)
            } catch (_: Exception) {
            }
            networkFallbackActive = false
        }
    }

    private fun loadInitialTelemetry(): MotionTelemetry {
        val lat = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LAT_BITS, java.lang.Double.doubleToRawLongBits(28.6139))
        )
        val lng = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LNG_BITS, java.lang.Double.doubleToRawLongBits(77.2090))
        )
        val acc = prefs.getFloat(KEY_ACCURACY, 25f).toDouble()
        val src = LocationSourceMode.fromRaw(prefs.getString(KEY_SOURCE, null))
        val batt = readCurrentBatteryPercent().takeIf { it >= 0 } ?: prefs.getInt(KEY_BATTERY, -1)
        return MotionTelemetry(
            latitude = lat.takeIf { it in -90.0..90.0 } ?: 28.6139,
            longitude = lng.takeIf { it in -180.0..180.0 } ?: 77.2090,
            accuracyMeters = acc,
            gpsActive = isAnyLocationProviderEnabled(),
            internetActive = isNetworkConnected(),
            wifiConnected = isWifiConnected(),
            hasLocationPermission = hasLocationPermission(),
            locationSource = src,
            batteryPercent = batt,
            sampleTimestampMs = prefs.getLong(KEY_TIMESTAMP, System.currentTimeMillis())
        )
    }

    private fun persistLastKnownFixAsync(t: MotionTelemetry) {
        prefs.edit()
            .putLong(KEY_LAT_BITS, java.lang.Double.doubleToRawLongBits(t.latitude))
            .putLong(KEY_LNG_BITS, java.lang.Double.doubleToRawLongBits(t.longitude))
            .putFloat(KEY_ACCURACY, t.accuracyMeters.toFloat())
            .putString(KEY_SOURCE, t.locationSource.name)
            .putInt(KEY_BATTERY, t.batteryPercent)
            .putLong(KEY_TIMESTAMP, t.sampleTimestampMs)
            .apply()
    }

    @SuppressLint("ApplySharedPref")
    private fun persistLastKnownFixSync(t: MotionTelemetry) {
        prefs.edit()
            .putLong(KEY_LAT_BITS, java.lang.Double.doubleToRawLongBits(t.latitude))
            .putLong(KEY_LNG_BITS, java.lang.Double.doubleToRawLongBits(t.longitude))
            .putFloat(KEY_ACCURACY, t.accuracyMeters.toFloat())
            .putString(KEY_SOURCE, LocationSourceMode.LAST_KNOWN_CACHE.name)
            .putInt(KEY_BATTERY, t.batteryPercent)
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .commit()
    }

    private fun updateConnectivityState() {
        _telemetry.update {
            it.copy(
                internetActive = isNetworkConnected(),
                wifiConnected = isWifiConnected()
            )
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    private fun isSatelliteGpsEnabled(): Boolean {
        return try {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }

    private fun isNetworkLocationProviderEnabled(): Boolean {
        return try {
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }

    private fun isAnyLocationProviderEnabled(): Boolean {
        return isSatelliteGpsEnabled() || isNetworkLocationProviderEnabled()
    }

    private fun isNetworkConnected(): Boolean {
        return try {
            val active = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun isWifiConnected(): Boolean {
        return try {
            val active = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            false
        }
    }

    private fun readCurrentBatteryPercent(): Int {
        return try {
            val cap = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (cap in 0..100) cap else -1
        } catch (_: Exception) {
            -1
        }
    }

    private companion object {
        const val TAG = "SensorLocationService"
        const val PREFS_LAST_LOCATION = "quickmap_last_location"
        const val KEY_LAT_BITS = "lat_bits"
        const val KEY_LNG_BITS = "lng_bits"
        const val KEY_ACCURACY = "accuracy"
        const val KEY_SOURCE = "source"
        const val KEY_BATTERY = "battery"
        const val KEY_TIMESTAMP = "timestamp"
        const val STATIONARY_WINDOW_MS = 30_000L
        val LOW_BATTERY_THRESHOLDS = listOf(15, 10, 5)
    }
}

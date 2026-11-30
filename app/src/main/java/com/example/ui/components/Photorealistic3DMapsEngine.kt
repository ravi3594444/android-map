package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CoPilotMapPin
import com.example.data.model.ConnectedFriend
import com.example.data.model.MapDimensionMode
import com.example.data.model.MapSurfaceType
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.MotionTelemetry
import com.example.data.model.TrackedDevice
import com.example.data.service.GeoMath
import com.example.ui.MapControlState
import com.google.android.gms.maps3d.GoogleMap3D
import com.google.android.gms.maps3d.Map3DView
import com.google.android.gms.maps3d.OnMap3DViewReadyCallback
import com.google.android.gms.maps3d.model.AltitudeMode
import com.google.android.gms.maps3d.model.Map3DMode
import com.google.android.gms.maps3d.model.Marker
import com.google.android.gms.maps3d.model.Polyline
import com.google.android.gms.maps3d.model.camera
import com.google.android.gms.maps3d.model.flyToOptions
import com.google.android.gms.maps3d.model.latLngAltitude
import com.google.android.gms.maps3d.model.markerOptions
import com.google.android.gms.maps3d.model.polylineOptions
import kotlin.math.abs

private const val TAG_MAPS3D = "Photorealistic3DMap"

/**
 * Native Google Maps 3D SDK engine powered by Google's Photorealistic 3D Tiles.
 * Renders real textured 3D buildings, rooftops, trees, bridges, landmarks, and terrain
 * in Full Detailed mode instead of flat untextured 2.5D polygon blocks.
 */
@Composable
fun Photorealistic3DMapsEngine(
    telemetry: MotionTelemetry,
    mapState: MapControlState,
    friends: List<ConnectedFriend>,
    devices: List<TrackedDevice>,
    selectedDeviceId: String?,
    thisPhoneDeviceId: String,
    meetupOrigins: List<MeetupOriginPoint>,
    meetupResult: MeetupCalculationResult?,
    onSelectFriend: (ConnectedFriend) -> Unit,
    onSelectDevice: (TrackedDevice) -> Unit,
    onSelectCoPilotPin: (CoPilotMapPin) -> Unit,
    onReady: () -> Unit = {},
    onErrorFallback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val latestSelectFriend by rememberUpdatedState(onSelectFriend)
    val latestSelectDevice by rememberUpdatedState(onSelectDevice)
    val latestSelectCoPilotPin by rememberUpdatedState(onSelectCoPilotPin)
    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnErrorFallback by rememberUpdatedState(onErrorFallback)

    var googleMap3D by remember { mutableStateOf<GoogleMap3D?>(null) }
    var hasAppliedInitialCamera by remember { mutableStateOf(false) }
    var hasSnappedToLiveGps by remember { mutableStateOf(telemetry.hasLiveGpsFix) }
    var currentTargetLat by remember { mutableStateOf(telemetry.latitude) }
    var currentTargetLng by remember { mutableStateOf(telemetry.longitude) }
    var currentRangeMeters by remember { mutableStateOf(420.0) }
    var currentHeadingDeg by remember { mutableStateOf(18.0) }
    var currentTiltDeg by remember { mutableStateOf(mapState.tiltDegrees.toDouble().coerceIn(35.0, 72.0)) }

    val activeMarkers = remember { mutableListOf<Marker>() }
    val activePolylines = remember { mutableListOf<Polyline>() }

    // Single Map3DView instance strictly bound to Android Lifecycle (SDK allows 1 active instance)
    val map3DView = remember(context) {
        Map3DView(context, Map3DMode.HYBRID).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, map3DView) {
        val observer = LifecycleEventObserver { _, event ->
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> map3DView.onStart()
                    Lifecycle.Event.ON_RESUME -> map3DView.onResume()
                    Lifecycle.Event.ON_PAUSE -> map3DView.onPause()
                    Lifecycle.Event.ON_STOP -> map3DView.onStop()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        // Ensure view catches up to current RESUMED state immediately when mounted mid-session
        runCatching {
            val state = lifecycleOwner.lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.STARTED)) map3DView.onStart()
            if (state.isAtLeast(Lifecycle.State.RESUMED)) map3DView.onResume()
        }

        map3DView.getMap3DViewAsync(object : OnMap3DViewReadyCallback {
            override fun onMap3DViewReady(map: GoogleMap3D) {
                mainHandler.post {
                    googleMap3D = map
                    latestOnReady()
                }
            }

            override fun onError(error: Exception) {
                Log.w(TAG_MAPS3D, "Maps 3D SDK error: ${error.message}", error)
                mainHandler.post {
                    latestOnErrorFallback(error.message ?: error.javaClass.simpleName)
                }
            }
        })

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activeMarkers.clear()
            activePolylines.clear()
            googleMap3D = null
            runCatching {
                map3DView.onPause()
                map3DView.onStop()
                map3DView.onDestroy()
            }
        }
    }

    // Apply Map3DMode (HYBRID = photorealistic 3D buildings + street/place labels; SATELLITE = pure 3D imagery)
    LaunchedEffect(googleMap3D, mapState.surfaceType) {
        val map = googleMap3D ?: return@LaunchedEffect
        val targetMode = when (mapState.surfaceType) {
            MapSurfaceType.SATELLITE -> Map3DMode.SATELLITE
            MapSurfaceType.DEFAULT, MapSurfaceType.TERRAIN, MapSurfaceType.CLEAN -> Map3DMode.HYBRID
        }
        runCatching { map.setMapMode(targetMode) }
    }

    // Initial camera placement at neighborhood 3D building scale
    LaunchedEffect(googleMap3D) {
        val map = googleMap3D ?: return@LaunchedEffect
        if (!hasAppliedInitialCamera) {
            hasAppliedInitialCamera = true
            val lat = mapState.focusLat ?: telemetry.latitude
            val lng = mapState.focusLng ?: telemetry.longitude
            val initialTilt = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0.0
            else mapState.tiltDegrees.toDouble().coerceIn(35.0, 72.0)
            currentTargetLat = lat
            currentTargetLng = lng
            currentTiltDeg = initialTilt
            currentRangeMeters = 420.0
            runCatching {
                map.setCamera(
                    camera {
                        center = latLngAltitude {
                            latitude = lat
                            longitude = lng
                            altitude = 0.0
                        }
                        heading = currentHeadingDeg
                        tilt = initialTilt
                        range = currentRangeMeters
                    }
                )
            }
        }
    }

    // Snap once when live GPS fix first arrives
    LaunchedEffect(googleMap3D, telemetry.hasLiveGpsFix) {
        val map = googleMap3D ?: return@LaunchedEffect
        if (telemetry.hasLiveGpsFix && !hasSnappedToLiveGps && mapState.focusTriggerId == 0) {
            hasSnappedToLiveGps = true
            currentTargetLat = telemetry.latitude
            currentTargetLng = telemetry.longitude
            runCatching {
                map.flyCameraTo(
                    flyToOptions {
                        endCamera = camera {
                            center = latLngAltitude {
                                latitude = telemetry.latitude
                                longitude = telemetry.longitude
                                altitude = 0.0
                            }
                            heading = currentHeadingDeg
                            tilt = currentTiltDeg
                            range = 400.0
                        }
                        durationInMillis = 1200L
                    }
                )
            }
        }
    }

    // Explicit focus triggers (Recenter, Friend tap, Device tap, Route plotted, Co-pilot pin, Meetup hub)
    LaunchedEffect(googleMap3D, mapState.focusTriggerId) {
        val map = googleMap3D ?: return@LaunchedEffect
        if (mapState.focusTriggerId == 0) return@LaunchedEffect
        val targetLat = mapState.focusLat ?: telemetry.latitude
        val targetLng = mapState.focusLng ?: telemetry.longitude
        val route = mapState.activeRoadRoute
        val targetRange = when {
            route != null && mapState.focusLat == ((telemetry.latitude + route.destinationLat) / 2.0) ->
                (route.distanceKm * 1800.0).coerceIn(700.0, 250_000.0)
            meetupResult != null && mapState.focusLat == meetupResult.latitude -> 45_000.0
            else -> 360.0
        }
        val targetTilt = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0.0
        else mapState.tiltDegrees.toDouble().coerceIn(35.0, 72.0)

        currentTargetLat = targetLat
        currentTargetLng = targetLng
        currentRangeMeters = targetRange
        currentTiltDeg = targetTilt

        runCatching {
            map.flyCameraTo(
                flyToOptions {
                    endCamera = camera {
                        center = latLngAltitude {
                            latitude = targetLat
                            longitude = targetLng
                            altitude = 0.0
                        }
                        heading = currentHeadingDeg
                        tilt = targetTilt
                        range = targetRange
                    }
                    durationInMillis = 1100L
                }
            )
        }
    }

    // Smooth tilt angle updates from the Layers slider
    LaunchedEffect(googleMap3D, mapState.tiltDegrees) {
        val map = googleMap3D ?: return@LaunchedEffect
        if (!hasAppliedInitialCamera) return@LaunchedEffect
        val desiredTilt = mapState.tiltDegrees.toDouble().coerceIn(0.0, 75.0)
        if (abs(currentTiltDeg - desiredTilt) > 1.5) {
            currentTiltDeg = desiredTilt
            runCatching {
                map.setCamera(
                    camera {
                        center = latLngAltitude {
                            latitude = currentTargetLat
                            longitude = currentTargetLng
                            altitude = 0.0
                        }
                        heading = currentHeadingDeg
                        tilt = desiredTilt
                        range = currentRangeMeters
                    }
                )
            }
        }
    }

    // Sync 3D markers & 3D polylines whenever entities change
    val quantizedMyLat = (telemetry.latitude * 10_000).toInt()
    val quantizedMyLng = (telemetry.longitude * 10_000).toInt()
    LaunchedEffect(
        googleMap3D,
        quantizedMyLat,
        quantizedMyLng,
        friends,
        devices,
        selectedDeviceId,
        mapState.selectedFriendUid,
        mapState.activeRoadRoute,
        mapState.customDestination,
        mapState.coPilotPins,
        meetupOrigins,
        meetupResult
    ) {
        val map = googleMap3D ?: return@LaunchedEffect

        // Clear previous overlays cleanly
        activeMarkers.forEach { marker -> runCatching { marker.remove() } }
        activeMarkers.clear()
        activePolylines.forEach { poly -> runCatching { poly.remove() } }
        activePolylines.clear()

        // 1. Your live 3D extruded marker
        runCatching {
            map.addMarker(
                markerOptions {
                    position = latLngAltitude {
                        latitude = telemetry.latitude
                        longitude = telemetry.longitude
                        altitude = 22.0
                    }
                    label = "You"
                    altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                    isExtruded = true
                }
            )?.let { activeMarkers.add(it) }
        }

        // 2. Circle friends
        friends.forEach { friend ->
            runCatching {
                val dist = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, friend.latitude, friend.longitude)
                val marker = map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = friend.latitude
                            longitude = friend.longitude
                            altitude = 24.0
                        }
                        label = "${friend.displayName} · ${GeoMath.formatDistance(dist)}"
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )
                marker?.setClickListener {
                    mainHandler.post { latestSelectFriend(friend) }
                }
                if (marker != null) activeMarkers.add(marker)
            }
        }

        // 3. Tracked devices (excluding this phone)
        devices.filter { it.deviceId != thisPhoneDeviceId }.forEach { dev ->
            runCatching {
                val marker = map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = dev.latitude
                            longitude = dev.longitude
                            altitude = 18.0
                        }
                        label = dev.name
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )
                marker?.setClickListener {
                    mainHandler.post { latestSelectDevice(dev) }
                }
                if (marker != null) activeMarkers.add(marker)
            }
        }

        // 4. AI Co-pilot pins
        mapState.coPilotPins.forEach { pin ->
            runCatching {
                val marker = map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = pin.latitude
                            longitude = pin.longitude
                            altitude = 26.0
                        }
                        label = pin.title
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )
                marker?.setClickListener {
                    mainHandler.post { latestSelectCoPilotPin(pin) }
                }
                if (marker != null) activeMarkers.add(marker)
            }
        }

        // 5. Active road route or custom destination polyline + marker
        val myLatLngAlt = latLngAltitude {
            latitude = telemetry.latitude
            longitude = telemetry.longitude
            altitude = 0.0
        }
        val selectedFriend = friends.firstOrNull { it.link.friendUid == mapState.selectedFriendUid }
        if (selectedFriend != null) {
            runCatching {
                map.addPolyline(
                    polylineOptions {
                        path = listOf(
                            myLatLngAlt,
                            latLngAltitude {
                                latitude = selectedFriend.latitude
                                longitude = selectedFriend.longitude
                                altitude = 0.0
                            }
                        )
                        strokeColor = AndroidColor.parseColor("#005BC7")
                        strokeWidth = 8.0
                        altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                        drawsOccludedSegments = true
                    }
                )?.let { activePolylines.add(it) }
            }
        }

        mapState.activeRoadRoute?.let { route ->
            if (route.waypoints.size >= 2) {
                runCatching {
                    map.addPolyline(
                        polylineOptions {
                            path = route.waypoints.map { wp ->
                                latLngAltitude {
                                    latitude = wp.latitude
                                    longitude = wp.longitude
                                    altitude = 0.0
                                }
                            }
                            strokeColor = AndroidColor.parseColor("#005BC7")
                            strokeWidth = 9.0
                            altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                            drawsOccludedSegments = true
                        }
                    )?.let { activePolylines.add(it) }
                }
            }
            runCatching {
                map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = route.destinationLat
                            longitude = route.destinationLng
                            altitude = 28.0
                        }
                        label = route.destinationLabel
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )?.let { activeMarkers.add(it) }
            }
        } ?: mapState.customDestination?.let { dest ->
            runCatching {
                map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = dest.latitude
                            longitude = dest.longitude
                            altitude = 24.0
                        }
                        label = dest.label
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )?.let { activeMarkers.add(it) }
                map.addPolyline(
                    polylineOptions {
                        path = listOf(
                            myLatLngAlt,
                            latLngAltitude {
                                latitude = dest.latitude
                                longitude = dest.longitude
                                altitude = 0.0
                            }
                        )
                        strokeColor = AndroidColor.parseColor("#005BC7")
                        strokeWidth = 8.0
                        altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                        drawsOccludedSegments = true
                    }
                )?.let { activePolylines.add(it) }
            }
        }

        // 6. Meetup vectors & hub
        meetupResult?.let { calc ->
            val hubCoord = latLngAltitude {
                latitude = calc.latitude
                longitude = calc.longitude
                altitude = 0.0
            }
            runCatching {
                map.addMarker(
                    markerOptions {
                        position = latLngAltitude {
                            latitude = calc.latitude
                            longitude = calc.longitude
                            altitude = 32.0
                        }
                        label = calc.placeName
                        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                        isExtruded = true
                    }
                )?.let { activeMarkers.add(it) }
            }
            meetupOrigins.forEach { origin ->
                runCatching {
                    map.addPolyline(
                        polylineOptions {
                            path = listOf(
                                latLngAltitude {
                                    latitude = origin.latitude
                                    longitude = origin.longitude
                                    altitude = 0.0
                                },
                                hubCoord
                            )
                            strokeColor = AndroidColor.parseColor("#005BC7")
                            strokeWidth = 6.0
                            altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                            drawsOccludedSegments = true
                        }
                    )?.let { activePolylines.add(it) }
                }
            }
        }
    }

    AndroidView(
        factory = { map3DView },
        modifier = modifier.fillMaxSize()
    )
}

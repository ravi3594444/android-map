package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.example.BuildConfig
import com.example.data.model.CoPilotMapPin
import com.example.data.model.ConnectedFriend
import com.example.data.model.MapDetailMode
import com.example.data.model.MapDimensionMode
import com.example.data.model.MapSurfaceType
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.MotionTelemetry
import com.example.data.model.TrackedDevice
import com.example.data.service.GeoMath
import com.example.ui.MapControlState
import com.example.ui.theme.ActionBlueLight
import com.example.ui.theme.LiveGreenLight
import com.example.ui.theme.MainTextLight
import com.example.ui.theme.OfflineAmber
import com.example.ui.theme.PureWhite
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Tile
import com.google.android.gms.maps.model.TileProvider
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.TileOverlay
import com.google.maps.android.compose.rememberCameraPositionState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

import android.content.Context
import com.google.android.gms.maps.MapsInitializer

private const val MAP_PREFS_NAME = "quickmap_map_prefs"
private const val KEY_PREFER_FREE_MAP = "prefer_free_street_map"

private fun isRealMapsKeyConfigured(): Boolean {
    val key = BuildConfig.MAPS_API_KEY.trim()
    return key.isNotBlank() &&
        !key.equals("YOUR_GOOGLE_MAPS_API_KEY", ignoreCase = true) &&
        !key.startsWith("MY_") &&
        key.length >= 20
}

@Composable
private fun rememberUpdatedMarkerState(key: Any, position: LatLng): MarkerState {
    val state = remember(key) { MarkerState(position = position) }
    LaunchedEffect(position.latitude, position.longitude) {
        if (state.position != position) {
            state.position = position
        }
    }
    return state
}

@Composable
fun SpatialMapCanvas(
    telemetry: MotionTelemetry,
    mapState: MapControlState,
    friends: List<ConnectedFriend>,
    devices: List<TrackedDevice> = emptyList(),
    selectedDeviceId: String? = null,
    thisPhoneDeviceId: String = "",
    meetupOrigins: List<MeetupOriginPoint>,
    meetupResult: MeetupCalculationResult?,
    bottomContentPadding: Dp = 180.dp,
    openDiagnosticsRequestId: Int = 0,
    onCopiedNotice: (String) -> Unit = {},
    onSelectFriend: (ConnectedFriend) -> Unit,
    onSelectDevice: (TrackedDevice) -> Unit = {},
    onMapLongClickSetDestination: (Double, Double) -> Unit,
    onSelectCoPilotPin: (CoPilotMapPin) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mapPrefs = remember(context) {
        context.getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
    }
    val hasGoogleKey = remember { isRealMapsKeyConfigured() }
    var preferFreeStreetMap by remember(hasGoogleKey) {
        mutableStateOf(
            if (!hasGoogleKey) true
            else mapPrefs.getBoolean(KEY_PREFER_FREE_MAP, false)
        )
    }
    var googleMapLoaded by remember(hasGoogleKey) { mutableStateOf(false) }
    var googleMapTimedOut by remember(hasGoogleKey) { mutableStateOf(false) }
    var googleRendererStatus by remember { mutableStateOf("LATEST") }
    var photorealistic3DFailed by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }

    // Persistent local disk tile cache shared by Google Maps offline fallback & free street map
    val tileRepository = remember(context) { SlippyTileRepository(context) }
    val mappedFreeProvider = remember(mapState.surfaceType) {
        when (mapState.surfaceType) {
            MapSurfaceType.SATELLITE -> FreeTileProvider.ESRI_SATELLITE
            MapSurfaceType.TERRAIN -> FreeTileProvider.ESRI_TERRAIN
            MapSurfaceType.CLEAN -> FreeTileProvider.ESRI_LIGHT
            MapSurfaceType.DEFAULT -> FreeTileProvider.ESRI_STREET
        }
    }

    LaunchedEffect(mappedFreeProvider) {
        tileRepository.setPreferredProvider(mappedFreeProvider)
    }

    // Silently cache surrounding neighborhood tiles to disk while online so weak LTE / offline never goes blank
    val prefetchLatBucket = (telemetry.latitude * 200).toInt()
    val prefetchLngBucket = (telemetry.longitude * 200).toInt()
    LaunchedEffect(prefetchLatBucket, prefetchLngBucket, mappedFreeProvider, telemetry.internetActive) {
        if (telemetry.internetActive && (telemetry.latitude != 0.0 || telemetry.longitude != 0.0)) {
            tileRepository.prefetchNeighborhood(telemetry.latitude, telemetry.longitude, mappedFreeProvider)
        }
    }

    // Allow retrying Photorealistic 3D whenever user taps Full Detailed again
    LaunchedEffect(mapState.modeTriggerId, mapState.detailMode) {
        if (mapState.detailMode == MapDetailMode.FULL_DETAILED) {
            photorealistic3DFailed = false
        }
    }

    // Only keep fallback tile stats when fallback engine is active
    var fallbackLoadedTiles by remember { mutableStateOf(0) }
    var fallbackLastError by remember { mutableStateOf<String?>(null) }
    var fallbackProviderLabel by remember { mutableStateOf("Street Map") }

    LaunchedEffect(openDiagnosticsRequestId) {
        if (openDiagnosticsRequestId > 0) {
            showDiagnosticsSheet = true
        }
    }

    LaunchedEffect(context) {
        runCatching {
            MapsInitializer.initialize(context.applicationContext, MapsInitializer.Renderer.LATEST) { renderer ->
                googleRendererStatus = renderer.name
            }
        }.onFailure { err ->
            googleRendererStatus = "Init error: ${err.message ?: err.javaClass.simpleName}"
        }
    }

    // Watchdog: only fail over if Google Maps completely fails to load within 14s while online
    LaunchedEffect(hasGoogleKey, preferFreeStreetMap, googleMapLoaded, telemetry.internetActive) {
        if (hasGoogleKey && !preferFreeStreetMap && !googleMapLoaded && telemetry.internetActive) {
            googleMapTimedOut = false
            delay(14_000L)
            if (!googleMapLoaded) {
                googleMapTimedOut = true
                preferFreeStreetMap = true
            }
        }
    }

    val usingGoogleMaps = hasGoogleKey && !preferFreeStreetMap
    val usingPhotorealistic3D = usingGoogleMaps &&
        telemetry.internetActive &&
        mapState.detailMode == MapDetailMode.FULL_DETAILED &&
        mapState.dimensionMode == MapDimensionMode.MODE_3D &&
        !photorealistic3DFailed

    val activeEngineName = when {
        usingPhotorealistic3D -> "Google Maps 3D (Photorealistic)"
        usingGoogleMaps -> "Google Maps SDK"
        else -> "Free $fallbackProviderLabel"
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (usingPhotorealistic3D) {
            Photorealistic3DMapsEngine(
                telemetry = telemetry,
                mapState = mapState,
                friends = friends,
                devices = devices,
                selectedDeviceId = selectedDeviceId,
                thisPhoneDeviceId = thisPhoneDeviceId,
                meetupOrigins = meetupOrigins,
                meetupResult = meetupResult,
                onSelectFriend = onSelectFriend,
                onSelectDevice = onSelectDevice,
                onSelectCoPilotPin = onSelectCoPilotPin,
                onReady = {
                    googleMapLoaded = true
                    googleMapTimedOut = false
                },
                onErrorFallback = { err ->
                    photorealistic3DFailed = true
                    onCopiedNotice("Photorealistic 3D unavailable ($err) — switched to Standard 3D")
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (usingGoogleMaps) {
            GoogleMapsSpatialEngine(
                telemetry = telemetry,
                mapState = mapState,
                tileRepository = tileRepository,
                cachedTileProviderMode = mappedFreeProvider,
                friends = friends,
                devices = devices,
                selectedDeviceId = selectedDeviceId,
                thisPhoneDeviceId = thisPhoneDeviceId,
                meetupOrigins = meetupOrigins,
                meetupResult = meetupResult,
                bottomContentPadding = bottomContentPadding,
                onSelectFriend = onSelectFriend,
                onSelectDevice = onSelectDevice,
                onMapLongClickSetDestination = onMapLongClickSetDestination,
                onSelectCoPilotPin = onSelectCoPilotPin,
                onMapLoaded = {
                    googleMapLoaded = true
                    googleMapTimedOut = false
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val loadedTiles by tileRepository.loadedTileCount.collectAsState()
            val lastErr by tileRepository.lastTileError.collectAsState()
            val provider by tileRepository.activeProvider.collectAsState()
            LaunchedEffect(loadedTiles, lastErr, provider) {
                fallbackLoadedTiles = loadedTiles
                fallbackLastError = lastErr
                fallbackProviderLabel = provider.label
            }
            TacticalPerspectiveMapEngine(
                telemetry = telemetry,
                mapState = mapState,
                tileRepository = tileRepository,
                friends = friends,
                devices = devices,
                selectedDeviceId = selectedDeviceId,
                thisPhoneDeviceId = thisPhoneDeviceId,
                meetupOrigins = meetupOrigins,
                meetupResult = meetupResult,
                bottomContentPadding = bottomContentPadding,
                onSelectFriend = onSelectFriend,
                onSelectDevice = onSelectDevice,
                onMapLongClickSetDestination = onMapLongClickSetDestination,
                onSelectCoPilotPin = onSelectCoPilotPin,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showDiagnosticsSheet) {
        MapDiagnosticsSheet(
            preferFreeStreetMap = preferFreeStreetMap,
            hasGoogleKey = hasGoogleKey,
            activeEngineName = activeEngineName,
            googleMapLoaded = googleMapLoaded,
            googleMapTimedOut = googleMapTimedOut,
            googleRendererStatus = googleRendererStatus,
            freeTilesLoadedCount = fallbackLoadedTiles,
            lastFreeTileError = fallbackLastError,
            onSelectFreeStreetMap = {
                preferFreeStreetMap = true
                mapPrefs.edit().putBoolean(KEY_PREFER_FREE_MAP, true).apply()
            },
            onSelectGoogleMaps = {
                if (hasGoogleKey) {
                    googleMapLoaded = false
                    googleMapTimedOut = false
                    preferFreeStreetMap = false
                    mapPrefs.edit().putBoolean(KEY_PREFER_FREE_MAP, false).apply()
                }
            },
            onCopiedNotice = onCopiedNotice,
            onDismiss = { showDiagnosticsSheet = false }
        )
    }
}

@Composable
private fun GoogleMapsSpatialEngine(
    telemetry: MotionTelemetry,
    mapState: MapControlState,
    tileRepository: SlippyTileRepository,
    cachedTileProviderMode: FreeTileProvider,
    friends: List<ConnectedFriend>,
    devices: List<TrackedDevice>,
    selectedDeviceId: String?,
    thisPhoneDeviceId: String,
    meetupOrigins: List<MeetupOriginPoint>,
    meetupResult: MeetupCalculationResult?,
    bottomContentPadding: Dp,
    onSelectFriend: (ConnectedFriend) -> Unit,
    onSelectDevice: (TrackedDevice) -> Unit,
    onMapLongClickSetDestination: (Double, Double) -> Unit,
    onSelectCoPilotPin: (CoPilotMapPin) -> Unit,
    onMapLoaded: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val initialLatLng = remember { LatLng(telemetry.latitude, telemetry.longitude) }
    var isMapReady by remember { mutableStateOf(false) }
    var hasSnappedToGps by remember { mutableStateOf(telemetry.hasLiveGpsFix) }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.Builder()
            .target(initialLatLng)
            .zoom(if (mapState.dimensionMode == MapDimensionMode.MODE_3D) 16.6f else 15.0f)
            .tilt(if (mapState.dimensionMode == MapDimensionMode.MODE_3D) mapState.tiltDegrees else 0f)
            .build()
    }

    // Snap once when real GPS fix arrives so the user lands immediately on their live neighborhood
    LaunchedEffect(isMapReady, telemetry.hasLiveGpsFix) {
        if (isMapReady && telemetry.hasLiveGpsFix && !hasSnappedToGps && mapState.focusTriggerId == 0) {
            hasSnappedToGps = true
            val gpsPos = CameraPosition.Builder(cameraPositionState.position)
                .target(LatLng(telemetry.latitude, telemetry.longitude))
                .zoom(cameraPositionState.position.zoom.coerceAtLeast(16.6f))
                .build()
            cameraPositionState.animate(CameraUpdateFactory.newCameraPosition(gpsPos), 360)
        }
    }

    // Explicit focus triggers (Recenter, Friend tap, Route plotted, Meetup hub)
    LaunchedEffect(isMapReady, mapState.focusTriggerId) {
        if (!isMapReady || mapState.focusTriggerId == 0) return@LaunchedEffect
        val route = mapState.activeRoadRoute
        val target = if (mapState.focusLat != null && mapState.focusLng != null) {
            LatLng(mapState.focusLat, mapState.focusLng)
        } else {
            cameraPositionState.position.target
        }
        val targetTilt = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0f else mapState.tiltDegrees
        val targetZoom = when {
            route != null && mapState.focusLat == ((telemetry.latitude + route.destinationLat) / 2.0) -> when {
                route.distanceKm > 500 -> 5.2f
                route.distanceKm > 120 -> 7.6f
                route.distanceKm > 30 -> 10.5f
                route.distanceKm > 8 -> 12.2f
                else -> 14.2f
            }
            meetupResult != null && mapState.focusLat == meetupResult.latitude -> 5.5f
            mapState.detailMode == MapDetailMode.FULL_DETAILED -> cameraPositionState.position.zoom.coerceAtLeast(17.6f)
            mapState.dimensionMode == MapDimensionMode.MODE_3D -> cameraPositionState.position.zoom.coerceAtLeast(16.8f)
            else -> cameraPositionState.position.zoom.coerceIn(13.5f, 18.5f)
        }
        val newPos = CameraPosition.Builder(cameraPositionState.position)
            .target(target)
            .zoom(targetZoom)
            .tilt(targetTilt)
            .build()
        cameraPositionState.animate(CameraUpdateFactory.newCameraPosition(newPos), 360)
    }

    // Mode switches (2D/3D toggle, Optimized / Medium / Full Detailed) — auto-zooms so 3D buildings extrude immediately!
    LaunchedEffect(isMapReady, mapState.modeTriggerId) {
        if (!isMapReady || mapState.modeTriggerId == 0) return@LaunchedEffect
        val current = cameraPositionState.position
        val targetTilt = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0f else mapState.tiltDegrees
        val targetZoom = when {
            mapState.dimensionMode == MapDimensionMode.MODE_2D -> current.zoom.coerceAtMost(16.0f)
            mapState.detailMode == MapDetailMode.FULL_DETAILED -> current.zoom.coerceAtLeast(17.8f)
            mapState.detailMode == MapDetailMode.MEDIUM -> current.zoom.coerceAtLeast(16.8f)
            else -> current.zoom.coerceIn(14.0f, 18.5f)
        }
        val targetBearing = when {
            mapState.dimensionMode == MapDimensionMode.MODE_2D -> 0f
            mapState.detailMode == MapDetailMode.FULL_DETAILED && current.bearing == 0f -> 18f
            else -> current.bearing
        }
        val newPos = CameraPosition.Builder(current)
            .zoom(targetZoom)
            .tilt(targetTilt)
            .bearing(targetBearing)
            .build()
        cameraPositionState.animate(CameraUpdateFactory.newCameraPosition(newPos), 380)
    }

    // Smooth non-blocking tilt updates from the angle slider
    LaunchedEffect(isMapReady, mapState.tiltDegrees) {
        if (!isMapReady) return@LaunchedEffect
        val desiredTilt = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0f else mapState.tiltDegrees
        if (abs(cameraPositionState.position.tilt - desiredTilt) > 1.2f) {
            val newPos = CameraPosition.Builder(cameraPositionState.position)
                .tilt(desiredTilt)
                .build()
            cameraPositionState.move(CameraUpdateFactory.newCameraPosition(newPos))
        }
    }

    val optimizedStyle = remember {
        MapStyleOptions(buildLightMapStyleJson(detail = MapDetailMode.OPTIMIZED))
    }

    // Native Google Maps surface types: Default, Satellite (Hybrid with roads & labels), Terrain, and Clean light
    val mapProperties = remember(
        mapState.surfaceType,
        mapState.buildingsEnabled,
        mapState.trafficEnabled,
        telemetry.hasLocationPermission
    ) {
        val resolvedMapType = when (mapState.surfaceType) {
            MapSurfaceType.SATELLITE -> MapType.HYBRID
            MapSurfaceType.TERRAIN -> MapType.TERRAIN
            MapSurfaceType.DEFAULT, MapSurfaceType.CLEAN -> MapType.NORMAL
        }
        val useCleanStyle = mapState.surfaceType == MapSurfaceType.CLEAN
        MapProperties(
            isBuildingEnabled = mapState.buildingsEnabled,
            isIndoorEnabled = mapState.buildingsEnabled,
            isTrafficEnabled = mapState.trafficEnabled,
            isMyLocationEnabled = telemetry.hasLocationPermission,
            mapType = resolvedMapType,
            mapStyleOptions = if (useCleanStyle) optimizedStyle else null
        )
    }

    val uiSettings = remember {
        MapUiSettings(
            compassEnabled = false,
            myLocationButtonEnabled = false,
            zoomControlsEnabled = false,
            tiltGesturesEnabled = true,
            rotationGesturesEnabled = true,
            indoorLevelPickerEnabled = true,
            mapToolbarEnabled = false
        )
    }

    // Persistent disk-cached tile overlay shown automatically when offline or while slow LTE streams Google tiles
    val offlineCachedTileProvider = remember(tileRepository, cachedTileProviderMode) {
        TileProvider { x, y, zoom ->
            val bytes = tileRepository.getCachedOrFetchTileBytes(
                z = zoom,
                x = x,
                y = y,
                preferred = cachedTileProviderMode,
                allowNetwork = false
            )
            if (bytes != null) Tile(256, 256, bytes) else TileProvider.NO_TILE
        }
    }

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = mapProperties,
        uiSettings = uiSettings,
        contentPadding = PaddingValues(top = 72.dp, bottom = bottomContentPadding),
        onMapLoaded = {
            isMapReady = true
            onMapLoaded()
        },
        onMapLongClick = { latLng ->
            onMapLongClickSetDestination(latLng.latitude, latLng.longitude)
        }
    ) {
        if (!telemetry.internetActive || !isMapReady) {
            TileOverlay(
                tileProvider = offlineCachedTileProvider,
                fadeIn = false,
                zIndex = -1f
            )
        }

        val myPos = LatLng(telemetry.latitude, telemetry.longitude)
        if (!telemetry.hasLocationPermission) {
            val myMarkerState = rememberUpdatedMarkerState("me_marker", myPos)
            Marker(
                state = myMarkerState,
                title = "You (${if (telemetry.gpsActive && telemetry.internetActive) "Live" else "Offline"})",
                snippet = "${telemetry.fusedSpeedKmh.roundToInt()} km/h · ±${telemetry.accuracyMeters.roundToInt()} m",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
            )
        }

        friends.forEach { friend ->
            val fPos = LatLng(friend.latitude, friend.longitude)
            val fMarkerState = rememberUpdatedMarkerState("friend_${friend.link.friendUid}", fPos)
            val dist = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, friend.latitude, friend.longitude)
            val statusStr = if (friend.isLiveGreen) {
                "Live · ${GeoMath.formatDistance(dist)} · ${friend.speedKmh.roundToInt()} km/h"
            } else {
                "Last known · ${GeoMath.formatDistance(dist)} · ${GeoMath.formatRelativeTime(friend.lastUpdatedMs)}"
            }
            Marker(
                state = fMarkerState,
                title = friend.displayName,
                snippet = statusStr,
                icon = BitmapDescriptorFactory.defaultMarker(
                    if (friend.isLiveGreen) BitmapDescriptorFactory.HUE_GREEN else BitmapDescriptorFactory.HUE_ORANGE
                ),
                onClick = {
                    onSelectFriend(friend)
                    false
                }
            )
        }

        val selectedFriend = friends.firstOrNull { it.link.friendUid == mapState.selectedFriendUid }
        if (selectedFriend != null) {
            Polyline(
                points = listOf(myPos, LatLng(selectedFriend.latitude, selectedFriend.longitude)),
                color = ActionBlueLight,
                width = 10f
            )
        }

        mapState.activeRoadRoute?.let { route ->
            val routeLatLngs = remember(route.waypoints) {
                route.waypoints.map { LatLng(it.latitude, it.longitude) }
            }
            if (routeLatLngs.size >= 2) {
                Polyline(
                    points = routeLatLngs,
                    color = ActionBlueLight.copy(alpha = 0.28f),
                    width = 20f
                )
                Polyline(
                    points = routeLatLngs,
                    color = ActionBlueLight,
                    width = 11f
                )
            }
            val destPos = LatLng(route.destinationLat, route.destinationLng)
            val routeDestState = rememberUpdatedMarkerState("route_dest", destPos)
            Marker(
                state = routeDestState,
                title = route.destinationLabel,
                snippet = "${route.transportMode} · ${route.durationLabel} · ${GeoMath.formatDistance(route.distanceKm)}",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE)
            )
        } ?: mapState.customDestination?.let { dest ->
            val dPos = LatLng(dest.latitude, dest.longitude)
            val destMarkerState = rememberUpdatedMarkerState("custom_dest", dPos)
            val dist = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, dest.latitude, dest.longitude)
            Marker(
                state = destMarkerState,
                title = dest.label,
                snippet = GeoMath.formatDistance(dist),
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE)
            )
            Polyline(
                points = listOf(myPos, dPos),
                color = ActionBlueLight,
                width = 9f
            )
        }

        // AI Co-pilot recommended hotels, stays & places pinned directly onto map
        mapState.coPilotPins.forEach { pin ->
            val pinState = rememberUpdatedMarkerState("copilot_${pin.id}", LatLng(pin.latitude, pin.longitude))
            Marker(
                state = pinState,
                title = if (pin.badge.isNotBlank()) "${pin.title} · ${pin.badge}" else pin.title,
                snippet = pin.subtitle,
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET),
                onClick = {
                    onSelectCoPilotPin(pin)
                    false
                }
            )
        }

        // Tracked Devices (other signed-in phones, BLE tags, Last-Disconnected earbuds/watches)
        devices.filter { it.deviceId != thisPhoneDeviceId }.forEach { dev ->
            val devState = rememberUpdatedMarkerState("device_${dev.deviceId}", LatLng(dev.latitude, dev.longitude))
            val hue = when {
                dev.lostModeEnabled -> BitmapDescriptorFactory.HUE_ORANGE
                dev.deviceId == selectedDeviceId -> BitmapDescriptorFactory.HUE_CYAN
                else -> BitmapDescriptorFactory.HUE_GREEN
            }
            val batt = if (dev.batteryPercent in 0..100) " · ${dev.batteryPercent}%" else ""
            Marker(
                state = devState,
                title = dev.name,
                snippet = "${dev.resolvedSource().label}$batt",
                icon = BitmapDescriptorFactory.defaultMarker(hue),
                onClick = {
                    onSelectDevice(dev)
                    false
                }
            )
        }

        meetupResult?.let { calc ->
            val hubPos = LatLng(calc.latitude, calc.longitude)
            meetupOrigins.forEach { origin ->
                val oPos = LatLng(origin.latitude, origin.longitude)
                val originState = rememberUpdatedMarkerState("meetup_${origin.id}", oPos)
                Marker(
                    state = originState,
                    title = origin.label,
                    snippet = "${GeoMath.formatDistance(GeoMath.distanceKm(origin.latitude, origin.longitude, calc.latitude, calc.longitude))} to ${calc.placeName}",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)
                )
                Polyline(
                    points = listOf(oPos, hubPos),
                    color = ActionBlueLight.copy(alpha = 0.8f),
                    width = 7f
                )
            }
        }
    }
}

/**
 * High-contrast Apple Maps / Uber-style interactive 2D/3D Vector Map Engine:
 * Renders unmistakable light cartography — cool-tinted land, crisp white cased avenues,
 * curved sky-blue waterway, green city parks, shaded 3D extruded architectural buildings
 * (Optimized / Medium / Full Detailed), world-anchored district & road labels,
 * live moving friend pins, tracked device pins, and converging multi-city meetup vectors.
 */
@Composable
private fun TacticalPerspectiveMapEngine(
    telemetry: MotionTelemetry,
    mapState: MapControlState,
    tileRepository: SlippyTileRepository,
    friends: List<ConnectedFriend>,
    devices: List<TrackedDevice>,
    selectedDeviceId: String?,
    thisPhoneDeviceId: String,
    meetupOrigins: List<MeetupOriginPoint>,
    meetupResult: MeetupCalculationResult?,
    bottomContentPadding: Dp,
    onSelectFriend: (ConnectedFriend) -> Unit,
    onSelectDevice: (TrackedDevice) -> Unit,
    onMapLongClickSetDestination: (Double, Double) -> Unit,
    onSelectCoPilotPin: (CoPilotMapPin) -> Unit,
    modifier: Modifier = Modifier
) {
    val tileRevision by tileRepository.tileRevision.collectAsState()
    var centerLat by remember { mutableDoubleStateOf(telemetry.latitude) }
    var centerLng by remember { mutableDoubleStateOf(telemetry.longitude) }
    var zoomLevel by remember { mutableFloatStateOf(14.2f) }

    LaunchedEffect(mapState.focusTriggerId) {
        if (mapState.focusLat != null && mapState.focusLng != null) {
            centerLat = mapState.focusLat
            centerLng = mapState.focusLng
            val route = mapState.activeRoadRoute
            if (route != null && abs(mapState.focusLat - ((telemetry.latitude + route.destinationLat) / 2.0)) < 0.01) {
                zoomLevel = when {
                    route.distanceKm > 500 -> 5.0f
                    route.distanceKm > 120 -> 7.4f
                    route.distanceKm > 30 -> 10.2f
                    route.distanceKm > 8 -> 12.0f
                    else -> 13.6f
                }
            } else if (meetupResult != null && mapState.focusLat == meetupResult.latitude) {
                zoomLevel = 5.4f
            } else if (zoomLevel < 10f) {
                zoomLevel = 14.2f
            }
        }
    }

    LaunchedEffect(telemetry.hasLiveGpsFix) {
        if (telemetry.hasLiveGpsFix && mapState.focusTriggerId == 0) {
            centerLat = telemetry.latitude
            centerLng = telemetry.longitude
        }
    }

    val animatedTilt by animateFloatAsState(
        targetValue = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0f else mapState.tiltDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tilt_anim"
    )

    // Crisp Apple Maps / Uber cartographic light palette
    val landColor = Color(0xFFEEF1F5)
    val horizonColor = Color(0xFFD5E2F5)
    val waterFillColor = Color(0xFFBBDDFB)
    val waterSheenColor = Color(0xFFD6EAFC)
    val waterEdgeColor = Color(0xFF93BFEB)
    val parkFillColor = Color(0xFFD5EEDA)
    val parkBorderColor = Color(0xFFB3DAB9)
    val parkTreeLight = Color(0xFF96CFA1)
    val parkTreeDark = Color(0xFF78BA86)
    val parkWalkwayColor = Color(0xFFEAF5EC)
    val roadCasingColor = Color(0xFFC4CCD7)
    val roadHighwayCasing = Color(0xFFA0B3CD)
    val roadSurfaceColor = Color(0xFFFFFFFF)
    val roadHighwayFill = Color(0xFFFCF7E6)
    val roadMinorColor = Color(0xFFF7F9FB)
    val buildingShadow = Color(0x22151719)
    val buildingFootprint2d = Color(0xFFE0E5EC)
    val buildingFrontWall = Color(0xFFD2DBE6)
    val buildingSideWall = Color(0xFFBECAD8)
    val towerFrontWall = Color(0xFFB6C9DF)
    val towerSideWall = Color(0xFF9BB4D1)
    val towerWindowBand = Color(0xFFE2ECF7)
    val buildingRoofColor = Color(0xFFFFFFFF)
    val towerRoofColor = Color(0xFFF1F5FA)
    val buildingRoofStroke = Color(0xFFAEBACC)
    val trafficGreen = Color(0xFF2FA36B)
    val trafficAmber = Color(0xFFE29B2E)

    val density = LocalDensity.current
    val labelTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#47515C")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val labelHaloPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(235, 255, 255, 255)
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
        }
    }
    val poiTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#005BC7")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
    }
    val poiHaloPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(240, 255, 255, 255)
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
    }
    val shieldTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#151719")
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val districtNames = remember {
        listOf(
            "Central Park", "Market Plaza", "Civic Center", "Riverfront",
            "Tech Hub", "Midtown", "Old Quarter", "Union Square",
            "North Gate", "Station Rd", "Harbor View", "Greenway"
        )
    }
    val poiLandmarks = remember {
        listOf(
            "Metro Station", "Civic Plaza", "Central Cafe", "Skyline Tower",
            "River Pier", "Transit Hub", "Botanic Garden", "Art Museum"
        )
    }
    val highwayCodes = remember { listOf("I-280", "US-101", "M-4", "EX-7", "NH-48") }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(landColor)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextZoom = (zoomLevel + (zoom - 1f) * 2.2f).coerceIn(4.2f, 17.5f)
                    zoomLevel = nextZoom
                    val degPerPx = 360.0 / (256.0 * 2.0.pow(zoomLevel.toDouble()))
                    centerLng = (centerLng - pan.x * degPerPx).coerceIn(-180.0, 180.0)
                    val tiltScale = (1f - (animatedTilt / 115f)).coerceIn(0.40f, 1f)
                    centerLat = (centerLat + (pan.y / tiltScale) * degPerPx * cos(Math.toRadians(centerLat)))
                        .coerceIn(-85.0, 85.0)
                }
            }
            .pointerInput(centerLat, centerLng, zoomLevel, animatedTilt, bottomContentPadding) {
                detectTapGestures(
                    onLongPress = { offset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val bottomPx = with(density) { bottomContentPadding.toPx() }
                        val topPx = with(density) { 80.dp.toPx() }
                        val visibleCenterY = topPx + ((h - bottomPx - topPx).coerceAtLeast(160f) * 0.5f)
                        val degPerPx = 360.0 / (256.0 * 2.0.pow(zoomLevel.toDouble()))
                        val tiltScale = (1f - (animatedTilt / 115f)).coerceIn(0.40f, 1f)
                        val lng = (centerLng + (offset.x - w / 2f) * degPerPx).coerceIn(-180.0, 180.0)
                        val lat = (centerLat - ((offset.y - visibleCenterY) / tiltScale) * degPerPx * cos(Math.toRadians(centerLat)))
                            .coerceIn(-85.0, 85.0)
                        onMapLongClickSetDestination(lat, lng)
                    }
                )
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val bottomPadPx = with(density) { bottomContentPadding.toPx() }
        val topPadPx = with(density) { 80.dp.toPx() }
        val visibleMapHeightPx = (heightPx - bottomPadPx - topPadPx).coerceAtLeast(160f)
        // Center map focal point cleanly above bottom sheet
        val focalY = topPadPx + visibleMapHeightPx * 0.50f

        val degPerPx = 360.0 / (256.0 * 2.0.pow(zoomLevel.toDouble()))
        val tiltFactor = (animatedTilt / 67.5f).coerceIn(0f, 1f)
        // Dramatic, unmistakable 2D (0°) vs 3D (up to 67.5°) camera pitch foreshortening
        val verticalForeshorten = 1f - tiltFactor * 0.50f

        fun project(lat: Double, lng: Double): Offset {
            val dx = ((lng - centerLng) / degPerPx).toFloat()
            val dy = (-(lat - centerLat) / (degPerPx * cos(Math.toRadians(centerLat)).coerceAtLeast(0.2))).toFloat()
            val yProj = focalY + dy * verticalForeshorten
            val perspScale = 1f + ((yProj - focalY) / heightPx) * (tiltFactor * 0.42f)
            val xProj = widthPx / 2f + dx * perspScale
            return Offset(xProj, yProj)
        }

        val smoothMyLat by animateFloatAsState(telemetry.latitude.toFloat(), spring(stiffness = Spring.StiffnessLow), label = "my_lat")
        val smoothMyLng by animateFloatAsState(telemetry.longitude.toFloat(), spring(stiffness = Spring.StiffnessLow), label = "my_lng")
        val myOffset = project(smoothMyLat.toDouble(), smoothMyLng.toDouble())

        val tileZoom = zoomLevel.roundToInt().coerceIn(4, 18)
        val visibleTiles = remember(centerLat, centerLng, tileZoom) {
            SlippyTileMath.visibleTiles(
                centerLat = centerLat,
                centerLng = centerLng,
                zoom = tileZoom,
                radiusX = 2,
                radiusY = 3
            )
        }

        // Resolve currently loaded live CARTO / OpenStreetMap tiles (re-evaluated as tileRevision bumps)
        val resolvedTiles = remember(visibleTiles, tileRevision) {
            visibleTiles.mapNotNull { coord ->
                tileRepository.getOrRequestTile(coord)?.let { bmp -> coord to bmp }
            }
        }
        val hasLiveStreetTiles = resolvedTiles.isNotEmpty()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 0. Real multi-provider street map tiles (CARTO Voyager -> OpenStreetMap -> CARTO Light)
            if (hasLiveStreetTiles) {
                resolvedTiles.forEach { (coord, bmp) ->
                    val topLeft = project(coord.northLat, coord.westLng)
                    val bottomRight = project(coord.southLat, coord.eastLng)
                    val drawW = (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1) + 2
                    val drawH = (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1) + 2
                    if (bottomRight.x >= -64f && topLeft.x <= w + 64f && bottomRight.y >= -64f && topLeft.y <= h + 64f) {
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(topLeft.x.roundToInt() - 1, topLeft.y.roundToInt() - 1),
                            dstSize = IntSize(drawW, drawH)
                        )
                    }
                }
            }

            // 1. Atmospheric 3D horizon sky wash (completely flat in 2D mode; rich depth as tilt rises)
            if (tiltFactor > 0.05f) {
                val horizonHeight = h * (0.14f + tiltFactor * 0.20f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(horizonColor.copy(alpha = 0.65f + tiltFactor * 0.30f), Color.Transparent),
                        endY = horizonHeight
                    ),
                    size = Size(w, horizonHeight)
                )
            }

            // World-anchored tile/grid granularity based on zoom (offline procedural fallback only when no tiles loaded)
            val gridStepDeg = when {
                zoomLevel < 6.5f -> 4.0
                zoomLevel < 9.5f -> 0.5
                zoomLevel < 12.2f -> 0.04
                else -> 0.0055
            }
            val startIdxLat = kotlin.math.floor(centerLat / gridStepDeg).toInt() - 9
            val endIdxLat = kotlin.math.ceil(centerLat / gridStepDeg).toInt() + 9
            val startIdxLng = kotlin.math.floor(centerLng / gridStepDeg).toInt() - 9
            val endIdxLng = kotlin.math.ceil(centerLng / gridStepDeg).toInt() + 9

            val startLat = startIdxLat * gridStepDeg
            val endLat = endIdxLat * gridStepDeg
            val startLng = startIdxLng * gridStepDeg
            val endLng = endIdxLng * gridStepDeg

            val isOptimized = mapState.detailMode == MapDetailMode.OPTIMIZED
            val isFullDetail = mapState.detailMode == MapDetailMode.FULL_DETAILED
            val showMinor = !isOptimized
            val showBuildingsLayer = !isOptimized && zoomLevel >= 10.5f
            val is3dExtruded = mapState.dimensionMode == MapDimensionMode.MODE_3D && tiltFactor > 0.06f

            if (!hasLiveStreetTiles) {
            // 2. Green City Parks + (in Full Detailed) lush tree canopies & park walkways
            for (r in startIdxLat until endIdxLat) {
                for (c in startIdxLng until endIdxLng) {
                    val cellHash = abs((r * 73856093) xor (c * 19349663)) % 100
                    if (cellHash < 18) {
                        val bLat = r * gridStepDeg
                        val bLng = c * gridStepDeg
                        val pad = gridStepDeg * 0.08
                        val p1 = project(bLat + pad, bLng + pad)
                        val p2 = project(bLat + pad, bLng + gridStepDeg - pad)
                        val p3 = project(bLat + gridStepDeg - pad, bLng + gridStepDeg - pad)
                        val p4 = project(bLat + gridStepDeg - pad, bLng + pad)
                        if (p1.x in -240f..(w + 240f) && p1.y in -240f..(h + 240f)) {
                            val parkPath = Path().apply {
                                moveTo(p1.x, p1.y)
                                lineTo(p2.x, p2.y)
                                lineTo(p3.x, p3.y)
                                lineTo(p4.x, p4.y)
                                close()
                            }
                            drawPath(parkPath, color = parkFillColor)
                            drawPath(parkPath, color = parkBorderColor, style = Stroke(width = 1.4f))

                            // Full Detailed park enhancements: walking trail + 3D tree canopy dots
                            if (isFullDetail) {
                                val mid1 = project(bLat + gridStepDeg * 0.25, bLng + gridStepDeg * 0.20)
                                val mid2 = project(bLat + gridStepDeg * 0.72, bLng + gridStepDeg * 0.80)
                                drawLine(
                                    color = parkWalkwayColor,
                                    start = mid1,
                                    end = mid2,
                                    strokeWidth = 3.5f,
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                                )
                                val treeOffsets = listOf(
                                    0.30 to 0.35, 0.65 to 0.30, 0.48 to 0.68, 0.75 to 0.65
                                )
                                treeOffsets.forEachIndexed { idx, (latF, lngF) ->
                                    val tPt = project(bLat + gridStepDeg * latF, bLng + gridStepDeg * lngF)
                                    val treeR = if (idx % 2 == 0) 7.5f else 5.5f
                                    if (is3dExtruded) {
                                        drawCircle(buildingShadow, radius = treeR, center = Offset(tPt.x + 2.5f, tPt.y + 2f))
                                    }
                                    drawCircle(if (idx % 2 == 0) parkTreeDark else parkTreeLight, radius = treeR, center = tPt)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Smooth meandering world-anchored river / waterway (with water sheen in Full Detailed)
            val riverBaseLng = (kotlin.math.floor(centerLng / (gridStepDeg * 8)) * (gridStepDeg * 8)) + gridStepDeg * 3.4
            val riverPath = Path()
            val riverSteps = 26
            for (i in 0..riverSteps) {
                val frac = i.toFloat() / riverSteps
                val rLat = startLat + (endLat - startLat) * frac
                val meander = sin(rLat / (gridStepDeg * 2.4)) * gridStepDeg * 0.9
                val pt = project(rLat, riverBaseLng + meander)
                if (i == 0) riverPath.moveTo(pt.x, pt.y) else riverPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                path = riverPath,
                color = waterEdgeColor,
                style = Stroke(width = 40f, cap = StrokeCap.Round)
            )
            drawPath(
                path = riverPath,
                color = waterFillColor,
                style = Stroke(width = 34f, cap = StrokeCap.Round)
            )
            if (isFullDetail) {
                drawPath(
                    path = riverPath,
                    color = waterSheenColor,
                    style = Stroke(
                        width = 8f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(28f, 20f))
                    )
                )
            }

            // 4. Multi-tier Road Network
            // Minor local streets (Medium & Full Detailed)
            if (showMinor) {
                for (r in startIdxLat..endIdxLat) {
                    if (r % 3 != 0) {
                        val lat = r * gridStepDeg
                        val p1 = project(lat, startLng)
                        val p2 = project(lat, endLng)
                        drawLine(roadCasingColor.copy(alpha = 0.65f), p1, p2, strokeWidth = if (isFullDetail) 7.5f else 6f)
                        drawLine(roadMinorColor, p1, p2, strokeWidth = if (isFullDetail) 5f else 4f)
                    }
                }
                for (c in startIdxLng..endIdxLng) {
                    if (c % 3 != 0) {
                        val lng = c * gridStepDeg
                        val p1 = project(startLat, lng)
                        val p2 = project(endLat, lng)
                        drawLine(roadCasingColor.copy(alpha = 0.65f), p1, p2, strokeWidth = if (isFullDetail) 7.5f else 6f)
                        drawLine(roadMinorColor, p1, p2, strokeWidth = if (isFullDetail) 5f else 4f)
                    }
                }
            }

            // Major avenues & expressways (+ lane markings & live traffic ribbons in Full Detailed)
            for (r in startIdxLat..endIdxLat) {
                if (r % 3 == 0) {
                    val lat = r * gridStepDeg
                    val isHighway = r % 6 == 0
                    val p1 = project(lat, startLng)
                    val p2 = project(lat, endLng)
                    val casingW = if (isHighway) 17f else 12f
                    val fillW = if (isHighway) 13f else 9f
                    drawLine(if (isHighway) roadHighwayCasing else roadCasingColor, p1, p2, strokeWidth = casingW)
                    drawLine(if (isHighway) roadHighwayFill else roadSurfaceColor, p1, p2, strokeWidth = fillW)

                    if (isFullDetail) {
                        // Crisp center dashed lane divider
                        drawLine(
                            color = roadCasingColor.copy(alpha = 0.7f),
                            start = p1,
                            end = p2,
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                        )
                        // Subtle live traffic ribbon along expressways
                        if (isHighway) {
                            val trafficColor = if (abs(r) % 12 == 0) trafficAmber.copy(alpha = 0.55f) else trafficGreen.copy(alpha = 0.50f)
                            drawLine(
                                color = trafficColor,
                                start = Offset(p1.x, p1.y + 3.2f),
                                end = Offset(p2.x, p2.y + 3.2f),
                                strokeWidth = 2.6f
                            )
                        }
                    }
                }
            }
            for (c in startIdxLng..endIdxLng) {
                if (c % 3 == 0) {
                    val lng = c * gridStepDeg
                    val isHighway = c % 6 == 0
                    val p1 = project(startLat, lng)
                    val p2 = project(endLat, lng)
                    val casingW = if (isHighway) 17f else 12f
                    val fillW = if (isHighway) 13f else 9f
                    drawLine(if (isHighway) roadHighwayCasing else roadCasingColor, p1, p2, strokeWidth = casingW)
                    drawLine(if (isHighway) roadHighwayFill else roadSurfaceColor, p1, p2, strokeWidth = fillW)

                    if (isFullDetail) {
                        drawLine(
                            color = roadCasingColor.copy(alpha = 0.7f),
                            start = p1,
                            end = p2,
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                        )
                        if (isHighway) {
                            drawLine(
                                color = trafficGreen.copy(alpha = 0.48f),
                                start = Offset(p1.x + 3.2f, p1.y),
                                end = Offset(p2.x + 3.2f, p2.y),
                                strokeWidth = 2.6f
                            )
                        }
                    }
                }
            }

            // Diagonal boulevard
            val diagBaseLat = kotlin.math.floor(centerLat / (gridStepDeg * 6)) * (gridStepDeg * 6)
            val diagBaseLng = kotlin.math.floor(centerLng / (gridStepDeg * 6)) * (gridStepDeg * 6)
            val dStart = project(diagBaseLat - gridStepDeg * 6, diagBaseLng - gridStepDeg * 4)
            val dEnd = project(diagBaseLat + gridStepDeg * 8, diagBaseLng + gridStepDeg * 8)
            drawLine(roadHighwayCasing, dStart, dEnd, strokeWidth = 15f, cap = StrokeCap.Round)
            drawLine(roadSurfaceColor, dStart, dEnd, strokeWidth = 11f, cap = StrokeCap.Round)
            if (isFullDetail) {
                drawLine(
                    color = roadCasingColor.copy(alpha = 0.75f),
                    start = dStart,
                    end = dEnd,
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                )
            }

            // Full Detailed Crosswalk zebra markings & highway shields at major intersections
            if (isFullDetail && zoomLevel >= 12f) {
                for (r in startIdxLat..endIdxLat) {
                    if (r % 3 == 0) {
                        for (c in startIdxLng..endIdxLng) {
                            if (c % 3 == 0) {
                                val ix = project(r * gridStepDeg, c * gridStepDeg)
                                if (ix.x in 30f..(w - 30f) && ix.y in (topPadPx + 10f)..(h - bottomPadPx - 10f)) {
                                    // Crisp crosswalk lines
                                    for (s in -1..1) {
                                        drawLine(
                                            color = Color(0xFFBDC6D4),
                                            start = Offset(ix.x - 10f, ix.y + s * 3.5f),
                                            end = Offset(ix.x - 5f, ix.y + s * 3.5f),
                                            strokeWidth = 1.8f
                                        )
                                        drawLine(
                                            color = Color(0xFFBDC6D4),
                                            start = Offset(ix.x + 5f, ix.y + s * 3.5f),
                                            end = Offset(ix.x + 10f, ix.y + s * 3.5f),
                                            strokeWidth = 1.8f
                                        )
                                    }
                                    // Highway route shield badge on expressway intersections
                                    if (r % 6 == 0 && c % 6 == 0) {
                                        val code = highwayCodes[abs(r + c) % highwayCodes.size]
                                        val badgeW = 54f
                                        val badgeH = 24f
                                        val rx = ix.x - badgeW / 2f
                                        val ry = ix.y - badgeH / 2f
                                        drawRoundRect(
                                            color = PureWhite,
                                            topLeft = Offset(rx, ry),
                                            size = Size(badgeW, badgeH),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f, 7f)
                                        )
                                        drawRoundRect(
                                            color = roadHighwayCasing,
                                            topLeft = Offset(rx, ry),
                                            size = Size(badgeW, badgeH),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f, 7f),
                                            style = Stroke(width = 1.6f)
                                        )
                                        drawContext.canvas.nativeCanvas.drawText(
                                            code,
                                            ix.x,
                                            ix.y + 6.5f,
                                            shieldTextPaint
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Architectural Buildings:
            // - In 2D mode (Medium / Full Detailed): crisp flat architectural footprints
            // - In 3D mode (Medium): clean white 3D blocks
            // - In 3D mode (Full Detailed): dense multi-tier skyline, glass towers with window floor bands,
            //   rooftop penthouses & directional cast shadows!
            if (showBuildingsLayer) {
                for (r in endIdxLat downTo startIdxLat) {
                    for (c in startIdxLng until endIdxLng) {
                        val cellHash = abs((r * 73856093) xor (c * 19349663)) % 100
                        val isPark = cellHash < 18
                        val buildingThreshold = if (isFullDetail) 26 else 60
                        if (!isPark && cellHash >= buildingThreshold) {
                            val bLat = r * gridStepDeg
                            val bLng = c * gridStepDeg
                            val pad = gridStepDeg * (if (isFullDetail) 0.16 else 0.21)
                            val bl = project(bLat + pad, bLng + pad)
                            val br = project(bLat + pad, bLng + gridStepDeg - pad)
                            val tr = project(bLat + gridStepDeg - pad, bLng + gridStepDeg - pad)
                            val tl = project(bLat + gridStepDeg - pad, bLng + pad)

                            if (bl.x in -120f..(w + 120f) && bl.y in -120f..(h + 120f)) {
                                if (!is3dExtruded) {
                                    // Crisp flat 2D building footprint
                                    val footprint = Path().apply {
                                        moveTo(bl.x, bl.y)
                                        lineTo(br.x, br.y)
                                        lineTo(tr.x, tr.y)
                                        lineTo(tl.x, tl.y)
                                        close()
                                    }
                                    drawPath(footprint, color = buildingFootprint2d)
                                    drawPath(footprint, color = buildingRoofStroke.copy(alpha = 0.7f), style = Stroke(width = 1.1f))
                                } else {
                                    val isLandmarkTower = isFullDetail && (cellHash % 7 == 0)
                                    val stories = when {
                                        isLandmarkTower -> 6 + (cellHash % 4)
                                        isFullDetail -> 2 + (cellHash % 4)
                                        else -> 1 + (cellHash % 3)
                                    }
                                    val scalePerStory = if (isFullDetail) 11.5f else 8.0f
                                    val extrudeHeight = stories * scalePerStory * (0.25f + tiltFactor * 0.95f)

                                    // Directional cast shadow
                                    val shadowShiftX = extrudeHeight * 0.42f
                                    val shadowShiftY = extrudeHeight * 0.24f
                                    val shadowPath = Path().apply {
                                        moveTo(bl.x + shadowShiftX, bl.y + shadowShiftY)
                                        lineTo(br.x + shadowShiftX, br.y + shadowShiftY)
                                        lineTo(tr.x + shadowShiftX, tr.y + shadowShiftY)
                                        lineTo(tl.x + shadowShiftX, tl.y + shadowShiftY)
                                        close()
                                    }
                                    drawPath(shadowPath, color = buildingShadow)

                                    val roofBl = Offset(bl.x, bl.y - extrudeHeight)
                                    val roofBr = Offset(br.x, br.y - extrudeHeight)
                                    val roofTr = Offset(tr.x, tr.y - extrudeHeight)
                                    val roofTl = Offset(tl.x, tl.y - extrudeHeight)

                                    val frontColor = if (isLandmarkTower) towerFrontWall else buildingFrontWall
                                    val sideColor = if (isLandmarkTower) towerSideWall else buildingSideWall
                                    val roofColor = if (isLandmarkTower) towerRoofColor else buildingRoofColor

                                    // Front south facade
                                    val frontPath = Path().apply {
                                        moveTo(bl.x, bl.y)
                                        lineTo(br.x, br.y)
                                        lineTo(roofBr.x, roofBr.y)
                                        lineTo(roofBl.x, roofBl.y)
                                        close()
                                    }
                                    drawPath(frontPath, color = frontColor)

                                    // Right east facade
                                    val sidePath = Path().apply {
                                        moveTo(br.x, br.y)
                                        lineTo(tr.x, tr.y)
                                        lineTo(roofTr.x, roofTr.y)
                                        lineTo(roofBr.x, roofBr.y)
                                        close()
                                    }
                                    drawPath(sidePath, color = sideColor)

                                    // Full Detailed architectural window floor bands on tall towers
                                    if (isFullDetail && stories >= 4) {
                                        val bands = (stories / 2).coerceIn(2, 5)
                                        for (bIdx in 1..bands) {
                                            val frac = bIdx.toFloat() / (bands + 1)
                                            val wy = extrudeHeight * frac
                                            drawLine(
                                                color = towerWindowBand.copy(alpha = 0.72f),
                                                start = Offset(bl.x + 2f, bl.y - wy),
                                                end = Offset(br.x - 2f, br.y - wy),
                                                strokeWidth = 1.6f
                                            )
                                        }
                                    }

                                    // Crisp roof slab
                                    val roofPath = Path().apply {
                                        moveTo(roofBl.x, roofBl.y)
                                        lineTo(roofBr.x, roofBr.y)
                                        lineTo(roofTr.x, roofTr.y)
                                        lineTo(roofTl.x, roofTl.y)
                                        close()
                                    }
                                    drawPath(roofPath, color = roofColor)
                                    drawPath(roofPath, color = buildingRoofStroke, style = Stroke(width = 1.3f))

                                    // Full Detailed stepped rooftop penthouse on landmark towers
                                    if (isLandmarkTower) {
                                        val cx = (roofBl.x + roofBr.x + roofTr.x + roofTl.x) * 0.25f
                                        val cy = (roofBl.y + roofBr.y + roofTr.y + roofTl.y) * 0.25f
                                        val pSize = ((roofBr.x - roofBl.x) * 0.28f).coerceIn(5f, 16f)
                                        val pLift = 9f * tiltFactor
                                        drawRect(
                                            color = towerSideWall,
                                            topLeft = Offset(cx - pSize / 2f, cy - pSize / 2f - pLift),
                                            size = Size(pSize, pSize * 0.7f + pLift)
                                        )
                                        drawRect(
                                            color = PureWhite,
                                            topLeft = Offset(cx - pSize / 2f, cy - pSize / 2f - pLift),
                                            size = Size(pSize, pSize * 0.55f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Clean world-anchored district labels (+ POI landmarks in Full Detailed)
            for (r in startIdxLat..endIdxLat) {
                for (c in startIdxLng..endIdxLng) {
                    if (abs(r) % 3 == 1 && abs(c) % 3 == 1) {
                        val pt = project((r + 0.5) * gridStepDeg, (c + 0.5) * gridStepDeg)
                        if (pt.x in 60f..(w - 60f) && pt.y in (topPadPx + 24f)..(h - bottomPadPx - 24f)) {
                            val labelIdx = abs((r * 17) + (c * 31)) % districtNames.size
                            val label = districtNames[labelIdx]
                            drawContext.canvas.nativeCanvas.drawText(label, pt.x, pt.y, labelHaloPaint)
                            drawContext.canvas.nativeCanvas.drawText(label, pt.x, pt.y, labelTextPaint)
                        }
                    } else if (isFullDetail && abs(r) % 4 == 2 && abs(c) % 4 == 0) {
                        val pt = project((r + 0.35) * gridStepDeg, (c + 0.35) * gridStepDeg)
                        if (pt.x in 40f..(w - 130f) && pt.y in (topPadPx + 28f)..(h - bottomPadPx - 28f)) {
                            val poi = poiLandmarks[abs(r * 13 + c * 7) % poiLandmarks.size]
                            drawCircle(PureWhite, radius = 6.5f, center = pt)
                            drawCircle(ActionBlueLight, radius = 4f, center = pt)
                            drawContext.canvas.nativeCanvas.drawText(poi, pt.x + 11f, pt.y + 6f, poiHaloPaint)
                            drawContext.canvas.nativeCanvas.drawText(poi, pt.x + 11f, pt.y + 6f, poiTextPaint)
                        }
                    }
                }
            }
            } // end offline procedural fallback

            // 7. Multi-city meetup converging arcs when active
            meetupResult?.let { calc ->
                val hubPt = project(calc.latitude, calc.longitude)
                meetupOrigins.forEach { origin ->
                    val oPt = project(origin.latitude, origin.longitude)
                    drawLine(
                        color = ActionBlueLight.copy(alpha = 0.78f),
                        start = oPt,
                        end = hubPt,
                        strokeWidth = 5.5f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                    )
                    drawCircle(color = PureWhite, radius = 11f, center = oPt)
                    drawCircle(color = ActionBlueLight, radius = 6f, center = oPt)
                }
            }

            // 8. Active Road Route Polyline (multi-waypoint corridor with casing + directional dashes)
            //    OR direct vector line to selected friend / pinned destination
            val roadRoute = mapState.activeRoadRoute
            if (roadRoute != null && roadRoute.waypoints.size >= 2) {
                val routeColor = when (roadRoute.transportMode) {
                    "Train" -> Color(0xFF0F766E)
                    "Transit" -> Color(0xFF6D28D9)
                    "Bike" -> LiveGreenLight
                    else -> ActionBlueLight
                }
                val pts = roadRoute.waypoints.map { wp -> project(wp.latitude, wp.longitude) }
                val routePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x, pts[i].y)
                    }
                }
                // Soft atmospheric outer glow + crisp white road casing + primary route ribbon
                drawPath(
                    path = routePath,
                    color = routeColor.copy(alpha = 0.22f),
                    style = Stroke(width = 24f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
                drawPath(
                    path = routePath,
                    color = PureWhite,
                    style = Stroke(width = 13f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
                drawPath(
                    path = routePath,
                    color = routeColor,
                    style = Stroke(width = 8.5f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
                // Crisp subtle directional dash flow along the road corridor
                drawPath(
                    path = routePath,
                    color = PureWhite.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 2.4f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 16f))
                    )
                )
                // Intermediate transfer/corridor stop nodes
                for (i in 1 until pts.size - 1) {
                    drawCircle(color = PureWhite, radius = 7.5f, center = pts[i])
                    drawCircle(color = routeColor, radius = 4.2f, center = pts[i])
                }
            } else {
                val selectedFriend = friends.firstOrNull { it.link.friendUid == mapState.selectedFriendUid }
                val activeTargetOffset = when {
                    selectedFriend != null -> project(selectedFriend.latitude, selectedFriend.longitude)
                    mapState.customDestination != null -> project(
                        mapState.customDestination.latitude,
                        mapState.customDestination.longitude
                    )
                    else -> null
                }

                if (activeTargetOffset != null) {
                    drawLine(
                        color = ActionBlueLight.copy(alpha = 0.22f),
                        start = myOffset,
                        end = activeTargetOffset,
                        strokeWidth = 18f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = ActionBlueLight,
                        start = myOffset,
                        end = activeTargetOffset,
                        strokeWidth = 6.5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Isolated pulsing user halo so the pulse never recomposes the main map canvas or tiles
        IsolatedUserRadarHalo(center = myOffset)

        // User Live Beacon Marker
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (myOffset.x - with(density) { 22.dp.toPx() }).roundToInt(),
                        (myOffset.y - with(density) { 22.dp.toPx() }).roundToInt()
                    )
                }
                .size(44.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(PureWhite)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(ActionBlueLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = "Your live position",
                    tint = PureWhite,
                    modifier = Modifier
                        .size(14.dp)
                        .rotate(telemetry.headingDegrees.toFloat())
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(PureWhite)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(if (telemetry.gpsActive && telemetry.internetActive) LiveGreenLight else OfflineAmber)
            )
        }

        // Live Animated Friend Pins with Name, Distance Away, and Moving Speed
        friends.forEach { friend ->
            AnimatedFriendMapPin(
                friend = friend,
                myLat = telemetry.latitude,
                myLng = telemetry.longitude,
                selected = friend.link.friendUid == mapState.selectedFriendUid,
                project = ::project,
                onClick = { onSelectFriend(friend) }
            )
        }

        // Tracked Device Pins (other phones, paired earbuds/watches, BLE tracker tags)
        devices.filter { it.deviceId != thisPhoneDeviceId }.forEach { dev ->
            val devPos = project(dev.latitude, dev.longitude)
            val isSelected = dev.deviceId == selectedDeviceId
            val pinBorder = when {
                dev.lostModeEnabled -> OfflineAmber
                isSelected -> ActionBlueLight
                else -> LiveGreenLight
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (devPos.x - with(density) { 46.dp.toPx() }).roundToInt(),
                            (devPos.y - with(density) { 48.dp.toPx() }).roundToInt()
                        )
                    }
                    .clickable { onSelectDevice(dev) }
            ) {
                Surface(
                    color = if (dev.lostModeEnabled) OfflineAmber else if (isSelected) ActionBlueLight else PureWhite,
                    shape = RoundedCornerShape(50),
                    shadowElevation = 5.dp
                ) {
                    Text(
                        text = dev.name.take(14),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dev.lostModeEnabled || isSelected) PureWhite else MainTextLight,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(32.dp)
                        .shadow(5.dp, CircleShape)
                        .clip(CircleShape)
                        .background(PureWhite)
                        .border(2.dp, pinBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = deviceCategoryIcon(dev.resolvedCategory()),
                        contentDescription = dev.name,
                        tint = pinBorder,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // AI Co-pilot Plotted Stay & Place Pills (Airbnb / Apple Maps style floating price & name markers)
        mapState.coPilotPins.forEach { pin ->
            val pOff = project(pin.latitude, pin.longitude)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (pOff.x - with(density) { 58.dp.toPx() }).roundToInt(),
                            (pOff.y - with(density) { 46.dp.toPx() }).roundToInt()
                        )
                    }
                    .clickable { onSelectCoPilotPin(pin) }
            ) {
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(50),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .border(1.dp, ActionBlueLight.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (pin.badge.isNotBlank()) pin.badge else pin.title.take(14),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MainTextLight,
                            maxLines = 1
                        )
                        if (pin.badge.isNotBlank()) {
                            Text(
                                text = pin.title.take(12),
                                style = MaterialTheme.typography.labelSmall,
                                color = ActionBlueLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6B46C1))
                        .border(2.dp, PureWhite, CircleShape)
                )
            }
        }

        // Custom Destination or Meetup Hub Marker
        mapState.customDestination?.let { dest ->
            val dOff = project(dest.latitude, dest.longitude)
            val dist = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, dest.latitude, dest.longitude)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset {
                    IntOffset(
                        (dOff.x - with(density) { 64.dp.toPx() }).roundToInt(),
                        (dOff.y - with(density) { 54.dp.toPx() }).roundToInt()
                    )
                }
            ) {
                Surface(
                    color = MainTextLight,
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${dest.label.take(18)} · ${GeoMath.formatDistance(dist)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(ActionBlueLight)
                        .border(2.5.dp, PureWhite, CircleShape)
                )
            }
        }

    }
}

@Composable
private fun IsolatedUserRadarHalo(center: Offset) {
    val pulseTransition = rememberInfiniteTransition(label = "user_radar_pulse")
    val pulseState = pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val p = pulseState.value
        drawCircle(
            color = ActionBlueLight.copy(alpha = (1f - p) * 0.28f),
            radius = 20f + p * 46f,
            center = center
        )
    }
}

@Composable
private fun AnimatedFriendMapPin(
    friend: ConnectedFriend,
    myLat: Double,
    myLng: Double,
    selected: Boolean,
    project: (Double, Double) -> Offset,
    onClick: () -> Unit
) {
    val animLat by animateFloatAsState(
        targetValue = friend.latitude.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "friend_lat_${friend.link.friendUid}"
    )
    val animLng by animateFloatAsState(
        targetValue = friend.longitude.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "friend_lng_${friend.link.friendUid}"
    )

    val pos = project(animLat.toDouble(), animLng.toDouble())
    val distKm = GeoMath.distanceKm(myLat, myLng, animLat.toDouble(), animLng.toDouble())
    val density = LocalDensity.current
    val initials = friend.displayName
        .split(" ")
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .take(2)
        .joinToString("")
        .ifBlank { "F" }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .offset {
                IntOffset(
                    (pos.x - with(density) { 54.dp.toPx() }).roundToInt(),
                    (pos.y - with(density) { 52.dp.toPx() }).roundToInt()
                )
            }
            .clickable(onClick = onClick)
    ) {
        Surface(
            color = if (selected) ActionBlueLight else MainTextLight,
            shape = RoundedCornerShape(50),
            shadowElevation = 5.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = friend.displayName.substringBefore(" ").take(10),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite,
                    fontSize = 11.sp
                )
                Text(
                    text = GeoMath.formatDistance(distKm),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite.copy(alpha = 0.9f),
                    fontSize = 10.sp
                )
                if (friend.isLiveGreen && friend.speedKmh >= 2.0) {
                    Text(
                        text = "${friend.speedKmh.roundToInt()}km/h",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF79D8A4),
                        fontSize = 10.sp
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .size(38.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (selected) ActionBlueLight else PureWhite)
                    .border(2.dp, if (friend.isLiveGreen) LiveGreenLight else OfflineAmber, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) PureWhite else MainTextLight
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(PureWhite)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(if (friend.isLiveGreen) LiveGreenLight else OfflineAmber)
            )
        }
    }
}

private fun buildLightMapStyleJson(detail: MapDetailMode): String {
    val poiVisibility = if (detail == MapDetailMode.FULL_DETAILED) "on" else "off"
    val transitVisibility = if (detail == MapDetailMode.OPTIMIZED) "off" else "simplified"
    return """
    [
      {"elementType":"geometry","stylers":[{"color":"#EDF0F4"}]},
      {"elementType":"labels.text.fill","stylers":[{"color":"#4B5563"}]},
      {"elementType":"labels.text.stroke","stylers":[{"color":"#FFFFFF"}]},
      {"featureType":"poi","stylers":[{"visibility":"$poiVisibility"}]},
      {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#D6EEDB"}]},
      {"featureType":"transit","stylers":[{"visibility":"$transitVisibility"}]},
      {"featureType":"road","elementType":"geometry","stylers":[{"color":"#FFFFFF"}]},
      {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#C5CDD8"}]},
      {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#FAF6E8"}]},
      {"featureType":"road.highway","elementType":"geometry.stroke","stylers":[{"color":"#A7B8D1"}]},
      {"featureType":"water","elementType":"geometry","stylers":[{"color":"#C4E0FA"}]}
    ]
    """.trimIndent()
}

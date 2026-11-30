package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AiTaskState
import com.example.data.model.BleRelayStatus
import com.example.data.model.ConnectedFriend
import com.example.data.model.MapDetailMode
import com.example.data.model.MapDimensionMode
import com.example.data.model.MapSurfaceType
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.MotionTelemetry
import com.example.data.model.SquadGroup
import com.example.data.model.TrackedDevice
import com.example.data.model.UiState
import com.example.ui.MapControlState
import com.example.ui.SheetDetent
import com.example.ui.WaylineOverlay
import com.example.ui.WaylineTab
import com.example.ui.WaylineViewModel
import com.example.ui.components.AddDeviceModal
import com.example.ui.components.CirclePeopleSheet
import com.example.ui.components.DevicesBottomSheetContent
import com.example.ui.components.DevicesSettingsSheet
import com.example.ui.components.InlineValidationText
import com.example.ui.components.MapCoPilotWidget
import com.example.ui.components.NearbyBleRadarModal
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.SpatialMapCanvas
import com.example.ui.components.StackedToastHost
import com.example.ui.components.UberMorphButton
import com.example.ui.components.UberSecondaryButton
import com.example.ui.components.formatChunkedCode
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaylineHomeScreen(
    viewModel: WaylineViewModel,
    isSignedIn: Boolean = false,
    onOpenSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val colors = WaylineTheme.colors

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val mapState by viewModel.mapState.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val activeOverlay by viewModel.activeOverlay.collectAsStateWithLifecycle()
    val sheetDetent by viewModel.sheetDetent.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()
    val selectedMemberUid by viewModel.selectedMemberUid.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val shareWithCircle by viewModel.shareLocationWithCircle.collectAsStateWithLifecycle()
    val meetupOrigins by viewModel.meetupOrigins.collectAsStateWithLifecycle()
    val meetupResultState by viewModel.meetupResultState.collectAsStateWithLifecycle()
    val coAssistantOpen by viewModel.coAssistantOpen.collectAsStateWithLifecycle()
    val wsStatus by viewModel.wsStatus.collectAsStateWithLifecycle()
    val devices by viewModel.devicesState.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.selectedDeviceId.collectAsStateWithLifecycle()
    val bleRelayStatus by viewModel.bleRelayStatus.collectAsStateWithLifecycle()
    val localPhotoOverride by viewModel.localPhotoOverride.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pause continuous accelerometer & throttle GPS updates whenever app goes to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showLayersPopover by remember { mutableStateOf(false) }
    var showCircleSwitcher by remember { mutableStateOf(false) }
    var showDevicesSettings by remember { mutableStateOf(false) }
    var showAddDevice by remember { mutableStateOf(false) }
    var nearbyRadarDeviceId by remember { mutableStateOf<String?>(null) }
    var pendingEnableRelayAfterPerm by remember { mutableStateOf(false) }
    var mapDiagnosticsRequestId by remember { mutableStateOf(0) }

    val friends = (friendsState as? UiState.Success)?.data.orEmpty()
    val profile = (profileState as? UiState.Success)?.data
    val effectiveMyPhotoUrl = localPhotoOverride ?: profile?.photoUrl
    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    val publicGroups = remember(groups) { groups.filterNot { it.id.startsWith("dm_") } }
    val activeGroup = publicGroups.firstOrNull { it.id == selectedGroupId } ?: publicGroups.firstOrNull()
    val circleName = activeGroup?.name ?: "Downtown Crew"
    val selectedMember = friends.firstOrNull { it.link.friendUid == selectedMemberUid }
    val selectedDevice = devices.firstOrNull { it.deviceId == selectedDeviceId }
    val nearbyRadarDevice = devices.firstOrNull { it.deviceId == nearbyRadarDeviceId }
    val meetupResult = (meetupResultState as? AiTaskState.Success)?.data

    // Native Android Back gesture hierarchy
    val handleBack = coAssistantOpen ||
        nearbyRadarDevice != null ||
        showAddDevice ||
        showDevicesSettings ||
        activeOverlay != WaylineOverlay.None ||
        showLayersPopover ||
        showCircleSwitcher ||
        (activeTab == WaylineTab.CIRCLE && (selectedMember != null || sheetDetent == SheetDetent.EXPANDED)) ||
        (activeTab == WaylineTab.DEVICES && (selectedDevice != null || sheetDetent == SheetDetent.EXPANDED)) ||
        activeTab != WaylineTab.CIRCLE

    BackHandler(enabled = handleBack) {
        when {
            nearbyRadarDevice != null -> {
                nearbyRadarDeviceId = null
                viewModel.stopNearbyBleScan()
            }
            showAddDevice -> {
                showAddDevice = false
                viewModel.stopNearbyBleScan()
            }
            showDevicesSettings -> showDevicesSettings = false
            coAssistantOpen -> viewModel.closeCoAssistant()
            activeOverlay != WaylineOverlay.None -> viewModel.closeOverlay()
            showCircleSwitcher -> showCircleSwitcher = false
            showLayersPopover -> showLayersPopover = false
            activeTab == WaylineTab.CIRCLE && selectedMember != null -> viewModel.clearSelectedMember()
            activeTab == WaylineTab.CIRCLE && sheetDetent == SheetDetent.EXPANDED -> viewModel.setSheetDetent(SheetDetent.HALF)
            activeTab == WaylineTab.DEVICES && selectedDevice != null -> viewModel.clearSelectedDevice()
            activeTab == WaylineTab.DEVICES && sheetDetent == SheetDetent.EXPANDED -> viewModel.setSheetDetent(SheetDetent.HALF)
            activeTab != WaylineTab.CIRCLE -> viewModel.selectTab(WaylineTab.CIRCLE)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onLocationPermissionResult()
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val enableAfter = pendingEnableRelayAfterPerm
        pendingEnableRelayAfterPerm = false
        viewModel.onBluetoothPermissionResult(enableRelayAfter = enableAfter)
    }

    LaunchedEffect(Unit) {
        if (!telemetry.hasLocationPermission) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.sheetSurface)
    ) {
        val totalHeight = maxHeight
        val peekHeight = 86.dp
        val halfHeight = (totalHeight * 0.42f).coerceIn(270.dp, 360.dp)
        val expandedHeight = (totalHeight * 0.74f).coerceAtLeast(440.dp)

        val detentTargetHeight = when (sheetDetent) {
            SheetDetent.PEEK -> peekHeight
            SheetDetent.HALF -> halfHeight
            SheetDetent.EXPANDED -> expandedHeight
        }

        // PERSISTENT BASE LAYER: Edge-to-edge 2D/3D Map stays mounted underneath Circle & Devices
        SpatialMapCanvas(
            telemetry = telemetry,
            mapState = mapState,
            friends = friends,
            devices = devices,
            selectedDeviceId = selectedDeviceId,
            thisPhoneDeviceId = viewModel.thisPhoneDeviceId,
            meetupOrigins = meetupOrigins,
            meetupResult = meetupResult,
            bottomContentPadding = detentTargetHeight + WaylineDimens.BottomBarHeight + 16.dp,
            openDiagnosticsRequestId = mapDiagnosticsRequestId,
            onCopiedNotice = viewModel::showBannerMessage,
            onSelectFriend = { friend -> viewModel.selectFriendOnMap(friend, launchEta = false) },
            onSelectDevice = { dev ->
                viewModel.selectTab(WaylineTab.DEVICES)
                viewModel.selectDevice(dev)
            },
            onMapLongClickSetDestination = { lat, lng ->
                viewModel.setCustomDestination("Pinned spot", lat, lng)
            },
            onSelectCoPilotPin = viewModel::focusCoPilotPin,
            modifier = Modifier.fillMaxSize()
        )

        // MAIN MAP-FIRST OVERLAY CONTROLS (Circle OR Devices)
        if (activeTab == WaylineTab.CIRCLE) {
            // Rule 10 (Scrim): dim everything behind Layers popover so it pops off the map cleanly
            AnimatedVisibility(
                visible = showLayersPopover,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x4D151719))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showLayersPopover = false }
                )
            }

            // CIRCLE TOP BAR: Compact Apple Maps-style floating pill left + sleek Chat & Avatar right
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp)
                    .heightIn(min = WaylineDimens.TopBarMinHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = WaylineDimens.TouchTarget)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showCircleSwitcher = true }
                        .testTag("circle_selector_button"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Surface(
                        color = colors.sheetSurface,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.6.dp, colors.hairlineBorder),
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = circleName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = WaylineIcons.ChevronDown,
                                contentDescription = "Switch circle",
                                tint = colors.secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { viewModel.openCircleChat() }
                            .testTag("circle_chat_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = colors.sheetSurface,
                            shape = CircleShape,
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = WaylineIcons.MessageCircle,
                                    contentDescription = "Circle chat",
                                    tint = colors.mainText,
                                    modifier = Modifier.size(WaylineDimens.IconSize)
                                )
                            }
                        }
                    }

                    val myLiveGreen = telemetry.gpsActive && telemetry.internetActive && shareWithCircle
                    Box(
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { viewModel.openEditProfile() }
                            .testTag("open_profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = colors.sheetSurface,
                            shape = CircleShape,
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                ProfileAvatar(
                                    name = profile?.displayName ?: "You",
                                    photoUrl = effectiveMyPhotoUrl,
                                    size = 32.dp,
                                    darkInitialsFallback = true
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(colors.sheetSurface)
                                        .padding(1.5.dp)
                                        .clip(CircleShape)
                                        .background(if (myLiveGreen) colors.liveStatus else colors.secondaryText.copy(alpha = 0.5f))
                                )
                            }
                        }
                    }
                }
            }

            // ACTIVE ROAD ROUTE FLOATING PILL (when a route is plotted by Trip or Co-pilot)
            mapState.activeRoadRoute?.let { route ->
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = WaylineDimens.ScreenGutter, top = 74.dp, end = 76.dp)
                        .testTag("active_route_map_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = transportModeIcon(route.transportMode),
                            contentDescription = route.transportMode,
                            tint = colors.actionBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = route.destinationLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.mainText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${route.durationLabel} · ${com.example.data.service.GeoMath.formatDistance(route.distanceKm)} · ${route.transportMode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.actionBlue,
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.softFill)
                                .clickable { viewModel.openCoAssistant(null) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Sparkles,
                                contentDescription = "Open Trip Co-pilot",
                                tint = colors.mainText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.clearActiveRoadRoute() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Close,
                                contentDescription = "Clear route",
                                tint = colors.secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            } ?: mapState.customDestination?.let { pin ->
                val pinDistKm = com.example.data.service.GeoMath.distanceKm(
                    telemetry.latitude,
                    telemetry.longitude,
                    pin.latitude,
                    pin.longitude
                )
                val roadEstKm = com.example.data.service.GeoMath.estimatedRoadDistanceKm(
                    telemetry.latitude,
                    telemetry.longitude,
                    pin.latitude,
                    pin.longitude
                )
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = WaylineDimens.ScreenGutter, top = 74.dp, end = 76.dp)
                        .testTag("custom_pin_distance_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = WaylineIcons.MapPin,
                            contentDescription = "Pinned spot",
                            tint = colors.actionBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = pin.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.mainText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${com.example.data.service.GeoMath.formatDistance(pinDistKm)} straight · ~${com.example.data.service.GeoMath.formatDistance(roadEstKm)} road",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.actionBlue,
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.actionBlue)
                                .clickable { viewModel.routeToCustomDestination() }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .testTag("route_to_pin_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Route",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onActionBlue
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.clearCustomDestination() }
                                .testTag("clear_pin_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Close,
                                contentDescription = "Clear pin",
                                tint = colors.secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // RIGHT-EDGE COMPACT APPLE MAPS CONTROL RAIL: One-tap 2D/3D + Layers/Tilt + Recenter
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 74.dp, end = WaylineDimens.ScreenGutter),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    shadowElevation = 3.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Direct one-tap 2D <-> 3D switch right on the map!
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 42.dp)
                                .clickable { viewModel.toggleDimensionMode() }
                                .testTag("quick_toggle_2d_3d_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (mapState.dimensionMode == MapDimensionMode.MODE_3D) "3D" else "2D",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (mapState.dimensionMode == MapDimensionMode.MODE_3D) colors.actionBlue else colors.mainText
                            )
                        }
                        HorizontalDivider(
                            thickness = WaylineDimens.DividerThickness,
                            color = colors.divider,
                            modifier = Modifier.width(24.dp)
                        )
                        // Layers, Detail Modes & Tilt Angle control
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 42.dp)
                                .clickable { showLayersPopover = !showLayersPopover }
                                .testTag("open_spatial_layers_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Layers,
                                contentDescription = "Map layers and 3D tilt",
                                tint = if (showLayersPopover) colors.actionBlue else colors.mainText,
                                modifier = Modifier.size(WaylineDimens.IconSize)
                            )
                        }
                        HorizontalDivider(
                            thickness = WaylineDimens.DividerThickness,
                            color = colors.divider,
                            modifier = Modifier.width(24.dp)
                        )
                        // Recenter on my location
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 42.dp)
                                .clickable { viewModel.focusOnMyLocation() }
                                .testTag("recenter_my_location_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Crosshair,
                                contentDescription = "Recenter on my location",
                                tint = colors.actionBlue,
                                modifier = Modifier.size(WaylineDimens.IconSize)
                            )
                        }
                    }
                }

                // Expandable 2D/3D, 3-mode Detail (Optimized / Medium / Full Detailed), and Tilt Popover
                AnimatedVisibility(
                    visible = showLayersPopover,
                    enter = fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(stiffness = Spring.StiffnessMedium)
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(1f, 0f)
                    )
                ) {
                    Surface(
                        color = colors.sheetSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.6.dp, colors.hairlineBorder),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .width(248.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* Absorb stray taps inside popover */ }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Compact segmented 2D | 3D switcher
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.softFill)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                listOf(MapDimensionMode.MODE_2D to "2D Flat", MapDimensionMode.MODE_3D to "3D Tilt").forEach { (dim, label) ->
                                    val selected = mapState.dimensionMode == dim
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) colors.sheetSurface else Color.Transparent)
                                            .clickable {
                                                if (!selected) viewModel.toggleDimensionMode()
                                            }
                                            .testTag("toggle_2d_3d_button_${dim.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.mainText else colors.secondaryText
                                        )
                                    }
                                }
                            }

                            // Map Type: Default · Satellite · Terrain · Clean
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Map type",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText
                                )
                                val surfacePairs = remember {
                                    listOf(
                                        MapSurfaceType.DEFAULT to MapSurfaceType.SATELLITE,
                                        MapSurfaceType.TERRAIN to MapSurfaceType.CLEAN
                                    )
                                }
                                surfacePairs.forEach { (left, right) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(left, right).forEach { type ->
                                            val selected = mapState.surfaceType == type
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (selected) colors.actionBlue else colors.softFill)
                                                    .clickable { viewModel.setSurfaceType(type) }
                                                    .testTag("map_surface_${type.name.lowercase()}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = type.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (selected) colors.onActionBlue else colors.mainText
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Map Details: 3D Buildings + Live Traffic quick toggles
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (mapState.buildingsEnabled) colors.primaryButtonBg else colors.softFill)
                                        .clickable { viewModel.toggleBuildings() }
                                        .testTag("toggle_3d_buildings_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "3D Buildings",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mapState.buildingsEnabled) colors.primaryButtonText else colors.mainText
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (mapState.trafficEnabled) colors.liveStatus else colors.softFill)
                                        .clickable { viewModel.toggleTraffic() }
                                        .testTag("toggle_live_traffic_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Live Traffic",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mapState.trafficEnabled) colors.onActionBlue else colors.mainText
                                    )
                                }
                            }

                            // 3 Detail Modes: Optimized · Medium · Full Detailed
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                MapDetailMode.entries.forEach { mode ->
                                    val active = mapState.detailMode == mode
                                    val subtitle = when (mode) {
                                        MapDetailMode.OPTIMIZED -> "Flat 2D · Fastest"
                                        MapDetailMode.MEDIUM -> "3D vector buildings · Clean"
                                        MapDetailMode.FULL_DETAILED -> "Photorealistic 3D buildings & terrain"
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) colors.primaryButtonBg else colors.softFill)
                                            .clickable {
                                                viewModel.setDetailMode(mode)
                                                showLayersPopover = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                            .testTag("detail_mode_${mode.name.lowercase()}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (active) colors.primaryButtonText else colors.mainText
                                            )
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (active) colors.primaryButtonText.copy(alpha = 0.72f) else colors.secondaryText
                                            )
                                        }
                                        Text(
                                            text = "${if (mode == MapDetailMode.OPTIMIZED) 0 else mode.defaultTilt.roundToInt()}°",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = if (active) colors.primaryButtonText.copy(alpha = 0.85f) else colors.secondaryText
                                        )
                                    }
                                }
                            }

                            // Tilt Angle Slider + One-tap Angle Presets
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Tilt angle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondaryText
                                    )
                                    Text(
                                        text = "${if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0 else mapState.tiltDegrees.roundToInt()}°",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = colors.actionBlue
                                    )
                                }
                                Slider(
                                    value = if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0f else mapState.tiltDegrees,
                                    onValueChange = { viewModel.setTiltDegrees(it) },
                                    valueRange = 0f..67.5f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.primaryButtonBg,
                                        activeTrackColor = colors.actionBlue,
                                        inactiveTrackColor = colors.softFill
                                    ),
                                    modifier = Modifier.testTag("map_tilt_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(0f to "0°", 35f to "35°", 52f to "52°", 67f to "67°").forEach { (angle, lbl) ->
                                        val isAngleActive = (if (mapState.dimensionMode == MapDimensionMode.MODE_2D) 0 else mapState.tiltDegrees.roundToInt()) in (angle.toInt() - 4)..(angle.toInt() + 4)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isAngleActive) colors.actionBlue else colors.softFill)
                                                .clickable { viewModel.setTiltDegrees(angle) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = if (isAngleActive) colors.onActionBlue else colors.mainText
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                thickness = WaylineDimens.DividerThickness,
                                color = colors.divider
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.softFill)
                                    .clickable {
                                        showLayersPopover = false
                                        mapDiagnosticsRequestId += 1
                                    }
                                    .testTag("open_map_diagnostics_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Map diagnostics & engine",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.actionBlue
                                )
                            }
                        }
                    }
                }
            }
        } else if (activeTab == WaylineTab.DEVICES) {
            // DEVICES MAP TOP BAR: Clean Find My layout — floating "Devices" pill left + Add & Settings buttons right
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp)
                    .heightIn(min = WaylineDimens.TopBarMinHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = WaylineIcons.Smartphone,
                            contentDescription = null,
                            tint = colors.actionBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Devices · ${devices.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.mainText
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showAddDevice = true }
                            .testTag("devices_top_add_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = colors.sheetSurface,
                            shape = CircleShape,
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = WaylineIcons.Plus,
                                    contentDescription = "Add device",
                                    tint = colors.mainText,
                                    modifier = Modifier.size(WaylineDimens.IconSize)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showDevicesSettings = true }
                            .testTag("devices_top_settings_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = colors.sheetSurface,
                            shape = CircleShape,
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = WaylineIcons.SlidersHorizontal,
                                    contentDescription = "Device tracking settings",
                                    tint = colors.mainText,
                                    modifier = Modifier.size(WaylineDimens.IconSize)
                                )
                                if (bleRelayStatus.relayEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.liveStatus)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // BOTTOM STACK: (Floating AI Co-pilot Map Widget + Circle People Sheet OR Meetup/Trip full screen) + Persistent Tab Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            when (activeTab) {
                WaylineTab.CIRCLE -> {
                    // Only show Co-pilot pin strip if Co-pilot actively pinned places on the map
                    AnimatedVisibility(
                        visible = mapState.coPilotPins.isNotEmpty() && sheetDetent != SheetDetent.EXPANDED && !showLayersPopover && selectedMember == null,
                        enter = fadeIn(tween(160)),
                        exit = fadeOut(tween(120))
                    ) {
                        ScopedMapCoPilotWidget(
                            viewModel = viewModel,
                            mapState = mapState
                        )
                    }

                    // Draggable People / Member Detail Sheet isolated in its own non-inline scope
                    DraggableBottomSheetFrame(
                        sheetDetent = sheetDetent,
                        peekHeight = peekHeight,
                        halfHeight = halfHeight,
                        expandedHeight = expandedHeight,
                        detentTargetHeight = detentTargetHeight,
                        handleTestTag = "sheet_grabber_handle",
                        onSetDetent = viewModel::setSheetDetent,
                        onCycleDetent = viewModel::cycleSheetDetent
                    ) {
                        CirclePeopleSheet(
                            circleName = circleName,
                            profileState = profileState,
                            friendsState = friendsState,
                            selectedMember = selectedMember,
                            telemetry = telemetry,
                            wsStatus = wsStatus,
                            onConnectCode = viewModel::connectFriendByCode,
                            onSelectFriend = { friend -> viewModel.selectFriendOnMap(friend, launchEta = false) },
                            onClearSelectedMember = viewModel::clearSelectedMember,
                            onMessageFriend = viewModel::openDirectChat,
                            onStartEtaToFriend = { friend -> viewModel.selectFriendOnMap(friend, launchEta = true) },
                            onRemoveFriend = viewModel::removeFriend,
                            onRequestLocationPermission = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onRequestExpandSheet = {
                                if (sheetDetent == SheetDetent.PEEK) {
                                    viewModel.setSheetDetent(SheetDetent.HALF)
                                }
                            },
                            onCopiedNotice = viewModel::showBannerMessage,
                            onRetryLoad = viewModel::retryCloudStreams
                        )
                    }
                }

                WaylineTab.DEVICES -> {
                    DraggableBottomSheetFrame(
                        sheetDetent = sheetDetent,
                        peekHeight = peekHeight,
                        halfHeight = halfHeight,
                        expandedHeight = expandedHeight,
                        detentTargetHeight = detentTargetHeight,
                        handleTestTag = "devices_sheet_grabber_handle",
                        onSetDetent = viewModel::setSheetDetent,
                        onCycleDetent = viewModel::cycleSheetDetent
                    ) {
                        ScopedDevicesBottomSheetContent(
                            viewModel = viewModel,
                            devices = devices,
                            selectedDevice = selectedDevice,
                            telemetry = telemetry,
                            onOpenNearbyRadar = { dev ->
                                nearbyRadarDeviceId = dev.deviceId
                                if (viewModel.hasAllBlePermissions()) {
                                    viewModel.startNearbyBleScan(dev)
                                } else {
                                    val perms = viewModel.requiredBlePermissions()
                                    if (perms.isNotEmpty()) {
                                        blePermissionLauncher.launch(perms)
                                    }
                                }
                            },
                            onOpenAddDevice = { showAddDevice = true }
                        )
                    }
                }

                WaylineTab.MEETUP -> {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ScopedMeetupTab(
                            viewModel = viewModel,
                            meetupOrigins = meetupOrigins,
                            meetupResultState = meetupResultState
                        )
                    }
                }

                WaylineTab.TRIP -> {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ScopedTripTab(
                            viewModel = viewModel,
                            telemetry = telemetry,
                            mapState = mapState,
                            friends = friends
                        )
                    }
                }
            }

            // Continuous 64dp Bottom Tab Bar (Circle · Devices · Meetup · Trip) with fine divider
            WaylineBottomTabBar(
                activeTab = activeTab,
                onSelectTab = viewModel::selectTab
            )
        }

        // FULL-SCREEN OVERLAY LAYER (Replaces bottom tab bar with Chat Composer or Profile Save)
        when (val overlay = activeOverlay) {
            is WaylineOverlay.Chat -> {
                ScopedChatOverlay(
                    viewModel = viewModel,
                    overlay = overlay,
                    activeGroup = activeGroup,
                    publicGroups = publicGroups,
                    friends = friends,
                    mapState = mapState,
                    onOpenCircleSwitcher = { showCircleSwitcher = true }
                )
            }

            WaylineOverlay.EditProfile -> {
                EditProfileScreen(
                    profile = profile,
                    effectivePhotoUrl = effectiveMyPhotoUrl,
                    userKey = viewModel.activeSessionId,
                    circleName = circleName,
                    shareWithCircle = shareWithCircle,
                    wsStatus = wsStatus,
                    isSignedIn = isSignedIn,
                    onSave = viewModel::saveProfile,
                    onOpenPrivacyPolicy = viewModel::openPrivacyPolicy,
                    onOpenSignIn = {
                        viewModel.closeOverlay()
                        onOpenSignIn()
                    },
                    onSignOut = {
                        viewModel.closeOverlay()
                        onSignOut()
                    },
                    onBack = viewModel::closeOverlay,
                    onCopiedNotice = viewModel::showBannerMessage
                )
            }

            WaylineOverlay.PrivacyPolicy -> {
                ScopedPrivacyPolicyOverlay(
                    viewModel = viewModel,
                    isSignedIn = isSignedIn,
                    shareWithCircle = shareWithCircle,
                    bleRelayEnabled = bleRelayStatus.relayEnabled,
                    onToggleBleRelay = { enable ->
                        if (enable && !viewModel.hasAllBlePermissions()) {
                            pendingEnableRelayAfterPerm = true
                            val perms = viewModel.requiredBlePermissions()
                            if (perms.isNotEmpty()) {
                                blePermissionLauncher.launch(perms)
                            } else {
                                viewModel.toggleOfflineBleRelay(true)
                            }
                        } else {
                            viewModel.toggleOfflineBleRelay(enable)
                        }
                    },
                    onSignOut = onSignOut
                )
            }

            WaylineOverlay.None -> Unit
        }

        // Subtle offline reassurance pill whenever network drops
        OfflineStatusBanner(
            visible = !telemetry.internetActive && activeOverlay == WaylineOverlay.None,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        )

        // Isolated toast host so toast animations never recompose the map or sheets
        ScopedToastOverlay(
            viewModel = viewModel,
            topPadding = if (!telemetry.internetActive) 108.dp else 72.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Mini Trip Co-Assistant Drawer (isolated in non-inline scope so token streaming never recomposes map)
    if (coAssistantOpen) {
        ScopedCoAssistantSheet(viewModel = viewModel)
    }

    // Compact Action Sheet for Switching / Creating / Joining Circles
    if (showCircleSwitcher) {
        CircleSwitcherActionSheet(
            groups = publicGroups,
            activeGroupId = activeGroup?.id,
            onSelectGroup = {
                viewModel.selectGroup(it)
                showCircleSwitcher = false
            },
            onCreateGroup = { name ->
                viewModel.createSquadGroup(name, "", emptyList())
                showCircleSwitcher = false
            },
            onJoinGroup = { code ->
                viewModel.joinSquadGroup(code)
                showCircleSwitcher = false
            },
            onDismiss = { showCircleSwitcher = false }
        )
    }

    // Compact Top-Right Devices Tracking Settings Sheet (Hybrid Location, BLE Relay, Find Hub)
    if (showDevicesSettings) {
        DevicesSettingsSheet(
            telemetry = telemetry,
            bleStatus = bleRelayStatus,
            isSignedIn = isSignedIn,
            onToggleBleRelay = { enable ->
                if (enable && !viewModel.hasAllBlePermissions()) {
                    pendingEnableRelayAfterPerm = true
                    val perms = viewModel.requiredBlePermissions()
                    if (perms.isNotEmpty()) {
                        blePermissionLauncher.launch(perms)
                    } else {
                        viewModel.toggleOfflineBleRelay(true)
                    }
                } else {
                    viewModel.toggleOfflineBleRelay(enable)
                }
            },
            onCheckCrowdSightings = viewModel::checkCrowdRelayedSightings,
            onDismiss = { showDevicesSettings = false }
        )
    }

    // Live BLE RSSI Proximity Radar Modal
    nearbyRadarDevice?.let { targetDevice ->
        ScopedNearbyBleRadarModal(
            viewModel = viewModel,
            targetDevice = targetDevice,
            bleStatus = bleRelayStatus,
            onRequestBlePerms = {
                val perms = viewModel.requiredBlePermissions()
                if (perms.isNotEmpty()) blePermissionLauncher.launch(perms)
            },
            onDismiss = {
                nearbyRadarDeviceId = null
                viewModel.stopNearbyBleScan()
            }
        )
    }

    // Add Device / Pair Bonded Earbuds & BLE Trackers Modal
    if (showAddDevice) {
        ScopedAddDeviceModal(
            viewModel = viewModel,
            bleStatus = bleRelayStatus,
            onRequestBlePerms = {
                val perms = viewModel.requiredBlePermissions()
                if (perms.isNotEmpty()) blePermissionLauncher.launch(perms)
            },
            onDismiss = {
                showAddDevice = false
                viewModel.stopNearbyBleScan()
            }
        )
    }
}

@Composable
private fun DraggableBottomSheetFrame(
    sheetDetent: SheetDetent,
    peekHeight: androidx.compose.ui.unit.Dp,
    halfHeight: androidx.compose.ui.unit.Dp,
    expandedHeight: androidx.compose.ui.unit.Dp,
    detentTargetHeight: androidx.compose.ui.unit.Dp,
    handleTestTag: String,
    onSetDetent: (SheetDetent) -> Unit,
    onCycleDetent: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = WaylineTheme.colors
    val density = LocalDensity.current
    var dragHeightOverrideDp by remember { mutableStateOf<Float?>(null) }
    var isDraggingSheet by remember { mutableStateOf(false) }

    val animatedSheetHeight by animateDpAsState(
        targetValue = detentTargetHeight,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.88f),
        label = "sheet_height_$handleTestTag"
    )
    val effectiveSheetHeight = dragHeightOverrideDp?.dp ?: animatedSheetHeight

    val sheetElevation by animateDpAsState(
        targetValue = if (isDraggingSheet) 24.dp else 10.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sheet_elevation_$handleTestTag"
    )
    val handleColor by animateColorAsState(
        targetValue = if (isDraggingSheet) colors.actionBlue else colors.divider,
        animationSpec = tween(160),
        label = "handle_color_$handleTestTag"
    )

    val dragModifier = Modifier.pointerInput(peekHeight, halfHeight, expandedHeight, sheetDetent) {
        var startDp = detentTargetHeight.value
        detectVerticalDragGestures(
            onDragStart = {
                isDraggingSheet = true
                startDp = detentTargetHeight.value
                dragHeightOverrideDp = startDp
            },
            onVerticalDrag = { change, dragAmountPx ->
                change.consume()
                val deltaDp = with(density) { (-dragAmountPx).toDp().value }
                val current = dragHeightOverrideDp ?: startDp
                dragHeightOverrideDp = (current + deltaDp)
                    .coerceIn(peekHeight.value, expandedHeight.value)
            },
            onDragEnd = {
                val finalDp = dragHeightOverrideDp ?: startDp
                val movedDp = finalDp - startDp
                val target = when {
                    movedDp > 24f -> when (sheetDetent) {
                        SheetDetent.PEEK -> if (finalDp > (halfHeight.value + expandedHeight.value) / 2f) SheetDetent.EXPANDED else SheetDetent.HALF
                        SheetDetent.HALF -> SheetDetent.EXPANDED
                        SheetDetent.EXPANDED -> SheetDetent.EXPANDED
                    }
                    movedDp < -24f -> when (sheetDetent) {
                        SheetDetent.EXPANDED -> if (finalDp < (peekHeight.value + halfHeight.value) / 2f) SheetDetent.PEEK else SheetDetent.HALF
                        SheetDetent.HALF -> SheetDetent.PEEK
                        SheetDetent.PEEK -> SheetDetent.PEEK
                    }
                    else -> {
                        val candidates = listOf(
                            SheetDetent.PEEK to peekHeight.value,
                            SheetDetent.HALF to halfHeight.value,
                            SheetDetent.EXPANDED to expandedHeight.value
                        )
                        candidates.minByOrNull { abs(it.second - finalDp) }?.first ?: sheetDetent
                    }
                }
                onSetDetent(target)
                dragHeightOverrideDp = null
                isDraggingSheet = false
            },
            onDragCancel = {
                dragHeightOverrideDp = null
                isDraggingSheet = false
            }
        )
    }

    Surface(
        color = colors.sheetSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = sheetElevation,
        modifier = Modifier
            .fillMaxWidth()
            .height(effectiveSheetHeight)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dragModifier)
                    .clickable(onClick = onCycleDetent)
                    .padding(vertical = 12.dp)
                    .testTag(handleTestTag),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isDraggingSheet) 46.dp else 36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(handleColor)
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ScopedMapCoPilotWidget(
    viewModel: WaylineViewModel,
    mapState: MapControlState
) {
    val coAssistantLoading by viewModel.coAssistantLoading.collectAsStateWithLifecycle()
    val coAssistantProgress by viewModel.coAssistantProgress.collectAsStateWithLifecycle()
    MapCoPilotWidget(
        coPilotPins = mapState.coPilotPins,
        activeRoute = mapState.activeRoadRoute,
        isLoading = coAssistantLoading,
        progressStatus = coAssistantProgress,
        onAskMapQuery = viewModel::askCoPilotFromMapWidget,
        onOpenFullCoPilot = { viewModel.openCoAssistant(null) },
        onFocusPin = viewModel::focusCoPilotPin,
        onSavePinToTrip = viewModel::saveCoPilotPinToTrip,
        onClearMapPins = viewModel::clearCoPilotMapPins,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}

@Composable
private fun ScopedDevicesBottomSheetContent(
    viewModel: WaylineViewModel,
    devices: List<TrackedDevice>,
    selectedDevice: TrackedDevice?,
    telemetry: MotionTelemetry,
    onOpenNearbyRadar: (TrackedDevice) -> Unit,
    onOpenAddDevice: () -> Unit
) {
    val ringingDeviceId by viewModel.ringingDeviceId.collectAsStateWithLifecycle()
    DevicesBottomSheetContent(
        devices = devices,
        thisPhoneDeviceId = viewModel.thisPhoneDeviceId,
        selectedDevice = selectedDevice,
        ringingDeviceId = ringingDeviceId,
        telemetry = telemetry,
        onSelectDevice = viewModel::selectDevice,
        onClearSelectedDevice = viewModel::clearSelectedDevice,
        onPlayOrStopSound = viewModel::playOrStopDeviceSound,
        onOpenNearbyRadar = onOpenNearbyRadar,
        onUpdateLostMode = viewModel::updateDeviceLostMode,
        onRouteToDevice = viewModel::routeToDevice,
        onRemoveDevice = viewModel::removeTrackedDevice,
        onOpenAddDevice = onOpenAddDevice
    )
}

@Composable
private fun ScopedMeetupTab(
    viewModel: WaylineViewModel,
    meetupOrigins: List<MeetupOriginPoint>,
    meetupResultState: AiTaskState<MeetupCalculationResult>
) {
    val meetupProgress by viewModel.meetupProgress.collectAsStateWithLifecycle()
    val tripsState by viewModel.tripsState.collectAsStateWithLifecycle()
    MeetupTabScreen(
        origins = meetupOrigins,
        meetupState = meetupResultState,
        meetupProgress = meetupProgress,
        tripsState = tripsState,
        onAddOrigin = viewModel::addMeetupOrigin,
        onRemoveOrigin = viewModel::removeMeetupOrigin,
        onUseLiveFriends = viewModel::addLiveFriendsToMeetup,
        onComputeMeetup = viewModel::computeShortestMeetup,
        onSaveTrip = viewModel::saveCurrentMeetupTrip,
        onShareToCircle = viewModel::shareMeetupToCircleChat,
        onOpenOnMap = { lat, lng ->
            viewModel.selectTab(WaylineTab.CIRCLE)
            viewModel.setSheetDetent(SheetDetent.PEEK)
            viewModel.focusOnCoordinate(lat, lng)
        },
        onCompleteTrip = viewModel::completeTrip,
        onDeleteTrip = viewModel::deleteTrip,
        onRetryTrips = viewModel::retryCloudStreams
    )
}

@Composable
private fun ScopedTripTab(
    viewModel: WaylineViewModel,
    telemetry: MotionTelemetry,
    mapState: MapControlState,
    friends: List<ConnectedFriend>
) {
    val stopwatch by viewModel.stopwatchState.collectAsStateWithLifecycle()
    val tripChecklist by viewModel.tripChecklist.collectAsStateWithLifecycle()
    val coAssistantLoading by viewModel.coAssistantLoading.collectAsStateWithLifecycle()
    val coAssistantProgress by viewModel.coAssistantProgress.collectAsStateWithLifecycle()
    val aiAccuracyState by viewModel.aiAccuracyState.collectAsStateWithLifecycle()
    val aiPrecisionProgress by viewModel.aiPrecisionProgress.collectAsStateWithLifecycle()
    val tripHistory by viewModel.tripHistory.collectAsStateWithLifecycle()
    TripTabScreen(
        telemetry = telemetry,
        stopwatch = stopwatch,
        activeRoadRoute = mapState.activeRoadRoute,
        friends = friends,
        checklist = tripChecklist,
        coAssistantLoading = coAssistantLoading,
        coAssistantProgress = coAssistantProgress,
        aiAccuracyState = aiAccuracyState,
        aiPrecisionProgress = aiPrecisionProgress,
        tripHistory = tripHistory,
        onSearchAndPlanTrip = viewModel::searchAndPlanTrip,
        onSelectQuickDestination = viewModel::selectQuickTripDestination,
        onSelectTransportMode = viewModel::selectTransportMode,
        onShowRouteOnMap = viewModel::showRouteOnMap,
        onOpenCoAssistant = viewModel::openCoAssistant,
        onToggleStopwatch = viewModel::toggleStopwatch,
        onResetStopwatch = viewModel::resetStopwatch,
        onRunAiPrecisionBoost = viewModel::runAiLocationPrecisionBoost,
        onAddChecklistStop = { viewModel.addChecklistStop(it) },
        onToggleChecklistStop = viewModel::toggleChecklistStop,
        onRemoveChecklistStop = viewModel::removeChecklistStop,
        onOpenTripTargetOnMap = { lat, lng ->
            viewModel.selectTab(WaylineTab.CIRCLE)
            viewModel.setSheetDetent(SheetDetent.PEEK)
            viewModel.focusOnCoordinate(lat, lng)
        }
    )
}

@Composable
private fun ScopedChatOverlay(
    viewModel: WaylineViewModel,
    overlay: WaylineOverlay.Chat,
    activeGroup: SquadGroup?,
    publicGroups: List<SquadGroup>,
    friends: List<ConnectedFriend>,
    mapState: MapControlState,
    onOpenCircleSwitcher: () -> Unit
) {
    val chatMessagesState by viewModel.activeChatMessagesState.collectAsStateWithLifecycle()
    val chatDrafts by viewModel.chatDrafts.collectAsStateWithLifecycle()
    val tripsState by viewModel.tripsState.collectAsStateWithLifecycle()
    val trips = (tripsState as? UiState.Success)?.data.orEmpty()
    ChatScreen(
        chat = overlay,
        currentUserId = viewModel.activeSessionId,
        activeGroup = activeGroup,
        groups = publicGroups,
        friends = friends,
        trips = trips,
        activeRoadRoute = mapState.activeRoadRoute,
        messagesState = chatMessagesState,
        draftText = chatDrafts[overlay.threadId].orEmpty(),
        customDestination = mapState.customDestination,
        onDraftChange = { viewModel.updateChatDraft(overlay.threadId, it) },
        onSendMessage = viewModel::sendChatMessage,
        onSelectCircle = viewModel::openCircleChatById,
        onSelectDirectFriend = viewModel::openDirectChat,
        onOpenCircleSwitcher = onOpenCircleSwitcher,
        onShareLiveLocation = viewModel::shareMyLiveLocationToChat,
        onShareTripPlan = viewModel::shareTripPlanToActiveChat,
        onShareActiveRoute = viewModel::shareActiveRouteToActiveChat,
        onShareCustomDestination = viewModel::sharePlaceToActiveChat,
        onOpenPlaceOnMap = viewModel::openPlaceOnMapFromChat,
        onOpenMap = viewModel::closeOverlay,
        onBack = viewModel::closeOverlay,
        onCopiedNotice = viewModel::showBannerMessage,
        onRetryLoad = viewModel::retryCloudStreams
    )
}

@Composable
private fun ScopedPrivacyPolicyOverlay(
    viewModel: WaylineViewModel,
    isSignedIn: Boolean,
    shareWithCircle: Boolean,
    bleRelayEnabled: Boolean,
    onToggleBleRelay: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    PrivacyPolicyScreen(
        isSignedIn = isSignedIn,
        showInAppControls = true,
        shareWithCircle = shareWithCircle,
        bleRelayEnabled = bleRelayEnabled,
        isDeletingAccount = isDeletingAccount,
        onToggleShareWithCircle = viewModel::setShareLocationWithCircle,
        onToggleBleRelay = onToggleBleRelay,
        onClearLocalData = viewModel::clearLocalAppData,
        onConfirmDeleteCloudData = {
            viewModel.deleteCloudAccountAndData(onComplete = onSignOut)
        },
        onBack = viewModel::closeOverlay
    )
}

@Composable
private fun ScopedCoAssistantSheet(
    viewModel: WaylineViewModel
) {
    val coAssistantMessages by viewModel.coAssistantMessages.collectAsStateWithLifecycle()
    val coAssistantLoading by viewModel.coAssistantLoading.collectAsStateWithLifecycle()
    val coAssistantProgress by viewModel.coAssistantProgress.collectAsStateWithLifecycle()
    val longTermMemory by viewModel.longTermMemory.collectAsStateWithLifecycle()
    val shortTermMemory by viewModel.shortTermMemory.collectAsStateWithLifecycle()
    TripCoAssistantSheet(
        messages = coAssistantMessages,
        isLoading = coAssistantLoading,
        progressStatus = coAssistantProgress,
        longTermMemory = longTermMemory,
        shortTermMemory = shortTermMemory,
        onSendPrompt = { viewModel.sendCoAssistantMessage(it) },
        onShowRouteOnMap = viewModel::showRouteOnMap,
        onApplyRouteToTrip = { route, stops -> viewModel.applyRouteToTrip(route, stops) },
        onPinStayOnMap = viewModel::pinStayOnMap,
        onShowAllStaysOnMap = viewModel::showAllStaysOnMap,
        onAddStayToStops = viewModel::addStayToTripStops,
        onRemoveLongTermFact = viewModel::removeLongTermFact,
        onNewSession = viewModel::startNewCoAssistantSession,
        onClearLongTermMemory = viewModel::clearLongTermMemory,
        onDismiss = viewModel::closeCoAssistant
    )
}

@Composable
private fun ScopedNearbyBleRadarModal(
    viewModel: WaylineViewModel,
    targetDevice: TrackedDevice,
    bleStatus: BleRelayStatus,
    onRequestBlePerms: () -> Unit,
    onDismiss: () -> Unit
) {
    val scannedBleDevices by viewModel.scannedBleDevices.collectAsStateWithLifecycle()
    val ringingDeviceId by viewModel.ringingDeviceId.collectAsStateWithLifecycle()
    NearbyBleRadarModal(
        device = targetDevice,
        scannedDevices = scannedBleDevices,
        bleStatus = bleStatus,
        isRinging = ringingDeviceId == targetDevice.deviceId,
        onRescan = {
            if (viewModel.hasAllBlePermissions()) {
                viewModel.startNearbyBleScan(targetDevice)
            } else {
                onRequestBlePerms()
            }
        },
        onPlayOrStopSound = { viewModel.playOrStopDeviceSound(targetDevice) },
        onDismiss = onDismiss
    )
}

@Composable
private fun ScopedAddDeviceModal(
    viewModel: WaylineViewModel,
    bleStatus: BleRelayStatus,
    onRequestBlePerms: () -> Unit,
    onDismiss: () -> Unit
) {
    val scannedBleDevices by viewModel.scannedBleDevices.collectAsStateWithLifecycle()
    val bondedAccessories = remember(bleStatus.hasBluetoothPermissions) {
        viewModel.getBondedBluetoothAccessories()
    }
    AddDeviceModal(
        bondedAccessories = bondedAccessories,
        scannedDevices = scannedBleDevices,
        bleStatus = bleStatus,
        onScanBle = {
            if (viewModel.hasAllBlePermissions()) {
                viewModel.startNearbyBleScan(null)
            } else {
                onRequestBlePerms()
            }
        },
        onAddDevice = { name, category, bleAddr, token ->
            viewModel.addTrackedDevice(name, category, bleAddr, token)
        },
        onDismiss = onDismiss
    )
}

@Composable
private fun ScopedToastOverlay(
    viewModel: WaylineViewModel,
    topPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val toasts by viewModel.toasts.collectAsStateWithLifecycle()
    StackedToastHost(
        toasts = toasts,
        onDismiss = viewModel::dismissToast,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = topPadding)
    )
}

/**
 * 64 dp Bottom Tab Bar: one continuous pure white surface with a fine top divider,
 * 3 equal-width tabs (Circle · Meetup · Trip), 22 dp Lucide icon above short label.
 * Active icon and label turn #005BC7 blue together.
 */
@Composable
private fun WaylineBottomTabBar(
    activeTab: WaylineTab,
    onSelectTab: (WaylineTab) -> Unit
) {
    val colors = WaylineTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.sheetSurface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(WaylineDimens.BottomBarHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTabItem(
                label = stringResource(R.string.nav_circle),
                icon = WaylineIcons.Users,
                selected = activeTab == WaylineTab.CIRCLE,
                onClick = { onSelectTab(WaylineTab.CIRCLE) },
                testTag = "nav_tab_circle",
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = stringResource(R.string.nav_devices),
                icon = WaylineIcons.Smartphone,
                selected = activeTab == WaylineTab.DEVICES,
                onClick = { onSelectTab(WaylineTab.DEVICES) },
                testTag = "nav_tab_devices",
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = stringResource(R.string.nav_meetup),
                icon = WaylineIcons.MapPin,
                selected = activeTab == WaylineTab.MEETUP,
                onClick = { onSelectTab(WaylineTab.MEETUP) },
                testTag = "nav_tab_meetup",
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = stringResource(R.string.nav_trip),
                icon = WaylineIcons.Compass,
                selected = activeTab == WaylineTab.TRIP,
                onClick = { onSelectTab(WaylineTab.TRIP) },
                testTag = "nav_tab_trip",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    val tint by animateColorAsState(
        targetValue = if (selected) colors.actionBlue else colors.secondaryText,
        animationSpec = tween(160),
        label = "tab_tint_$label"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = WaylineDimens.TouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(WaylineDimens.TabIconSize)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CircleSwitcherActionSheet(
    groups: List<SquadGroup>,
    activeGroupId: String?,
    onSelectGroup: (String) -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    var mode by remember { mutableStateOf("list") } // list | create | join
    var textInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.sheetSurface,
        scrimColor = Color(0x52151719)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (mode) {
                        "create" -> "New circle"
                        "join" -> "Join circle"
                        else -> "Circles"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText
                )
                if (mode != "list") {
                    TextButton(onClick = { mode = "list"; textInput = "" }) {
                        Text("Back", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                    }
                }
            }
            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            when (mode) {
                "list" -> {
                    groups.forEach { group ->
                        val selected = group.id == activeGroupId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable { onSelectGroup(group.id) }
                                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) colors.actionBlue else colors.mainText
                                )
                                Text(
                                    text = "${group.memberUids.size} members · ${group.joinCode}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = WaylineIcons.Check,
                                    contentDescription = "Selected",
                                    tint = colors.actionBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = WaylineDimens.DividerThickness,
                            color = colors.divider,
                            modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UberMorphButton(
                            text = "New circle",
                            onClick = { mode = "create"; textInput = "" },
                            modifier = Modifier.weight(1f)
                        )
                        UberSecondaryButton(
                            text = "Join code",
                            onClick = { mode = "join"; textInput = "" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                "create", "join" -> {
                    val cleanChars = textInput.filter { it.isLetterOrDigit() }
                    val isValid = if (mode == "create") textInput.trim().length >= 2 else cleanChars.length >= 6
                    val hintMessage = when {
                        textInput.isEmpty() && mode == "create" -> "Enter at least 2 characters"
                        textInput.isEmpty() && mode == "join" -> "Codes auto-group as you type (e.g. GRP-WAY1-01)"
                        mode == "create" && !isValid -> "Name needs at least 2 characters"
                        mode == "join" && !isValid -> "${6 - cleanChars.length} more characters needed"
                        mode == "create" -> "Ready to create circle"
                        else -> "Valid code · Ready to join"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = WaylineDimens.TouchTarget)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (textInput.isEmpty()) {
                                Text(
                                    text = if (mode == "create") "Circle name (e.g. Weekend Crew)" else "Code (e.g. GRP-WAY1-01)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.secondaryText
                                )
                            }
                            BasicTextField(
                                value = textInput,
                                onValueChange = { raw ->
                                    textInput = if (mode == "join") {
                                        formatChunkedCode(raw, prefix = "GRP")
                                    } else {
                                        raw.take(40)
                                    }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                                cursorBrush = SolidColor(colors.actionBlue),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        InlineValidationText(
                            message = hintMessage,
                            isValid = isValid,
                            isError = textInput.isNotEmpty() && !isValid
                        )

                        UberMorphButton(
                            text = if (mode == "create") "Create circle" else "Join circle",
                            onClick = {
                                if (mode == "create") onCreateGroup(textInput.trim()) else onJoinGroup(textInput.trim())
                            },
                            enabled = isValid
                        )
                    }
                }
            }
        }
    }
}

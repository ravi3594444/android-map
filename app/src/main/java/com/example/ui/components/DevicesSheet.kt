package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BleRelayStatus
import com.example.data.model.DeviceCategory
import com.example.data.model.LocationSourceMode
import com.example.data.model.MotionTelemetry
import com.example.data.model.ScannedBleDevice
import com.example.data.model.TrackedDevice
import com.example.data.service.GeoMath
import com.example.ui.theme.OfflineAmber
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Clean Apple Find My-style draggable bottom sheet for the Devices tab.
 * Keeps the live map unobstructed above while showing flat, scannable device rows
 * and clean 1-tap actions (Play Sound, Find Nearby, Lost Mode, Route).
 */
@Composable
fun DevicesBottomSheetContent(
    devices: List<TrackedDevice>,
    thisPhoneDeviceId: String,
    selectedDevice: TrackedDevice?,
    ringingDeviceId: String?,
    telemetry: MotionTelemetry,
    onSelectDevice: (TrackedDevice) -> Unit,
    onClearSelectedDevice: () -> Unit,
    onPlayOrStopSound: (TrackedDevice) -> Unit,
    onOpenNearbyRadar: (TrackedDevice) -> Unit,
    onUpdateLostMode: (TrackedDevice, Boolean, String?) -> Unit,
    onRouteToDevice: (TrackedDevice) -> Unit,
    onRemoveDevice: (TrackedDevice) -> Unit,
    onOpenAddDevice: () -> Unit
) {
    val colors = WaylineTheme.colors

    if (selectedDevice != null) {
        DeviceDetailSheetContent(
            device = selectedDevice,
            isThisPhone = selectedDevice.deviceId == thisPhoneDeviceId,
            isRinging = ringingDeviceId == selectedDevice.deviceId,
            telemetry = telemetry,
            onBack = onClearSelectedDevice,
            onPlayOrStopSound = { onPlayOrStopSound(selectedDevice) },
            onOpenNearbyRadar = { onOpenNearbyRadar(selectedDevice) },
            onUpdateLostMode = { enabled, msg -> onUpdateLostMode(selectedDevice, enabled, msg) },
            onRouteToDevice = { onRouteToDevice(selectedDevice) },
            onRemoveDevice = { onRemoveDevice(selectedDevice) }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.devices_heading),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText
                )
                Surface(
                    color = colors.softFill,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(onClick = onOpenAddDevice)
                        .testTag("devices_sheet_add_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = WaylineIcons.Plus,
                            contentDescription = "Add device",
                            tint = colors.actionBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.actionBlue
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = WaylineDimens.DividerThickness,
                color = colors.divider,
                modifier = Modifier.padding(top = 6.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(devices, key = { it.deviceId.ifBlank { it.id } }) { device ->
                    val isThisPhone = device.deviceId == thisPhoneDeviceId
                    val isRinging = ringingDeviceId == device.deviceId
                    DeviceListRow(
                        device = device,
                        isThisPhone = isThisPhone,
                        isRinging = isRinging,
                        telemetry = telemetry,
                        onClick = { onSelectDevice(device) }
                    )
                    HorizontalDivider(
                        thickness = WaylineDimens.DividerThickness,
                        color = colors.divider,
                        modifier = Modifier.padding(start = 74.dp, end = WaylineDimens.ScreenGutter)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceListRow(
    device: TrackedDevice,
    isThisPhone: Boolean,
    isRinging: Boolean,
    telemetry: MotionTelemetry,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    val distKm = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, device.latitude, device.longitude)
    val source = device.resolvedSource()

    val statusLine = when {
        isRinging -> "Ringing loud alarm chime…"
        device.lostModeEnabled -> "Lost Mode · ${device.lostModeMessage?.take(28) ?: "Active"}"
        isThisPhone -> "With You · ${source.label}"
        source == LocationSourceMode.LAST_DISCONNECTED -> "Last disconnected · ${GeoMath.formatRelativeTime(device.lastDisconnectedAt.takeIf { it > 0L } ?: device.lastSeenAt)}"
        device.isOfflineRelayed || source == LocationSourceMode.BLE_CROWD_RELAY -> "BLE Relayed · ${GeoMath.formatRelativeTime(device.lastSeenAt)}"
        else -> "${GeoMath.formatDistance(distKm)} · ${GeoMath.formatRelativeTime(device.lastSeenAt)}"
    }

    val statusTint = when {
        isRinging -> Color(0xFFDC2626)
        device.lostModeEnabled -> OfflineAmber
        isThisPhone -> colors.liveStatus
        else -> colors.secondaryText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp)
            .testTag("device_row_${device.deviceId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    when {
                        device.lostModeEnabled -> OfflineAmber.copy(alpha = 0.14f)
                        isThisPhone -> colors.actionBlue.copy(alpha = 0.12f)
                        else -> colors.softFill
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = deviceCategoryIcon(device.resolvedCategory()),
                contentDescription = device.resolvedCategory().label,
                tint = when {
                    device.lostModeEnabled -> OfflineAmber
                    isThisPhone -> colors.actionBlue
                    else -> colors.mainText
                },
                modifier = Modifier.size(21.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.mainText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isThisPhone) {
                    Text(
                        text = "This phone",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.actionBlue
                    )
                }
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = statusTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (device.batteryPercent in 0..100) {
            val lowBatt = device.batteryPercent <= 15
            Text(
                text = "${device.batteryPercent}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (lowBatt) OfflineAmber else colors.secondaryText
            )
        }
    }
}

@Composable
private fun DeviceDetailSheetContent(
    device: TrackedDevice,
    isThisPhone: Boolean,
    isRinging: Boolean,
    telemetry: MotionTelemetry,
    onBack: () -> Unit,
    onPlayOrStopSound: () -> Unit,
    onOpenNearbyRadar: () -> Unit,
    onUpdateLostMode: (Boolean, String?) -> Unit,
    onRouteToDevice: () -> Unit,
    onRemoveDevice: () -> Unit
) {
    val colors = WaylineTheme.colors
    var editingLostMode by remember(device.deviceId) { mutableStateOf(false) }
    var lostMessageInput by remember(device.deviceId, device.lostModeMessage) {
        mutableStateOf(device.lostModeMessage.orEmpty())
    }
    val distKm = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, device.latitude, device.longitude)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.softFill)
                        .clickable(onClick = onBack)
                        .testTag("device_detail_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = WaylineIcons.ArrowLeft,
                        contentDescription = "Back to devices",
                        tint = colors.mainText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.mainText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val battPart = if (device.batteryPercent in 0..100) " · ${device.batteryPercent}%" else ""
                    val distPart = if (isThisPhone) "With You" else GeoMath.formatDistance(distKm)
                    Text(
                        text = "$distPart · ${device.resolvedSource().label}$battPart",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (device.lostModeEnabled) OfflineAmber else colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (device.lostModeEnabled) {
            item {
                Surface(
                    color = OfflineAmber.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.8.dp, OfflineAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = WaylineIcons.ShieldAlert,
                            contentDescription = "Lost Mode active",
                            tint = OfflineAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lost Mode Enabled",
                                style = MaterialTheme.typography.labelLarge,
                                color = OfflineAmber
                            )
                            Text(
                                text = device.lostModeMessage?.takeIf { it.isNotBlank() }
                                    ?: "Marked lost · Add a return phone number below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mainText
                            )
                        }
                    }
                }
            }
        }

        // Clean 2x2 Find My Action Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeviceActionTile(
                        title = if (isRinging) "Stop Sound" else "Play Sound",
                        subtitle = if (isRinging) "Ringing 85% alarm" else if (isThisPhone) "Loud chime" else "Ring remotely",
                        icon = WaylineIcons.Volume2,
                        accent = if (isRinging) Color(0xFFDC2626) else colors.actionBlue,
                        active = isRinging,
                        onClick = onPlayOrStopSound,
                        testTag = "device_play_sound_button",
                        modifier = Modifier.weight(1f)
                    )
                    DeviceActionTile(
                        title = "Find Nearby",
                        subtitle = "BLE signal radar",
                        icon = WaylineIcons.Radio,
                        accent = colors.liveStatus,
                        active = false,
                        onClick = onOpenNearbyRadar,
                        testTag = "device_find_nearby_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeviceActionTile(
                        title = if (device.lostModeEnabled) "Lost Mode On" else "Lost Mode",
                        subtitle = if (device.lostModeEnabled) "Edit contact note" else "Mark as lost",
                        icon = WaylineIcons.ShieldAlert,
                        accent = OfflineAmber,
                        active = device.lostModeEnabled,
                        onClick = { editingLostMode = !editingLostMode },
                        testTag = "device_lost_mode_button",
                        modifier = Modifier.weight(1f)
                    )
                    DeviceActionTile(
                        title = "Directions",
                        subtitle = "Route to pin",
                        icon = WaylineIcons.Navigation,
                        accent = colors.mainText,
                        active = false,
                        onClick = onRouteToDevice,
                        testTag = "device_directions_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Inline Lost Mode editor
        item {
            AnimatedVisibility(visible = editingLostMode) {
                Surface(
                    color = colors.softFill,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Lost Mode return message",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.mainText
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.sheetSurface)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (lostMessageInput.isEmpty()) {
                                Text(
                                    text = "e.g. Lost phone — please call 555-0199",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryText
                                )
                            }
                            BasicTextField(
                                value = lostMessageInput,
                                onValueChange = { lostMessageInput = it.take(240) },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.mainText),
                                cursorBrush = SolidColor(colors.actionBlue),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UberMorphButton(
                                text = if (device.lostModeEnabled) "Update Lost Mode" else "Enable Lost Mode",
                                onClick = {
                                    onUpdateLostMode(true, lostMessageInput.trim().ifBlank { null })
                                    editingLostMode = false
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (device.lostModeEnabled) {
                                UberSecondaryButton(
                                    text = "Turn Off",
                                    onClick = {
                                        onUpdateLostMode(false, null)
                                        editingLostMode = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isThisPhone) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = onRemoveDevice,
                        modifier = Modifier.testTag("device_remove_button")
                    ) {
                        Text(
                            text = "Remove device",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    Surface(
        color = if (active) accent.copy(alpha = 0.14f) else colors.softFill,
        shape = RoundedCornerShape(14.dp),
        border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.45f)) else null,
        modifier = modifier
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) accent else colors.mainText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact top-right Settings Sheet for Devices:
 * Houses Offline BLE Crowd-Relay toggle, Hybrid Wi-Fi/Cell/GPS source & low-battery checkpoints,
 * and a 1-tap Android Find Hub shortcut without cluttering the map viewport.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSettingsSheet(
    telemetry: MotionTelemetry,
    bleStatus: BleRelayStatus,
    isSignedIn: Boolean,
    onToggleBleRelay: (Boolean) -> Unit,
    onCheckCrowdSightings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current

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
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Device & Offline Tracking",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.mainText
            )

            // 1. Hybrid Location Engine + Low-Battery Checkpoints
            Surface(
                color = colors.softFill,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (telemetry.locationSource == LocationSourceMode.WIFI_CELL_NETWORK) WaylineIcons.Wifi else WaylineIcons.Crosshair,
                                contentDescription = null,
                                tint = colors.actionBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Hybrid Location Engine",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                        }
                        Text(
                            text = telemetry.locationSource.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.actionBlue
                        )
                    }
                    val battLabel = if (telemetry.batteryPercent in 0..100) "${telemetry.batteryPercent}% battery" else "Battery monitored"
                    Text(
                        text = "±${telemetry.accuracyMeters.roundToInt()}m accuracy · $battLabel · Auto-pins to cloud at 15%, 10% & 5% and flushes before shutdown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }

            // 2. Offline BLE Crowd-Relay (Android 14/15+ Foreground Service + Service UUID)
            Surface(
                color = colors.softFill,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Bluetooth,
                                contentDescription = null,
                                tint = if (bleStatus.relayEnabled) colors.liveStatus else colors.mainText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Offline BLE Crowd-Relay",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.mainText
                                )
                                Text(
                                    text = bleStatus.statusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText
                                )
                            }
                        }
                        Switch(
                            checked = bleStatus.relayEnabled,
                            onCheckedChange = onToggleBleRelay,
                            colors = SwitchDefaults.colors(checkedTrackColor = colors.liveStatus),
                            modifier = Modifier.testTag("ble_relay_toggle_switch")
                        )
                    }

                    if (!bleStatus.hasBluetoothPermissions || !bleStatus.bluetoothEnabled) {
                        val needsPermission = !bleStatus.hasBluetoothPermissions
                        Surface(
                            color = colors.sheetSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (needsPermission) {
                                        "Nearby devices permission is disabled."
                                    } else {
                                        "Bluetooth is turned off on this device."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        if (needsPermission) {
                                            openAppSettings(context)
                                        } else {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.onFailure { openAppSettings(context) }
                                        }
                                    },
                                    modifier = Modifier.testTag("ble_settings_recovery_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_open_settings),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.actionBlue
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Relayed sightings: ${bleStatus.relayedSightingsCount}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.secondaryText
                        )
                        if (isSignedIn) {
                            TextButton(
                                onClick = onCheckCrowdSightings,
                                modifier = Modifier.testTag("check_ble_sightings_button")
                            ) {
                                Text(
                                    text = "Check sightings",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.actionBlue
                                )
                            }
                        }
                    }
                }
            }

            // 3. Honest Powered-Off Hardware Note + 1-Tap Android System Find Hub Settings
            Surface(
                color = colors.softFill,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Powered-off tracking (Android Find Hub)",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.mainText
                        )
                        Text(
                            text = "Android cuts third-party Bluetooth after full power-off. Enable system Find Hub on supported hardware for powered-off tracking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText
                        )
                    }
                    Surface(
                        color = colors.sheetSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.6.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            }
                            .testTag("open_android_find_hub_settings")
                    ) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.actionBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Live BLE RSSI Proximity Radar Modal for finding nearby paired tags, earbuds, or phones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyBleRadarModal(
    device: TrackedDevice,
    scannedDevices: List<ScannedBleDevice>,
    bleStatus: BleRelayStatus,
    isRinging: Boolean,
    onRescan: () -> Unit,
    onPlayOrStopSound: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val liveMatch = scannedDevices.firstOrNull { scanned ->
        (scanned.deviceToken != null && scanned.deviceToken.equals(device.deviceToken, ignoreCase = true)) ||
            (!device.bleAddress.isNullOrBlank() && scanned.address.equals(device.bleAddress, ignoreCase = true))
    }

    val infinite = rememberInfiniteTransition(label = "nearby_ble_radar")
    val ringPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_wave"
    )

    val proximityLabel = when {
        liveMatch == null -> if (bleStatus.scanningActive) "Searching Bluetooth signal…" else bleStatus.statusMessage
        liveMatch.estimatedMeters < 1.5 -> "Immediate · Right next to you"
        liveMatch.estimatedMeters < 5.0 -> "Near · Getting warmer"
        else -> "Far · Move around to strengthen signal"
    }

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
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Find ${device.name}",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.mainText
            )

            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center
            ) {
                val activeColor = if (liveMatch != null) colors.liveStatus else colors.actionBlue
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxR = size.minDimension * 0.48f
                    listOf(0.38f, 0.68f, 0.96f).forEach { frac ->
                        drawCircle(
                            color = activeColor.copy(alpha = 0.16f),
                            radius = maxR * frac,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                    drawCircle(
                        color = activeColor.copy(alpha = (1f - ringPhase) * 0.34f),
                        radius = maxR * (0.24f + 0.74f * ringPhase)
                    )
                    drawCircle(
                        color = activeColor,
                        radius = 28.dp.toPx()
                    )
                }
                Icon(
                    imageVector = deviceCategoryIcon(device.resolvedCategory()),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            if (liveMatch != null) {
                Text(
                    text = String.format(Locale.US, "~%.1f m", liveMatch.estimatedMeters),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        fontSize = 34.sp
                    ),
                    color = colors.mainText
                )
                Text(
                    text = "$proximityLabel · ${liveMatch.rssiDbm} dBm",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.liveStatus
                )
            } else if (!bleStatus.hasBluetoothPermissions || !bleStatus.bluetoothEnabled) {
                val needsPermission = !bleStatus.hasBluetoothPermissions
                QuickMapErrorCard(
                    title = if (needsPermission) "Bluetooth permission required" else "Bluetooth is turned off",
                    rawErrorMessage = if (needsPermission) {
                        "Allow Nearby devices access in Android Settings so Quick Map can measure signal strength."
                    } else {
                        "Turn on Bluetooth to locate nearby tags, earbuds, or phones."
                    },
                    retryLabel = "Rescan",
                    onRetry = onRescan,
                    secondaryLabel = stringResource(R.string.action_open_settings),
                    onSecondaryAction = {
                        if (needsPermission) {
                            openAppSettings(context)
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure { openAppSettings(context) }
                        }
                    },
                    testTag = "ble_radar_permission_error_card"
                )
            } else {
                Text(
                    text = proximityLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UberMorphButton(
                    text = if (isRinging) "Stop Sound" else "Play Sound",
                    onClick = onPlayOrStopSound,
                    modifier = Modifier.weight(1f)
                )
                UberSecondaryButton(
                    text = "Rescan BLE",
                    onClick = onRescan,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Add Device & Pair BLE Accessories Modal:
 * Supports 1-tap pairing of bonded Bluetooth earbuds/watches (for automatic ACTION_ACL_DISCONNECTED
 * charging-case pinning), live nearby Quick Map BLE scanning, and manual tracker registration.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDeviceModal(
    bondedAccessories: List<Pair<String, String>>,
    scannedDevices: List<ScannedBleDevice>,
    bleStatus: BleRelayStatus,
    onScanBle: () -> Unit,
    onAddDevice: (name: String, category: DeviceCategory, bleAddress: String?, deviceToken: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    var nameInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DeviceCategory.EARBUDS) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.sheetSurface,
        scrimColor = Color(0x52151719)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Add Device or Tag",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText
                )
            }

            // 1. Bonded Bluetooth Earbuds & Watches (automatic case-disconnect pinning!)
            if (bondedAccessories.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Paired Bluetooth accessories (auto-pins when put in case)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                        bondedAccessories.take(5).forEach { (btName, btAddr) ->
                            val inferredCat = inferCategoryFromName(btName)
                            Surface(
                                color = colors.softFill,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddDevice(btName, inferredCat, btAddr, null)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = deviceCategoryIcon(inferredCat),
                                        contentDescription = null,
                                        tint = colors.actionBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = btName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.mainText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Tap to track · Last-disconnected pin",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.secondaryText
                                        )
                                    }
                                    Icon(
                                        imageVector = WaylineIcons.Plus,
                                        contentDescription = "Pair accessory",
                                        tint = colors.actionBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Nearby Quick Map BLE Beacon Scanner
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nearby Quick Map BLE beacons",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                        TextButton(
                            onClick = onScanBle,
                            modifier = Modifier.testTag("scan_nearby_ble_button")
                        ) {
                            Text(
                                text = if (bleStatus.scanningActive) "Scanning…" else "Scan",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.actionBlue
                            )
                        }
                    }

                    if (scannedDevices.isEmpty()) {
                        Text(
                            text = bleStatus.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText
                        )
                    } else {
                        scannedDevices.take(4).forEach { tag ->
                            Surface(
                                color = colors.softFill,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddDevice(
                                            tag.name,
                                            if (tag.isQuickMapBeacon) DeviceCategory.TAG else inferCategoryFromName(tag.name),
                                            tag.address,
                                            tag.deviceToken
                                        )
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tag.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.mainText
                                        )
                                        Text(
                                            text = String.format(Locale.US, "~%.1fm · %d dBm", tag.estimatedMeters, tag.rssiDbm),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colors.liveStatus
                                        )
                                    }
                                    Text(
                                        text = "Pair",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.actionBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Manual Device / Tracker Registration
            item {
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Register manually",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DeviceCategory.entries) { cat ->
                            val selected = cat == selectedCategory
                            Surface(
                                color = if (selected) colors.primaryButtonBg else colors.softFill,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { selectedCategory = cat }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = deviceCategoryIcon(cat),
                                        contentDescription = null,
                                        tint = if (selected) colors.primaryButtonText else colors.mainText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.primaryButtonText else colors.mainText
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = WaylineDimens.TouchTarget)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.softFill)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (nameInput.isEmpty()) {
                            Text(
                                text = "Device name (e.g. Pixel Buds Pro, Keys Tag)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondaryText
                            )
                        }
                        BasicTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(48) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                            cursorBrush = SolidColor(colors.actionBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_device_name_input")
                        )
                    }

                    UberMorphButton(
                        text = "Add Device",
                        enabled = nameInput.trim().length >= 2,
                        onClick = {
                            onAddDevice(nameInput.trim(), selectedCategory, null, null)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("confirm_add_device_button")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

fun deviceCategoryIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.PHONE -> WaylineIcons.Smartphone
    DeviceCategory.EARBUDS -> WaylineIcons.Headphones
    DeviceCategory.TABLET -> WaylineIcons.Tablet
    DeviceCategory.TAG -> WaylineIcons.Tag
    DeviceCategory.WATCH -> WaylineIcons.Watch
    DeviceCategory.LAPTOP -> WaylineIcons.Laptop
}

private fun inferCategoryFromName(name: String): DeviceCategory {
    val lower = name.lowercase(Locale.US)
    return when {
        listOf("bud", "pod", "ear", "head", "audio", "sony wf", "wh-").any { it in lower } -> DeviceCategory.EARBUDS
        listOf("watch", "band", "fitbit", "garmin").any { it in lower } -> DeviceCategory.WATCH
        listOf("tab", "ipad").any { it in lower } -> DeviceCategory.TABLET
        listOf("book", "laptop", "pc").any { it in lower } -> DeviceCategory.LAPTOP
        listOf("tag", "tile", "chipolo", "pebble").any { it in lower } -> DeviceCategory.TAG
        else -> DeviceCategory.EARBUDS
    }
}

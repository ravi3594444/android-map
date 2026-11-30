package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiAccuracyResult
import com.example.data.model.AiTaskState
import com.example.data.model.ConnectedFriend
import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.StopwatchEtaState
import com.example.data.model.TransportModeOption
import com.example.data.model.TripChecklistItem
import com.example.data.service.GeoMath
import com.example.ui.TripLogEntry
import com.example.ui.components.OdometerText
import com.example.ui.components.QuickMapErrorCard
import com.example.ui.components.SteppedProgressBanner
import com.example.ui.components.UberMorphButton
import com.example.ui.components.UberSecondaryButton
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import java.util.Locale

@Composable
fun TripTabScreen(
    telemetry: MotionTelemetry,
    stopwatch: StopwatchEtaState,
    activeRoadRoute: RoadRouteOverlay?,
    friends: List<ConnectedFriend>,
    checklist: List<TripChecklistItem>,
    coAssistantLoading: Boolean,
    coAssistantProgress: Pair<Float, String>?,
    aiAccuracyState: AiTaskState<AiAccuracyResult>,
    aiPrecisionProgress: Pair<Float, String>? = null,
    tripHistory: List<TripLogEntry>,
    onSearchAndPlanTrip: (String) -> Unit,
    onSelectQuickDestination: (String, Double, Double) -> Unit,
    onSelectTransportMode: (String) -> Unit,
    onShowRouteOnMap: (RoadRouteOverlay) -> Unit,
    onOpenCoAssistant: (String?) -> Unit,
    onToggleStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onRunAiPrecisionBoost: () -> Unit,
    onAddChecklistStop: (String) -> Unit,
    onToggleChecklistStop: (String) -> Unit,
    onRemoveChecklistStop: (String) -> Unit,
    onOpenTripTargetOnMap: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    var destinationQuery by remember { mutableStateOf("") }
    var newStopText by remember { mutableStateOf("") }
    var showRouteSteps by remember { mutableStateOf(false) }
    var showJourneyStops by remember { mutableStateOf(false) }
    var showSensors by remember { mutableStateOf(false) }
    var showStops by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .statusBarsPadding()
    ) {
        // Minimal top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.sheetSurface)
                .heightIn(min = WaylineDimens.TopBarMinHeight)
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.nav_trip),
                style = MaterialTheme.typography.displaySmall,
                color = colors.mainText
            )
            Surface(
                color = colors.primaryButtonBg,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable { onOpenCoAssistant(null) }
                    .testTag("open_trip_copilot_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = WaylineIcons.Sparkles,
                        contentDescription = "Open Co-pilot",
                        tint = colors.primaryButtonText,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Co-pilot",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primaryButtonText
                    )
                }
            }
        }
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Clean "Where to?" search & 1-word quick picks
            item(key = "trip_search_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.sheetSurface)
                        .padding(top = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WaylineDimens.ScreenGutter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Search,
                                contentDescription = null,
                                tint = colors.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (destinationQuery.isEmpty()) {
                                    Text(
                                        text = "Where to?",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = destinationQuery,
                                    onValueChange = { destinationQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                                    cursorBrush = SolidColor(colors.actionBlue),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (destinationQuery.isNotBlank() && !coAssistantLoading) {
                                                onSearchAndPlanTrip(destinationQuery)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("trip_where_to_input")
                                )
                            }
                            if (destinationQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = WaylineIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.secondaryText,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { destinationQuery = "" }
                                )
                            }
                        }

                        val canSearch = destinationQuery.isNotBlank() && !coAssistantLoading
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (canSearch) colors.primaryButtonBg else colors.softFill)
                                .clickable(enabled = canSearch) { onSearchAndPlanTrip(destinationQuery) }
                                .padding(horizontal = 18.dp)
                                .testTag("trip_plan_route_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (coAssistantLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.actionBlue,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = "Go",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canSearch) colors.primaryButtonText else colors.secondaryText
                                )
                            }
                        }
                    }

                    if (coAssistantLoading && coAssistantProgress != null) {
                        SteppedProgressBanner(
                            progress = coAssistantProgress.first,
                            statusLabel = coAssistantProgress.second,
                            modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(friends.take(2), key = { "quick_f_${it.link.friendUid}" }) { friend ->
                            QuickPickPill(
                                label = friend.displayName.substringBefore(" "),
                                onClick = {
                                    onSelectQuickDestination(friend.displayName, friend.latitude, friend.longitude)
                                }
                            )
                        }
                        items(GeoMath.PresetIndiaCities.take(3), key = { "quick_c_${it.id}" }) { city ->
                            QuickPickPill(
                                label = city.label.substringBefore(","),
                                onClick = {
                                    onSelectQuickDestination(city.label, city.latitude, city.longitude)
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
            }

            // 2. Active Route (compact mode pills + clean card with collapsible steps)
            if (activeRoadRoute != null) {
                item(key = "trip_active_route") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activeRoadRoute.transportOptions, key = { it.mode }) { option ->
                                CompactModePill(
                                    option = option,
                                    selected = activeRoadRoute.transportMode == option.mode,
                                    onClick = { onSelectTransportMode(option.mode) }
                                )
                            }
                        }

                        Surface(
                            color = colors.sheetSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = WaylineDimens.ScreenGutter)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = activeRoadRoute.destinationLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.mainText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${activeRoadRoute.durationLabel} · ${GeoMath.formatDistance(activeRoadRoute.distanceKm)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colors.secondaryText,
                                            maxLines = 1
                                        )
                                    }
                                    if (activeRoadRoute.estimatedCost.isNotBlank()) {
                                        Text(
                                            text = activeRoadRoute.estimatedCost,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.liveStatus
                                        )
                                    }
                                }

                                UberMorphButton(
                                    text = "Show on map",
                                    onClick = { onShowRouteOnMap(activeRoadRoute) },
                                    testTag = "trip_show_route_on_map_button",
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (activeRoadRoute.steps.isNotEmpty()) {
                                    HorizontalDivider(
                                        thickness = WaylineDimens.DividerThickness,
                                        color = colors.divider
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 36.dp)
                                            .clickable { showRouteSteps = !showRouteSteps },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Steps (${activeRoadRoute.steps.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.secondaryText
                                        )
                                        Icon(
                                            imageVector = WaylineIcons.ChevronDown,
                                            contentDescription = "Toggle route steps",
                                            tint = colors.secondaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    AnimatedVisibility(visible = showRouteSteps) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            activeRoadRoute.steps.forEachIndexed { idx, step ->
                                                val isLast = idx == activeRoadRoute.steps.lastIndex
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (isLast) colors.liveStatus else colors.actionBlue
                                                            )
                                                    )
                                                    Text(
                                                        text = step.instruction,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.mainText,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = step.durationLabel,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = colors.secondaryText
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Minimalist Live Timer Card
            item(key = "trip_stopwatch") {
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter)
                        .animateContentSize()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                stopwatch.running && stopwatch.isCurrentlyStopped -> colors.offlineStatus
                                                stopwatch.running -> colors.liveStatus
                                                else -> colors.secondaryText.copy(alpha = 0.4f)
                                            }
                                        )
                                )
                                Text(
                                    text = stopwatch.targetLabel.ifBlank { "Trip timer" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (stopwatch.running) {
                                    Surface(
                                        color = if (stopwatch.isCurrentlyStopped) colors.offlineStatus.copy(alpha = 0.14f)
                                        else colors.liveStatus.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = if (stopwatch.isCurrentlyStopped) {
                                                "Stopped · ${formatShortDuration(stopwatch.currentStopDurationMs)}"
                                            } else {
                                                "Moving"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = if (stopwatch.isCurrentlyStopped) colors.offlineStatus else colors.liveStatus,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (stopwatch.targetLat != null && stopwatch.targetLng != null) {
                                TextButton(
                                    onClick = { onOpenTripTargetOnMap(stopwatch.targetLat, stopwatch.targetLng) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("Map", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                                }
                            }
                        }

                        OdometerText(
                            text = GeoMath.formatStopwatch(stopwatch.elapsedMs),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 40.sp,
                                lineHeight = 46.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.mainText,
                            modifier = Modifier.testTag("stopwatch_elapsed_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            TripStatItem(
                                label = "Covered",
                                value = GeoMath.formatDistance(stopwatch.traveledDistanceKm),
                                valueColor = colors.mainText,
                                modifier = Modifier.weight(1f)
                            )
                            TripStatItem(
                                label = "Left",
                                value = GeoMath.formatDistance(stopwatch.distanceKm),
                                valueColor = colors.mainText,
                                modifier = Modifier.weight(1f)
                            )
                            TripStatItem(
                                label = "ETA",
                                value = GeoMath.formatEtaMinutes(stopwatch.estimatedMinutesRemaining),
                                valueColor = colors.actionBlue,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Compact Journey Speed Strip (Now · High · Avg · Low km/h)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SpeedMiniStat(
                                label = "Now",
                                value = formatSpeedValue(stopwatch.currentFusedSpeedKmh),
                                valueColor = if (stopwatch.isCurrentlyStopped) colors.offlineStatus else colors.actionBlue,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMiniStat(
                                label = "High",
                                value = formatSpeedValue(stopwatch.peakSpeedKmh),
                                valueColor = colors.mainText,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMiniStat(
                                label = "Avg",
                                value = formatSpeedValue(stopwatch.averageSpeedKmh),
                                valueColor = colors.mainText,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMiniStat(
                                label = "Low",
                                value = stopwatch.minMovingSpeedKmh?.let { formatSpeedValue(it) } ?: "—",
                                valueColor = colors.secondaryText,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            UberMorphButton(
                                text = if (stopwatch.running) stringResource(R.string.pause_stopwatch) else stringResource(R.string.start_stopwatch),
                                onClick = onToggleStopwatch,
                                leadingIcon = if (stopwatch.running) WaylineIcons.Pause else WaylineIcons.Play,
                                testTag = "stopwatch_toggle_button",
                                modifier = Modifier.weight(1f)
                            )
                            UberSecondaryButton(
                                text = "",
                                onClick = onResetStopwatch,
                                leadingIcon = WaylineIcons.RotateCcw,
                                testTag = "stopwatch_reset_button",
                                modifier = Modifier.width(52.dp)
                            )
                        }

                        if (aiPrecisionProgress != null) {
                            SteppedProgressBanner(
                                progress = aiPrecisionProgress.first,
                                statusLabel = aiPrecisionProgress.second
                            )
                        }

                        // Auto-detected Journey Stops (phone accelerometer + GPS)
                        if (stopwatch.stops.isNotEmpty() || stopwatch.elapsedMs > 0L) {
                            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp)
                                    .clickable { showJourneyStops = !showJourneyStops }
                                    .testTag("journey_stops_toggle_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Detected stops (${stopwatch.stops.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.secondaryText
                                )
                                Text(
                                    text = if (stopwatch.stoppedTimeMs > 0L) {
                                        "Stopped ${formatShortDuration(stopwatch.stoppedTimeMs)}"
                                    } else {
                                        "No stops"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (stopwatch.stops.isNotEmpty()) colors.offlineStatus else colors.secondaryText
                                )
                            }

                            AnimatedVisibility(visible = showJourneyStops && stopwatch.stops.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    stopwatch.stops.asReversed().forEach { stop ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.softFill)
                                                .clickable { onOpenTripTargetOnMap(stop.latitude, stop.longitude) }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Stop #${stop.index}${if (stop.endedAtMs == null) " · Now" else ""}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colors.mainText
                                                )
                                                Text(
                                                    text = "${formatShortDuration(stop.durationMs)} · ${String.format(Locale.US, "%.4f, %.4f", stop.latitude, stop.longitude)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = colors.secondaryText
                                                )
                                            }
                                            Text(
                                                text = "Map",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.actionBlue
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .clickable { showSensors = !showSensors },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sensors & AI",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.secondaryText
                            )
                            Icon(
                                imageVector = WaylineIcons.ChevronDown,
                                contentDescription = "Toggle sensor details",
                                tint = colors.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        AnimatedVisibility(visible = showSensors || aiAccuracyState is AiTaskState.Success || aiAccuracyState is AiTaskState.Error) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TripKeyValueRow(
                                    label = "Speed",
                                    value = "${String.format(Locale.US, "%.1f", telemetry.fusedSpeedKmh)} km/h"
                                )
                                TripKeyValueRow(
                                    label = "GPS accuracy",
                                    value = "±${telemetry.accuracyMeters.toInt()} m"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "AI precision",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondaryText
                                    )
                                    Surface(
                                        color = colors.softFill,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 34.dp)
                                            .clickable(enabled = aiAccuracyState !is AiTaskState.Loading) {
                                                onRunAiPrecisionBoost()
                                            }
                                            .testTag("ai_precision_boost_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (aiAccuracyState is AiTaskState.Loading) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(13.dp),
                                                    color = colors.actionBlue,
                                                    strokeWidth = 1.8.dp
                                                )
                                            } else {
                                                Text(
                                                    text = stringResource(R.string.ai_enhance_location),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.actionBlue
                                                )
                                            }
                                        }
                                    }
                                }
                                when (aiAccuracyState) {
                                    is AiTaskState.Success -> {
                                        val res = aiAccuracyState.data
                                        Text(
                                            text = "${res.motionState} · ${res.confidencePercent}% — ${res.insightSummary}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.liveStatus
                                        )
                                    }
                                    is AiTaskState.Error -> {
                                        QuickMapErrorCard(
                                            title = "AI boost unavailable",
                                            rawErrorMessage = aiAccuracyState.message,
                                            onRetry = onRunAiPrecisionBoost,
                                            testTag = "ai_precision_error_card"
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }

            // 4. Minimal Collapsible Stops Drawer
            item(key = "trip_checklist_section") {
                val expandedStops = checklist.isNotEmpty() || showStops
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter)
                        .animateContentSize()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .clickable { showStops = !showStops },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Stops",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.mainText
                            )
                            Text(
                                text = if (checklist.isNotEmpty()) "${checklist.count { it.completed }}/${checklist.size}" else "+ Add",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = colors.actionBlue
                            )
                        }

                        if (expandedStops) {
                            checklist.forEach { stop ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleChecklistStop(stop.id) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(if (stop.completed) colors.liveStatus else Color.Transparent)
                                            .border(
                                                1.5.dp,
                                                if (stop.completed) colors.liveStatus else colors.secondaryText.copy(alpha = 0.5f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (stop.completed) {
                                            Icon(
                                                imageVector = WaylineIcons.Check,
                                                contentDescription = "Done",
                                                tint = colors.onActionBlue,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stop.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = if (stop.completed) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (stop.completed) colors.secondaryText else colors.mainText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onRemoveChecklistStop(stop.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = WaylineIcons.Close,
                                            contentDescription = "Remove stop",
                                            tint = colors.secondaryText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.softFill)
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (newStopText.isEmpty()) {
                                        Text(
                                            text = "Add a stop…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.secondaryText
                                        )
                                    }
                                    BasicTextField(
                                        value = newStopText,
                                        onValueChange = { newStopText = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.mainText),
                                        cursorBrush = SolidColor(colors.actionBlue),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                if (newStopText.isNotBlank()) {
                                                    onAddChecklistStop(newStopText)
                                                    newStopText = ""
                                                }
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (newStopText.isNotBlank()) {
                                            onAddChecklistStop(newStopText)
                                            newStopText = ""
                                        }
                                    },
                                    enabled = newStopText.isNotBlank()
                                ) {
                                    Text("Add", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                                }
                            }
                        }
                    }
                }
            }

            // 5. Minimal Collapsible History Drawer (only clutters nothing when empty)
            if (tripHistory.isNotEmpty()) {
                item(key = "trip_history_card") {
                    Surface(
                        color = colors.sheetSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(0.6.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WaylineDimens.ScreenGutter)
                            .animateContentSize()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp)
                                    .clickable { showHistory = !showHistory },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "History",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText
                                )
                                Text(
                                    text = "${tripHistory.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = colors.secondaryText
                                )
                            }

                            AnimatedVisibility(visible = showHistory) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    tripHistory.take(8).forEach { entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .clickable(enabled = entry.targetLat != null && entry.targetLng != null) {
                                                    if (entry.targetLat != null && entry.targetLng != null) {
                                                        onOpenTripTargetOnMap(entry.targetLat, entry.targetLng)
                                                    }
                                                },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.destinationLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.mainText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "High ${formatSpeedValue(entry.peakSpeedKmh)} · Avg ${formatSpeedValue(entry.averageSpeedKmh)} km/h · ${entry.stopCount} stop${if (entry.stopCount == 1) "" else "s"}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = colors.secondaryText,
                                                    maxLines = 1
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = "${GeoMath.formatStopwatch(entry.elapsedMs)} · ${GeoMath.formatDistance(if (entry.traveledDistanceKm > 0.01) entry.traveledDistanceKm else entry.distanceKm)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = colors.secondaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPickPill(
    label: String,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.softFill,
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.mainText,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactModePill(
    option: TransportModeOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    val containerColor = if (selected) colors.primaryButtonBg else colors.sheetSurface
    val contentColor = if (selected) colors.primaryButtonText else colors.mainText
    val subColor = if (selected) colors.primaryButtonText.copy(alpha = 0.72f) else colors.secondaryText

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = if (selected) null else BorderStroke(0.6.dp, colors.hairlineBorder),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("transport_mode_${option.mode.lowercase(Locale.US)}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = transportModeIcon(option.mode),
                contentDescription = option.mode,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = option.durationLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = contentColor,
                    maxLines = 1
                )
                Text(
                    text = option.mode,
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TripStatItem(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryText
        )
        OdometerText(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor
        )
    }
}

@Composable
private fun SpeedMiniStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1
        )
    }
}

private fun formatSpeedValue(kmh: Double): String {
    return if (kmh < 0.1) "0.0" else String.format(Locale.US, "%.1f", kmh)
}

private fun formatShortDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins > 0L) String.format(Locale.US, "%dm %02ds", mins, secs) else "${secs}s"
}

@Composable
private fun TripKeyValueRow(
    label: String,
    value: String
) {
    val colors = WaylineTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = colors.mainText
        )
    }
}

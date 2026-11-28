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
import androidx.compose.foundation.layout.defaultMinSize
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

/**
 * Publishable Trip Screen (benchmarked against Google Maps, Transit, Citymapper, Uber):
 * - Clean top bar: "Trip" (32sp) + "Co-pilot" pill + "AI boost" action
 * - Uber-style "Where to?" live web route search bar + quick destination strip (trailing peek)
 * - Citymapper/Transit horizontal multi-modal comparison cards (Car / Train / Transit / Bike / Walk)
 * - Visual step-by-step Route Timeline with 1-tap "Show route on map"
 * - Live Odometer Stopwatch & Accelerometer ETA HUD (with progressive disclosure for raw telemetry)
 * - Interactive Trip Plan Stops checklist (manual or populated by Co-pilot) + History
 */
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
    var showRawTelemetry by remember { mutableStateOf(false) }
    var showStopsComposer by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .statusBarsPadding()
    ) {
        // Clean Top Bar: Crisp title + single Co-pilot pill (zero competing header noise)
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
                        contentDescription = "Open Trip Co-pilot",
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
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // SECTION 1: Uber-clean "Where to?" Route Planner & Quick Picks
            item(key = "trip_search_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.sheetSurface)
                        .padding(top = 14.dp, bottom = 16.dp),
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Search,
                                contentDescription = null,
                                tint = colors.mainText,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (destinationQuery.isEmpty()) {
                                    Text(
                                        text = "Where to? Airport, station, city…",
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (canSearch) colors.primaryButtonBg else colors.softFill)
                                .clickable(enabled = canSearch) { onSearchAndPlanTrip(destinationQuery) }
                                .padding(horizontal = 16.dp)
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
                                    text = "Plan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canSearch) colors.primaryButtonText else colors.secondaryText
                                )
                            }
                        }
                    }

                    // Live agent search/tool-call status banner directly inline
                    if (coAssistantLoading && coAssistantProgress != null) {
                        SteppedProgressBanner(
                            progress = coAssistantProgress.first,
                            statusLabel = coAssistantProgress.second,
                            modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                        )
                    }

                    // Clean trailing-peek quick picks (up to 2 friends + 3 major hubs)
                    LazyRow(
                        contentPadding = PaddingValues(start = WaylineDimens.ScreenGutter, end = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(friends.take(2), key = { "quick_f_${it.link.friendUid}" }) { friend ->
                            QuickDestinationChip(
                                label = friend.displayName.substringBefore(" "),
                                subtitle = GeoMath.formatDistance(
                                    GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, friend.latitude, friend.longitude)
                                ),
                                onClick = {
                                    onSelectQuickDestination(friend.displayName, friend.latitude, friend.longitude)
                                }
                            )
                        }
                        items(GeoMath.PresetIndiaCities.take(4), key = { "quick_c_${it.id}" }) { city ->
                            QuickDestinationChip(
                                label = city.label.substringBefore(","),
                                subtitle = GeoMath.formatDistance(
                                    GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, city.latitude, city.longitude)
                                ),
                                onClick = {
                                    onSelectQuickDestination(city.label, city.latitude, city.longitude)
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
            }

            // SECTION 2: Active Multi-Modal Route Comparison & Visual Timeline (Citymapper / Transit benchmark)
            if (activeRoadRoute != null) {
                item(key = "trip_active_route") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                            .animateContentSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Header row: Route title + live advice
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = WaylineDimens.ScreenGutter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Route options",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText
                                )
                                Text(
                                    text = activeRoadRoute.destinationLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.mainText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    onOpenCoAssistant("Compare train, metro, bus, and cab timings for ${activeRoadRoute.destinationLabel} right now")
                                }
                            ) {
                                Text("Live timings", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                            }
                        }

                        // Horizontal multi-modal vehicle/train comparison cards (trailing peek)
                        LazyRow(
                            contentPadding = PaddingValues(start = WaylineDimens.ScreenGutter, end = 36.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(activeRoadRoute.transportOptions, key = { it.mode }) { option ->
                                TransportOptionCard(
                                    option = option,
                                    selected = activeRoadRoute.transportMode == option.mode,
                                    onClick = { onSelectTransportMode(option.mode) }
                                )
                            }
                        }

                        // Visual Route Timeline Card (Transit-style vertical rail + road legs + Show on Map)
                        Surface(
                            color = colors.sheetSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = WaylineDimens.ScreenGutter)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = transportModeIcon(activeRoadRoute.transportMode),
                                            contentDescription = null,
                                            tint = colors.actionBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${activeRoadRoute.durationLabel} · ${GeoMath.formatDistance(activeRoadRoute.distanceKm)}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colors.mainText
                                        )
                                    }
                                    Text(
                                        text = activeRoadRoute.estimatedCost,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.liveStatus
                                    )
                                }

                                if (activeRoadRoute.departureAdvice.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(colors.softFill)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            imageVector = WaylineIcons.Clock,
                                            contentDescription = null,
                                            tint = colors.secondaryText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = activeRoadRoute.departureAdvice,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.mainText
                                        )
                                    }
                                }

                                // Step-by-step vertical timeline
                                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                    activeRoadRoute.steps.forEachIndexed { idx, step ->
                                        val isLast = idx == activeRoadRoute.steps.lastIndex
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.width(16.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 4.dp)
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isLast) colors.liveStatus else colors.actionBlue
                                                        )
                                                )
                                                if (!isLast) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(2.dp)
                                                            .height(34.dp)
                                                            .background(colors.divider)
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(bottom = if (isLast) 0.dp else 10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = step.instruction,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.mainText,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = step.durationLabel,
                                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                        color = colors.secondaryText
                                                    )
                                                }
                                                if (step.detail.isNotBlank()) {
                                                    Text(
                                                        text = step.detail,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.secondaryText
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                UberMorphButton(
                                    text = "Show route on map",
                                    onClick = { onShowRouteOnMap(activeRoadRoute) },
                                    testTag = "trip_show_route_on_map_button",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // SECTION 3: Live Trip Stopwatch & Accelerometer ETA HUD Card
            item(key = "trip_stopwatch") {
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 16.dp)
                        .animateContentSize()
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (stopwatch.running) "Live tracker · Running" else "Live trip stopwatch",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (stopwatch.running) colors.liveStatus else colors.secondaryText
                                )
                                Text(
                                    text = stopwatch.targetLabel.ifBlank { "Pick a destination above or long-press map" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (stopwatch.targetLat != null && stopwatch.targetLng != null) {
                                TextButton(
                                    onClick = { onOpenTripTargetOnMap(stopwatch.targetLat, stopwatch.targetLng) },
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text("Map", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                                }
                            }
                        }

                        // Rule 6 (Odometer Effect): Tabular rolling stopwatch readout
                        OdometerText(
                            text = GeoMath.formatStopwatch(stopwatch.elapsedMs),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 38.sp,
                                lineHeight = 44.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.mainText,
                            modifier = Modifier.testTag("stopwatch_elapsed_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TripMetricColumn(
                                label = "Remaining",
                                value = GeoMath.formatDistance(stopwatch.distanceKm),
                                valueColor = colors.mainText,
                                modifier = Modifier.weight(1f)
                            )
                            TripMetricColumn(
                                label = "Live ETA",
                                value = GeoMath.formatEtaMinutes(stopwatch.estimatedMinutesRemaining),
                                valueColor = colors.actionBlue,
                                modifier = Modifier.weight(1f)
                            )
                            TripMetricColumn(
                                label = "Peak",
                                value = "${String.format(Locale.US, "%.1f", stopwatch.peakSpeedKmh)} km/h",
                                valueColor = colors.mainText,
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

                        // Rule 16 (Progressive Disclosure): collapsible raw sensor telemetry
                        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRawTelemetry = !showRawTelemetry }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Motion & GPS sensors",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", telemetry.fusedSpeedKmh)} km/h · ±${telemetry.accuracyMeters.toInt()} m",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.mainText
                                )
                                Icon(
                                    imageVector = WaylineIcons.ChevronDown,
                                    contentDescription = "Toggle sensor details",
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showRawTelemetry || aiAccuracyState is AiTaskState.Success || aiAccuracyState is AiTaskState.Error) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TripCompactTelemetryLine(
                                    label = "Accelerometer",
                                    value = "${String.format(Locale.US, "%.2f", telemetry.accelLinearMs2)} m/s² · ${String.format(Locale.US, "%.2f", telemetry.accelGForce)} G"
                                )
                                TripCompactTelemetryLine(
                                    label = "GPS speed / precision",
                                    value = "${String.format(Locale.US, "%.1f", telemetry.gpsSpeedKmh)} km/h · ±${telemetry.accuracyMeters.toInt()} m"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "AI GPS drift filter",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondaryText
                                    )
                                    Surface(
                                        color = colors.softFill,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .clickable(enabled = aiAccuracyState !is AiTaskState.Loading) {
                                                onRunAiPrecisionBoost()
                                            }
                                            .testTag("ai_precision_boost_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                                    style = MaterialTheme.typography.labelSmall,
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
                                            text = "Calibrated (${res.motionState} · ${res.confidencePercent}%): ${res.insightSummary}",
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

            // SECTION 4: Clean Progressive-Disclosure Trip Plan Stops & Saved Stays
            item(key = "trip_checklist_section") {
                val expandedStops = checklist.isNotEmpty() || showStopsComposer
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.5.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter)
                        .animateContentSize()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showStopsComposer = !showStopsComposer },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved stops & stays",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText
                                )
                                if (!expandedStops) {
                                    Text(
                                        text = "Tap to add stops, or save stays from Co-pilot",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondaryText
                                    )
                                }
                            }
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
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.softFill)
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (newStopText.isEmpty()) {
                                        Text(
                                            text = "Add a stop, hotel or reminder…",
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

            // SECTION 5: Trip History
            item(key = "trip_history_header") {
                Text(
                    text = "History",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(
                        start = WaylineDimens.ScreenGutter,
                        end = WaylineDimens.ScreenGutter,
                        top = 22.dp,
                        bottom = 8.dp
                    )
                )
            }

            if (tripHistory.isEmpty()) {
                item(key = "trip_history_empty") {
                    Text(
                        text = "Completed stopwatch runs appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 4.dp)
                    )
                }
            } else {
                items(tripHistory, key = { it.id }) { entry ->
                    Column(
                        modifier = Modifier
                            .animateItem()
                            .background(colors.sheetSurface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable(enabled = entry.targetLat != null && entry.targetLng != null) {
                                    if (entry.targetLat != null && entry.targetLng != null) {
                                        onOpenTripTargetOnMap(entry.targetLat, entry.targetLng)
                                    }
                                }
                                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = entry.destinationLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${GeoMath.formatStopwatch(entry.elapsedMs)} · Peak ${String.format(Locale.US, "%.1f", entry.peakSpeedKmh)} km/h",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.secondaryText
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = GeoMath.formatDistance(entry.distanceKm),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.secondaryText
                            )
                        }
                        HorizontalDivider(
                            thickness = WaylineDimens.DividerThickness,
                            color = colors.divider,
                            modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickDestinationChip(
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.softFill,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.mainText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.secondaryText
            )
        }
    }
}

@Composable
private fun TransportOptionCard(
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
            .width(142.dp)
            .clickable(onClick = onClick)
            .testTag("transport_mode_${option.mode.lowercase(Locale.US)}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = transportModeIcon(option.mode),
                    contentDescription = option.mode,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                if (option.recommended) {
                    Text(
                        text = "Best",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color(0xFF79D8A4) else colors.liveStatus
                    )
                }
            }
            Text(
                text = option.durationLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = contentColor,
                maxLines = 1
            )
            Text(
                text = "${option.mode} · ${option.costEstimate}",
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = option.timingHint,
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TripMetricColumn(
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
private fun TripCompactTelemetryLine(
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

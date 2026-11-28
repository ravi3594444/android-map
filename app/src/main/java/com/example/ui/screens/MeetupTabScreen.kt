package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiTaskState
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.TripPlan
import com.example.data.model.TripStatus
import com.example.data.model.UiState
import com.example.data.service.GeoMath
import com.example.ui.components.MeetupResultSkeleton
import com.example.ui.components.OdometerText
import com.example.ui.components.QuickMapErrorCard
import com.example.ui.components.UberMorphButton
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme

/**
 * Meetup screen:
 * - Top bar (min 56dp, 20dp gutters): "Meetup" (32sp) on left, "Live circle" action on right.
 * - Rule 11 (Shape Morphing): "Find shortest meetup" morphs smoothly into a circular spinner.
 * - Rule 8 & 18 (Skeleton + Stepped Progress): Shows exact result skeleton + progress bar while computing.
 * - Rule 12 (Illusion of Completeness): Quick-add cities LazyRow peeks trailing items past the viewport edge.
 * - Rule 6 & 15 (Odometer + AnimateItem): Distances roll smoothly; saved history rows animate cleanly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetupTabScreen(
    origins: List<MeetupOriginPoint>,
    meetupState: AiTaskState<MeetupCalculationResult>,
    meetupProgress: Pair<Float, String>? = null,
    tripsState: UiState<List<TripPlan>>,
    onAddOrigin: (MeetupOriginPoint) -> Unit,
    onRemoveOrigin: (String) -> Unit,
    onUseLiveFriends: () -> Unit,
    onComputeMeetup: () -> Unit,
    onSaveTrip: (String) -> Unit,
    onShareToCircle: () -> Unit,
    onOpenOnMap: (Double, Double) -> Unit,
    onCompleteTrip: (String) -> Unit,
    onDeleteTrip: (String) -> Unit,
    onRetryTrips: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    val trips = (tripsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.sheetSurface)
            .statusBarsPadding()
    ) {
        // Top Bar (min 56dp, 20dp side gutters)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = WaylineDimens.TopBarMinHeight)
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.nav_meetup),
                style = MaterialTheme.typography.displaySmall,
                color = colors.mainText
            )
            TextButton(
                onClick = onUseLiveFriends,
                modifier = Modifier
                    .defaultMinSize(minWidth = WaylineDimens.TouchTarget, minHeight = WaylineDimens.TouchTarget)
                    .testTag("use_live_friends_meetup_button")
            ) {
                Text(
                    text = "Live circle",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.actionBlue
                )
            }
        }
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // SECTION 1: Lead with Next Meetup Result OR Shimmer Skeleton + Stepped Progress
            when (meetupState) {
                is AiTaskState.Loading -> {
                    item(key = "meetup_loading_skeleton") {
                        val (progress, statusText) = meetupProgress ?: (0.28f to "Calculating shortest hub…")
                        MeetupResultSkeleton(
                            progress = progress,
                            statusLabel = statusText
                        )
                        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                    }
                }

                is AiTaskState.Success -> {
                    val calc = meetupState.data
                    item(key = "meetup_result") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Next meetup",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.liveStatus
                                    )
                                    Text(
                                        text = calc.placeName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = colors.mainText
                                    )
                                }
                                OdometerText(
                                    text = "Avg ${GeoMath.formatDistance(calc.avgDistanceKm)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            Text(
                                text = calc.rationale,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondaryText
                            )

                            // Per-origin routes as flat rows with fine dividers
                            Column(modifier = Modifier.fillMaxWidth()) {
                                calc.perOriginRoutes.forEachIndexed { idx, route ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            thickness = WaylineDimens.DividerThickness,
                                            color = colors.divider
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = route.originLabel,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.mainText
                                            )
                                            Text(
                                                text = "${route.recommendedMode} · ${route.estTravelTime}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.secondaryText
                                            )
                                        }
                                        OdometerText(
                                            text = GeoMath.formatDistance(route.distanceKm),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.secondaryText
                                        )
                                    }
                                }
                            }

                            if (calc.suggestedVenues.isNotEmpty()) {
                                Text(
                                    text = calc.suggestedVenues.joinToString(" · "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UberMorphButton(
                                    text = "Save",
                                    onClick = { onSaveTrip(calc.placeName) },
                                    testTag = "save_meetup_trip_button",
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onShareToCircle,
                                    modifier = Modifier
                                        .heightIn(min = WaylineDimens.TouchTarget)
                                        .testTag("share_meetup_to_squad_button")
                                ) {
                                    Text("Share", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                                }
                                TextButton(
                                    onClick = { onOpenOnMap(calc.latitude, calc.longitude) },
                                    modifier = Modifier.heightIn(min = WaylineDimens.TouchTarget)
                                ) {
                                    Text("Map", style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                                }
                            }
                        }
                        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                    }
                }

                is AiTaskState.Error -> {
                    item(key = "meetup_error") {
                        QuickMapErrorCard(
                            title = "Couldn't compute meetup spot",
                            rawErrorMessage = meetupState.message,
                            onRetry = onComputeMeetup,
                            testTag = "meetup_error_card",
                            modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp)
                        )
                    }
                }

                else -> Unit
            }

            // SECTION 2: Starting Points Builder (Multi-city shortest hub)
            item(key = "meetup_builder") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .padding(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Starting points",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.mainText,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    ) {
                        origins.forEach { origin ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.softFill)
                                    .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = origin.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mainText
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable { onRemoveOrigin(origin.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = WaylineIcons.Close,
                                        contentDescription = "Remove ${origin.label}",
                                        tint = colors.secondaryText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Rule 12 (Illusion of Completeness): Edge-to-edge LazyRow with trailing peek padding
                    val remainingPresets = GeoMath.PresetIndiaCities.filter { preset ->
                        origins.none { it.id == preset.id }
                    }
                    if (remainingPresets.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(start = WaylineDimens.ScreenGutter, end = 44.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(remainingPresets, key = { it.id }) { city ->
                                Row(
                                    modifier = Modifier
                                        .animateItem()
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.softFill.copy(alpha = 0.7f))
                                        .clickable { onAddOrigin(city) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = WaylineIcons.Plus,
                                        contentDescription = null,
                                        tint = colors.actionBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = city.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.actionBlue
                                    )
                                }
                            }
                        }
                    }

                    // Rule 11 (Shape Morphing): morphs smoothly from full-width Ink button into circle spinner
                    UberMorphButton(
                        text = stringResource(R.string.find_shortest_meetup),
                        onClick = onComputeMeetup,
                        enabled = origins.size >= 2,
                        loading = meetupState is AiTaskState.Loading,
                        testTag = "compute_shortest_meetup_button",
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )
                }
            }

            // SECTION 3: History (24dp group separation, flat rows + fine dividers)
            item(key = "history_header") {
                Spacer(modifier = Modifier.height(WaylineDimens.SectionGap - 16.dp))
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                Text(
                    text = "History",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(
                        start = WaylineDimens.ScreenGutter,
                        end = WaylineDimens.ScreenGutter,
                        top = 18.dp,
                        bottom = 8.dp
                    )
                )
            }

            if (tripsState is UiState.Error) {
                item(key = "trips_history_error") {
                    QuickMapErrorCard(
                        title = "Couldn't load saved meetups",
                        rawErrorMessage = tripsState.message,
                        onRetry = onRetryTrips,
                        testTag = "trips_error_card",
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp)
                    )
                }
            } else if (trips.isEmpty()) {
                item(key = "history_empty") {
                    Text(
                        text = "Saved meetups appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp)
                    )
                }
            } else {
                items(trips, key = { it.id }) { trip ->
                    val isCompleted = trip.resolvedStatus() == TripStatus.COMPLETED
                    Column(modifier = Modifier.animateItem()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable { onOpenOnMap(trip.meetupLat, trip.meetupLng) }
                                .padding(start = WaylineDimens.ScreenGutter, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = trip.meetupPlaceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.mainText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = trip.originSummaries.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isCompleted) colors.liveStatus else colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            OdometerText(
                                text = GeoMath.formatDistance(trip.avgDistanceKm),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )

                            if (!isCompleted) {
                                IconButton(
                                    onClick = { onCompleteTrip(trip.id) },
                                    modifier = Modifier.size(WaylineDimens.TouchTarget)
                                ) {
                                    Icon(
                                        imageVector = WaylineIcons.Check,
                                        contentDescription = "Mark completed",
                                        tint = colors.liveStatus,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onDeleteTrip(trip.id) },
                                modifier = Modifier.size(WaylineDimens.TouchTarget)
                            ) {
                                Icon(
                                    imageVector = WaylineIcons.Trash,
                                    contentDescription = "Delete meetup",
                                    tint = colors.secondaryText,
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
                }
            }
        }
    }
}

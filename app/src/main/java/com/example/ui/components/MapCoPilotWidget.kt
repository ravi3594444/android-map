package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CoPilotMapPin
import com.example.data.model.RoadRouteOverlay
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme

/**
 * Floating AI Co-pilot Map Widget sitting directly on the Circle map:
 * - Collapsed pill: clean frosted "Ask Co-pilot on map…" trigger
 * - Inline quick-ask mode: type or tap quick discovery chips right over the live map
 * - Active pins strip: Airbnb/Google Maps-style swipeable cards for hotels, rooms, or spots
 *   that the Co-pilot just plotted onto the map, with 1-tap camera focus & save.
 */
@Composable
fun MapCoPilotWidget(
    coPilotPins: List<CoPilotMapPin>,
    activeRoute: RoadRouteOverlay?,
    isLoading: Boolean,
    progressStatus: Pair<Float, String>?,
    onAskMapQuery: (String) -> Unit,
    onOpenFullCoPilot: () -> Unit,
    onFocusPin: (CoPilotMapPin) -> Unit,
    onSavePinToTrip: (CoPilotMapPin) -> Unit,
    onClearMapPins: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    var expandedAsk by remember { mutableStateOf(false) }
    var queryText by remember { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "copilot_widget_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    val quickMapQueries = remember {
        listOf(
            "Hotels nearby" to "Find great hotels and rooms near my current location and show them on the map",
            "Train to airport" to "Show the fastest train and cab route to the nearest airport on the map",
            "Weekend getaway" to "Suggest a nearby weekend spot with good hotels and show it on the map"
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WaylineDimens.ScreenGutter)
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Active Co-pilot Map Pins Carousel (when Co-pilot plotted stays/places on map)
        AnimatedVisibility(visible = coPilotPins.isNotEmpty() && !expandedAsk) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = colors.sheetSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.6.dp, colors.hairlineBorder),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Sparkles,
                                contentDescription = null,
                                tint = colors.actionBlue,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Co-pilot pinned ${coPilotPins.size} ${if (coPilotPins.size == 1) "place" else "places"} on map",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mainText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Chat",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.actionBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenFullCoPilot)
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearMapPins),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = WaylineIcons.Close,
                                    contentDescription = "Clear Co-pilot pins",
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 20.dp)
                ) {
                    items(coPilotPins, key = { it.id }) { pin ->
                        Surface(
                            color = colors.sheetSurface,
                            shape = RoundedCornerShape(13.dp),
                            border = BorderStroke(0.6.dp, colors.hairlineBorder),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .width(214.dp)
                                .clickable { onFocusPin(pin) }
                                .testTag("map_copilot_pin_card_${pin.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pin.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.mainText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (pin.badge.isNotBlank()) {
                                        Surface(
                                            color = colors.softFill,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = pin.badge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = colors.actionBlue,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = pin.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = colors.primaryButtonBg,
                                        shape = RoundedCornerShape(7.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp)
                                            .clickable { onFocusPin(pin) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Zoom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.primaryButtonText
                                            )
                                        }
                                    }
                                    Surface(
                                        color = colors.softFill,
                                        shape = RoundedCornerShape(7.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp)
                                            .clickable { onSavePinToTrip(pin) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Save",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.mainText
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

        // Main Floating AI Co-pilot Map Widget Bar
        Surface(
            color = colors.sheetSurface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.65.dp, colors.hairlineBorder),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("map_copilot_widget")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedAsk = !expandedAsk },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.primaryButtonBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                color = colors.primaryButtonText,
                                strokeWidth = 1.8.dp
                            )
                        } else {
                            Icon(
                                imageVector = WaylineIcons.Sparkles,
                                contentDescription = "AI Co-pilot",
                                tint = colors.primaryButtonText.copy(alpha = dotAlpha),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isLoading && progressStatus != null -> progressStatus.second
                                activeRoute != null -> "Co-pilot · ${activeRoute.destinationLabel} (${activeRoute.durationLabel})"
                                else -> "Ask Co-pilot to show stays or routes"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.mainText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        color = colors.softFill,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clickable(onClick = onOpenFullCoPilot)
                            .testTag("map_copilot_open_chat_button")
                    ) {
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.actionBlue,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                // Inline live progress bar when Co-pilot is fetching web/map results
                if (isLoading && progressStatus != null) {
                    SteppedProgressBanner(
                        progress = progressStatus.first,
                        statusLabel = progressStatus.second
                    )
                }

                // Expandable inline Map Quick-Ask Composer + Discovery Chips
                AnimatedVisibility(visible = expandedAsk) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.softFill)
                                    .padding(horizontal = 11.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (queryText.isEmpty()) {
                                    Text(
                                        text = "Hotels, trains, cafes, road route…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = queryText,
                                    onValueChange = { queryText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.mainText),
                                    cursorBrush = SolidColor(colors.actionBlue),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (queryText.isNotBlank() && !isLoading) {
                                                onAskMapQuery(queryText)
                                                queryText = ""
                                                expandedAsk = false
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("map_copilot_inline_input")
                                )
                            }

                            val canSend = queryText.isNotBlank() && !isLoading
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (canSend) colors.primaryButtonBg else colors.softFill)
                                    .clickable(enabled = canSend) {
                                        onAskMapQuery(queryText)
                                        queryText = ""
                                        expandedAsk = false
                                    }
                                    .testTag("map_copilot_inline_send"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = WaylineIcons.Send,
                                    contentDescription = "Ask Co-pilot on map",
                                    tint = if (canSend) colors.primaryButtonText else colors.secondaryText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickMapQueries, key = { it.first }) { (label, prompt) ->
                                Surface(
                                    color = colors.softFill,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable(enabled = !isLoading) {
                                        onAskMapQuery(prompt)
                                        expandedAsk = false
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.mainText,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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

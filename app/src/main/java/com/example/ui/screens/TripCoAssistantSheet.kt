package com.example.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.agent.AgentLongTermMemory
import com.example.data.agent.AgentRunTrace
import com.example.data.agent.AgentShortTermMemory
import com.example.data.agent.AgentSpanType
import com.example.data.model.CoAssistantMessage
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.StayOption
import com.example.data.service.GeoMath
import com.example.ui.components.SteppedProgressBanner
import com.example.ui.components.UberMorphButton
import com.example.ui.components.UberSecondaryButton
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripCoAssistantSheet(
    messages: List<CoAssistantMessage>,
    isLoading: Boolean,
    progressStatus: Pair<Float, String>?,
    longTermMemory: AgentLongTermMemory,
    shortTermMemory: AgentShortTermMemory,
    onSendPrompt: (String) -> Unit,
    onShowRouteOnMap: (RoadRouteOverlay) -> Unit,
    onApplyRouteToTrip: (RoadRouteOverlay, List<String>) -> Unit,
    onPinStayOnMap: (StayOption) -> Unit,
    onShowAllStaysOnMap: (List<StayOption>) -> Unit = {},
    onAddStayToStops: (StayOption) -> Unit,
    onRemoveLongTermFact: (String) -> Unit,
    onNewSession: () -> Unit,
    onClearLongTermMemory: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var showMemoryPanel by remember { mutableStateOf(false) }

    val memoryCount = remember(longTermMemory, shortTermMemory) {
        var count = longTermMemory.companionFacts.size + longTermMemory.pastTrips.size
        if (longTermMemory.travelerName.isNotBlank()) count++
        if (longTermMemory.homeBase.isNotBlank()) count++
        if (longTermMemory.stayPreferences.isNotBlank()) count++
        if (longTermMemory.budgetStyle.isNotBlank()) count++
        if (shortTermMemory.activeDestination.isNotBlank()) count++
        if (shortTermMemory.tripMood.isNotBlank()) count++
        count
    }

    LaunchedEffect(messages.size, isLoading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val starterPrompts = remember {
        listOf(
            "Hey! Thinking about a getaway soon",
            "Find cozy hotels & rooms near the center",
            "Compare train, cab & transit timings to the airport",
            "Help me plan a relaxed 2-day weekend trip"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheetSurface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Grabber
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.divider)
                )
            }

            // Header: Trip Companion + Memory Pill + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Trip Co-pilot",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.mainText
                        )
                        Surface(
                            color = colors.softFill,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(colors.liveStatus)
                                )
                                Text(
                                    text = "Web + Map",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText
                                )
                            }
                        }
                    }
                    Text(
                        text = if (longTermMemory.travelerName.isNotBlank()) {
                            "Planning with ${longTermMemory.travelerName} · Stays, routes & live search"
                        } else {
                            "Stays, trains, road routes, live search & memory"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Progressive Disclosure Memory Pill (Long-Term + Short-Term)
                    Surface(
                        color = if (showMemoryPanel) colors.primaryButtonBg else colors.softFill,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clickable { showMemoryPanel = !showMemoryPanel }
                            .testTag("copilot_memory_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = if (memoryCount > 0) "Memory ($memoryCount)" else "Memory",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (showMemoryPanel) colors.primaryButtonText else colors.mainText
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .testTag("close_copilot_button")
                    ) {
                        Icon(
                            imageVector = WaylineIcons.Close,
                            contentDescription = "Close Co-pilot",
                            tint = colors.mainText,
                            modifier = Modifier.size(WaylineDimens.IconSize)
                        )
                    }
                }
            }

            // Collapsible Long-Term & Short-Term Memory Drawer
            AnimatedVisibility(visible = showMemoryPanel) {
                CompanionMemoryPanel(
                    longTerm = longTermMemory,
                    shortTerm = shortTermMemory,
                    onRemoveFact = onRemoveLongTermFact,
                    onNewSession = {
                        onNewSession()
                        showMemoryPanel = false
                    },
                    onClearLongTerm = {
                        onClearLongTermMemory()
                    }
                )
            }

            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            // Live agent tool-call status progress (Rule 18: real step progress)
            if (isLoading && progressStatus != null) {
                SteppedProgressBanner(
                    progress = progressStatus.first,
                    statusLabel = progressStatus.second,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp)
                )
            }

            // Messages or flexible companion starter suggestions
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "copilot_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (longTermMemory.travelerName.isNotBlank()) {
                                    "Hey ${longTermMemory.travelerName} — any trip or stay in mind?"
                                } else {
                                    "Say hey, plan a trip, or ask for hotels & routes"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                            starterPrompts.forEach { suggestion ->
                                Surface(
                                    color = colors.softFill,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isLoading) { onSendPrompt(suggestion) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.mainText,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = WaylineIcons.ArrowUpRight,
                                            contentDescription = null,
                                            tint = colors.secondaryText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        CoAssistantBubble(
                            message = msg,
                            onShowRouteOnMap = onShowRouteOnMap,
                            onApplyRouteToTrip = { route ->
                                onApplyRouteToTrip(route, msg.itineraryStops)
                            },
                            onPinStayOnMap = onPinStayOnMap,
                            onShowAllStaysOnMap = onShowAllStaysOnMap,
                            onAddStayToStops = onAddStayToStops,
                            onOpenWebSource = { url ->
                                try {
                                    val parsed = url.trim().toUri()
                                    val scheme = parsed.scheme?.lowercase(Locale.US)
                                    val host = parsed.host
                                    if ((scheme == "https" || scheme == "http") && !host.isNullOrBlank()) {
                                        val browserIntent = Intent(Intent.ACTION_VIEW, parsed).apply {
                                            addCategory(Intent.CATEGORY_BROWSABLE)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(browserIntent)
                                    }
                                } catch (_: Exception) {
                                }
                            }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            // Composer bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp, max = 104.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.softFill)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "Chat about vacations, hotels, trains or routes…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                        cursorBrush = SolidColor(colors.actionBlue),
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() && !isLoading) {
                                    onSendPrompt(inputText)
                                    inputText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copilot_prompt_input")
                    )
                }

                val canSend = inputText.isNotBlank() && !isLoading
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (canSend) colors.primaryButtonBg else colors.softFill)
                        .clickable(enabled = canSend) {
                            onSendPrompt(inputText)
                            inputText = ""
                        }
                        .testTag("copilot_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = WaylineIcons.Send,
                        contentDescription = "Send to Co-pilot",
                        tint = if (canSend) colors.primaryButtonText else colors.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompanionMemoryPanel(
    longTerm: AgentLongTermMemory,
    shortTerm: AgentShortTermMemory,
    onRemoveFact: (String) -> Unit,
    onNewSession: () -> Unit,
    onClearLongTerm: () -> Unit
) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.canvasBg,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.6.dp, colors.hairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Long-Term Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Long-term memory (saved)",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mainText
                )
                if (!longTerm.isEmpty()) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClearLongTerm)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("clear_long_term_memory_button")
                    )
                }
            }

            if (longTerm.isEmpty()) {
                Text(
                    text = "As we chat, I'll remember your name, stay style, budget & favorite modes across sessions.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (longTerm.travelerName.isNotBlank()) {
                        MemoryTagChip(label = "Name: ${longTerm.travelerName}")
                    }
                    if (longTerm.homeBase.isNotBlank()) {
                        MemoryTagChip(label = "Home: ${longTerm.homeBase}")
                    }
                    if (longTerm.budgetStyle.isNotBlank()) {
                        MemoryTagChip(label = "Budget: ${longTerm.budgetStyle}")
                    }
                    if (longTerm.stayPreferences.isNotBlank()) {
                        MemoryTagChip(label = "Stays: ${longTerm.stayPreferences}")
                    }
                    longTerm.preferredModes.forEach { mode ->
                        MemoryTagChip(label = mode)
                    }
                    longTerm.companionFacts.forEach { fact ->
                        MemoryTagChip(
                            label = fact,
                            onRemove = { onRemoveFact(fact) }
                        )
                    }
                }
                if (longTerm.pastTrips.isNotEmpty()) {
                    Text(
                        text = "Past trips: ${longTerm.pastTrips.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            // Short-Term Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Short-term (this session)",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mainText
                )
                Text(
                    text = "New session",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.actionBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onNewSession)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("new_copilot_session_button")
                )
            }

            if (shortTerm.isEmpty()) {
                Text(
                    text = "Fresh session — working trip vibe, dates & destination appear here as we plan.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (shortTerm.activeDestination.isNotBlank()) {
                        MemoryTagChip(label = "Place: ${shortTerm.activeDestination}", accent = true)
                    }
                    if (shortTerm.tripMood.isNotBlank()) {
                        MemoryTagChip(label = "Vibe: ${shortTerm.tripMood}", accent = true)
                    }
                    if (shortTerm.travelDatesHint.isNotBlank()) {
                        MemoryTagChip(label = shortTerm.travelDatesHint, accent = true)
                    }
                    if (shortTerm.travelersHint.isNotBlank()) {
                        MemoryTagChip(label = shortTerm.travelersHint, accent = true)
                    }
                    if (shortTerm.budgetHint.isNotBlank()) {
                        MemoryTagChip(label = shortTerm.budgetHint, accent = true)
                    }
                    shortTerm.workingNotes.forEach { note ->
                        MemoryTagChip(label = note)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTagChip(
    label: String,
    accent: Boolean = false,
    onRemove: (() -> Unit)? = null
) {
    val colors = WaylineTheme.colors
    Surface(
        color = if (accent) colors.actionBlue.copy(alpha = 0.10f) else colors.sheetSurface,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(0.5.dp, if (accent) colors.actionBlue.copy(alpha = 0.25f) else colors.hairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (accent) colors.actionBlue else colors.mainText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (onRemove != null) {
                Icon(
                    imageVector = WaylineIcons.Close,
                    contentDescription = "Remove memory item",
                    tint = colors.secondaryText,
                    modifier = Modifier
                        .size(11.dp)
                        .clickable(onClick = onRemove)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoAssistantBubble(
    message: CoAssistantMessage,
    onShowRouteOnMap: (RoadRouteOverlay) -> Unit,
    onApplyRouteToTrip: (RoadRouteOverlay) -> Unit,
    onPinStayOnMap: (StayOption) -> Unit,
    onShowAllStaysOnMap: (List<StayOption>) -> Unit,
    onAddStayToStops: (StayOption) -> Unit,
    onOpenWebSource: (String) -> Unit
) {
    val colors = WaylineTheme.colors
    var showTrace by remember(message.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = if (message.isUser) colors.primaryButtonBg else colors.softFill,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            modifier = Modifier.fillMaxWidth(if (message.isUser) 0.82f else 1f)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isUser) colors.primaryButtonText else colors.mainText,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
            )
        }

        // Subtle memory update confirmation chip when companion learned something new
        if (message.memoryUpdatedNotes.isNotEmpty()) {
            Surface(
                color = colors.canvasBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.5.dp, colors.hairlineBorder)
            ) {
                Text(
                    text = "Remembered · ${message.memoryUpdatedNotes.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        // Hotels, Rooms & Stays Carousel emitted by `find_hotels_and_stays` (Rule 12: trailing peek)
        if (message.stayOptions.isNotEmpty()) {
            val mappableCount = message.stayOptions.count { it.latitude != null && it.longitude != null }
            if (mappableCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Stays & rooms (${message.stayOptions.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText
                    )
                    Text(
                        text = "Show all on map",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.actionBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onShowAllStaysOnMap(message.stayOptions) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("copilot_show_all_stays_map_button")
                    )
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(message.stayOptions, key = { "${it.name}_${it.area}" }) { stay ->
                    StayOptionCard(
                        stay = stay,
                        onPinOnMap = { onPinStayOnMap(stay) },
                        onSaveStop = { onAddStayToStops(stay) }
                    )
                }
            }
        }

        // Structured Map & Route Action Card emitted by `plot_road_route_on_map` + `compare_transport_modes`
        message.routeOverlay?.let { route ->
            Surface(
                color = colors.sheetSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.75.dp, colors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = route.destinationLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.mainText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${route.transportMode} · ${route.durationLabel} · ${GeoMath.formatDistance(route.distanceKm)} · ${route.estimatedCost}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.actionBlue
                            )
                        }
                    }

                    if (route.departureAdvice.isNotBlank()) {
                        Text(
                            text = route.departureAdvice,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                    }

                    // Compact multi-modal timing chips
                    if (route.transportOptions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(route.transportOptions, key = { it.mode }) { opt ->
                                Surface(
                                    color = if (opt.recommended) colors.primaryButtonBg else colors.softFill,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = transportModeIcon(opt.mode),
                                            contentDescription = null,
                                            tint = if (opt.recommended) colors.primaryButtonText else colors.mainText,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "${opt.mode} ${opt.durationLabel}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = if (opt.recommended) colors.primaryButtonText else colors.mainText
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Map + Apply Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UberMorphButton(
                            text = "Show on map",
                            onClick = { onShowRouteOnMap(route) },
                            testTag = "copilot_show_route_map_button",
                            modifier = Modifier.weight(1f)
                        )
                        UberSecondaryButton(
                            text = "Apply plan",
                            onClick = { onApplyRouteToTrip(route) },
                            testTag = "copilot_apply_trip_button",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Live Web Search Citations (from Google Search Grounding)
        if (message.webSources.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                message.webSources.forEach { source ->
                    Surface(
                        color = colors.softFill,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onOpenWebSource(source.url) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Globe,
                                contentDescription = null,
                                tint = colors.actionBlue,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = source.title.take(26),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.actionBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Progressive Disclosure Agent Execution Trace Inspector (every span, memory, tool call, latency & tokens)
        message.trace?.let { trace ->
            val secLabel = String.format(Locale.US, "%.1fs", trace.totalLatencyMs / 1000.0)
            val totalTok = trace.totalPromptTokens + trace.totalOutputTokens
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showTrace = !showTrace }
                    .padding(vertical = 2.dp)
                    .testTag("copilot_trace_toggle_${message.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Trace · ${trace.spans.size} spans · $secLabel${if (totalTok > 0) " · ${totalTok}t" else ""}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.secondaryText
                )
                Icon(
                    imageVector = WaylineIcons.ChevronDown,
                    contentDescription = "Inspect agent trace",
                    tint = colors.secondaryText,
                    modifier = Modifier.size(12.dp)
                )
            }

            AnimatedVisibility(visible = showTrace) {
                AgentTraceInspectorCard(trace = trace)
            }
        }
    }
}

@Composable
private fun StayOptionCard(
    stay: StayOption,
    onPinOnMap: () -> Unit,
    onSaveStop: () -> Unit
) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.sheetSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.75.dp, colors.hairlineBorder),
        modifier = Modifier.width(248.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stay.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.mainText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stay.area,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = colors.softFill,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stay.pricePerNight,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.mainText,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            if (stay.ratingOrVibe.isNotBlank()) {
                Text(
                    text = stay.ratingOrVibe,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.actionBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (stay.highlight.isNotBlank()) {
                Text(
                    text = stay.highlight,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (stay.latitude != null && stay.longitude != null) {
                    Surface(
                        color = colors.primaryButtonBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clickable(onClick = onPinOnMap)
                            .testTag("stay_pin_map_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Pin on map",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryButtonText
                            )
                        }
                    }
                }
                Surface(
                    color = colors.softFill,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clickable(onClick = onSaveStop)
                        .testTag("stay_save_stop_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Save stay",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mainText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentTraceInspectorCard(trace: AgentRunTrace) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.canvasBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.6.dp, colors.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${trace.agentName} · #${trace.runId}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.mainText
                )
                Text(
                    text = "${trace.modelName} · ${trace.status}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.liveStatus
                )
            }
            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
            trace.spans.forEach { span ->
                val badgeColor = when (span.type) {
                    AgentSpanType.MEMORY -> Color(0xFF6B46C1)
                    AgentSpanType.WEB_SEARCH -> colors.actionBlue
                    AgentSpanType.TOOL_CALL -> colors.liveStatus
                    AgentSpanType.ERROR -> MaterialTheme.colorScheme.error
                    AgentSpanType.LLM_TURN -> colors.secondaryText
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${span.type.label} · ${span.name}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = badgeColor
                        )
                        val tokSuffix = if (span.promptTokens + span.outputTokens > 0) {
                            " · ${span.promptTokens + span.outputTokens}t"
                        } else ""
                        Text(
                            text = "${span.latencyMs}ms$tokSuffix",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.secondaryText
                        )
                    }
                    Text(
                        text = span.outputSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

fun transportModeIcon(mode: String) = when (mode) {
    "Train" -> WaylineIcons.Train
    "Transit" -> WaylineIcons.Bus
    "Bike" -> WaylineIcons.Bike
    "Walk" -> WaylineIcons.Walk
    else -> WaylineIcons.Car
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectedFriend
import com.example.data.model.GroupMessage
import com.example.data.model.GroupMessageType
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.SquadGroup
import com.example.data.model.TripPlan
import com.example.data.model.UiState
import com.example.data.service.GeoMath
import com.example.ui.CustomDestinationPin
import com.example.ui.WaylineOverlay
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.QuickMapErrorCard
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import kotlinx.coroutines.launch

/**
 * Full-screen Discord-style Circle Channel & Direct Message Chat overlay:
 * - Top bar: Back arrow, Avatar + Name (tap for circle code/details), Map icon right.
 * - Horizontal Channel & DM Switcher bar: `# CircleName` squad channels + `@ FriendName` cloud DMs + `+ Circle`.
 * - Speaker-grouped messages with real profile avatars, read receipts, and clickable Trip Plan / Route / Place cards.
 * - Fixed bottom composer with `+` share sheet for Current Location, Active Route, Saved Trip Plans, and Pinned Place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chat: WaylineOverlay.Chat,
    currentUserId: String,
    activeGroup: SquadGroup?,
    groups: List<SquadGroup>,
    friends: List<ConnectedFriend>,
    trips: List<TripPlan>,
    activeRoadRoute: RoadRouteOverlay?,
    messagesState: UiState<List<GroupMessage>>,
    draftText: String,
    customDestination: CustomDestinationPin?,
    onDraftChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSelectCircle: (String) -> Unit,
    onSelectDirectFriend: (ConnectedFriend) -> Unit,
    onOpenCircleSwitcher: () -> Unit,
    onShareLiveLocation: () -> Unit,
    onShareTripPlan: (TripPlan) -> Unit,
    onShareActiveRoute: () -> Unit,
    onShareCustomDestination: (String, Double, Double, String) -> Unit,
    onOpenPlaceOnMap: (String, Double, Double) -> Unit,
    onOpenMap: () -> Unit,
    onBack: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onRetryLoad: () -> Unit = {}
) {
    val colors = WaylineTheme.colors
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var showAttachSheet by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var hasUnreadBelow by remember { mutableStateOf(false) }
    var previousMessageCount by remember(chat.threadId) { mutableIntStateOf(messages.size) }

    val isNearBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount == 0 || lastVisible >= (layout.totalItemsCount - 2)
        }
    }

    LaunchedEffect(chat.threadId) {
        hasUnreadBelow = false
        if (messages.isNotEmpty()) {
            listState.scrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.size > previousMessageCount) {
            val latest = messages.lastOrNull()
            if (isNearBottom || latest?.senderId == currentUserId) {
                listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
                hasUnreadBelow = false
            } else {
                hasUnreadBelow = true
            }
        }
        previousMessageCount = messages.size
    }

    LaunchedEffect(isNearBottom) {
        if (isNearBottom) hasUnreadBelow = false
    }

    val friendOnlineMap = remember(friends) {
        friends.associate { it.link.friendUid to it.isLiveGreen }
    }
    val friendPhotoMap = remember(friends) {
        friends.associate { it.link.friendUid to it.beacon?.photoUrl }
    }
    val directFriend = remember(chat.friendUid, friends) {
        friends.firstOrNull { it.link.friendUid == chat.friendUid }
    }
    val latestOutgoingId = remember(messages, currentUserId) {
        messages.lastOrNull { it.senderId == currentUserId }?.id
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.sheetSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Bar: Back arrow | Avatar + Name (tap for details) | Map icon at far right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = WaylineDimens.TopBarMinHeight)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(WaylineDimens.TouchTarget)
                    .testTag("chat_back_button")
            ) {
                Icon(
                    imageVector = WaylineIcons.ArrowLeft,
                    contentDescription = "Back",
                    tint = colors.mainText,
                    modifier = Modifier.size(WaylineDimens.IconSize)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showDetailsSheet = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("chat_header_details_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(36.dp)) {
                    ProfileAvatar(
                        name = chat.title,
                        photoUrl = if (chat.isDirect) directFriend?.beacon?.photoUrl else "avatar:azure",
                        size = 34.dp
                    )
                    if (directFriend?.isLiveGreen == true) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(colors.sheetSurface)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(colors.liveStatus)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(WaylineDimens.AvatarTextGap))

                Column {
                    Text(
                        text = if (chat.isDirect) chat.title else "# ${chat.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.mainText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = chat.subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (directFriend?.isLiveGreen == true) colors.liveStatus else colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onOpenMap,
                modifier = Modifier
                    .size(WaylineDimens.TouchTarget)
                    .testTag("chat_open_map_button")
            ) {
                Icon(
                    imageVector = WaylineIcons.Map,
                    contentDescription = "Open map",
                    tint = colors.mainText,
                    modifier = Modifier.size(WaylineDimens.IconSize)
                )
            }
        }

        // Discord-style Channel & Direct Message Switcher Strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.sheetSurface)
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Squad Channels (# Circle)
            items(groups, key = { "chan_${it.id}" }) { group ->
                val selected = !chat.isDirect && chat.threadId == group.id
                Surface(
                    color = if (selected) colors.actionBlue else colors.softFill,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clickable { onSelectCircle(group.id) }
                        .testTag("chat_channel_chip_${group.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "# ${group.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) colors.onActionBlue else colors.mainText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 1-on-1 Direct Message Friends (@ Friend)
            items(friends, key = { "dm_${it.link.friendUid}" }) { friend ->
                val selected = chat.isDirect && chat.friendUid == friend.link.friendUid
                Surface(
                    color = if (selected) colors.actionBlue else colors.softFill,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clickable { onSelectDirectFriend(friend) }
                        .testTag("chat_dm_chip_${friend.link.friendUid}")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(22.dp)) {
                            ProfileAvatar(
                                name = friend.displayName,
                                photoUrl = friend.beacon?.photoUrl,
                                size = 22.dp
                            )
                            if (friend.isLiveGreen) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.actionBlue else colors.softFill)
                                        .padding(1.dp)
                                        .clip(CircleShape)
                                        .background(colors.liveStatus)
                                )
                            }
                        }
                        Text(
                            text = "@${friend.displayName.substringBefore(" ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) colors.onActionBlue else colors.mainText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // + Circle chip
            item(key = "add_circle_chip") {
                Surface(
                    color = colors.sheetSurface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.divider),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clickable(onClick = onOpenCircleSwitcher)
                        .testTag("chat_new_circle_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = WaylineIcons.Plus,
                            contentDescription = "New or join circle",
                            tint = colors.actionBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Circle",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.actionBlue
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

        // Conversation Stream
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val bubbleMaxWidth = maxWidth * 0.78f

            if (messagesState is UiState.Error && messages.isEmpty()) {
                QuickMapErrorCard(
                    title = "Couldn't load messages",
                    rawErrorMessage = messagesState.message,
                    onRetry = onRetryLoad,
                    testTag = "chat_messages_error_card",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = WaylineDimens.ScreenGutter)
                )
            } else if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (chat.isDirect) "Message ${chat.title}" else "Welcome to #${chat.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.mainText
                    )
                    Text(
                        text = "Chat live, or tap + below to drop a saved trip plan, route, or live location pin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = WaylineDimens.ScreenGutter,
                        end = WaylineDimens.ScreenGutter,
                        top = 16.dp,
                        bottom = 16.dp
                    )
                ) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                        val prevMsg = messages.getOrNull(index - 1)
                        val nextMsg = messages.getOrNull(index + 1)
                        val isMine = msg.senderId == currentUserId
                        val isFirstInRun = prevMsg == null || prevMsg.senderId != msg.senderId
                        val isLastInRun = nextMsg == null || nextMsg.senderId != msg.senderId
                        val topSpacing = when {
                            index == 0 -> 0.dp
                            isFirstInRun -> WaylineDimens.SpeakerChangeGap
                            else -> WaylineDimens.SameSpeakerGap
                        }
                        val senderLive = if (isMine) true else (friendOnlineMap[msg.senderId] == true)
                        val senderPhotoUrl = friendPhotoMap[msg.senderId]

                        Column(modifier = Modifier.animateItem()) {
                            Spacer(modifier = Modifier.height(topSpacing))

                            GroupedChatMessageRow(
                                message = msg,
                                isMine = isMine,
                                isFirstInRun = isFirstInRun,
                                isLastInRun = isLastInRun,
                                showReadReceipt = isMine && msg.id == latestOutgoingId,
                                senderLiveGreen = senderLive,
                                senderPhotoUrl = senderPhotoUrl,
                                maxBubbleWidth = bubbleMaxWidth,
                                onTapPlace = { label, lat, lng -> onOpenPlaceOnMap(label, lat, lng) }
                            )
                        }
                    }
                }
            }

            // Floating "New messages" pill when user is reading older messages
            androidx.compose.animation.AnimatedVisibility(
                visible = hasUnreadBelow,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                Surface(
                    color = colors.actionBlue,
                    shape = RoundedCornerShape(50),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .clickable {
                            coroutineScope.launch {
                                listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
                                hasUnreadBelow = false
                            }
                        }
                        .testTag("chat_new_messages_pill")
                ) {
                    Text(
                        text = stringResource(R.string.new_messages_pill),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onActionBlue,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Fixed Bottom Composer
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.sheetSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { showAttachSheet = true },
                modifier = Modifier
                    .size(WaylineDimens.TouchTarget)
                    .testTag("chat_plus_button")
            ) {
                Icon(
                    imageVector = WaylineIcons.Plus,
                    contentDescription = "Share trip plan or place",
                    tint = colors.mainText,
                    modifier = Modifier.size(WaylineDimens.IconSize)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = WaylineDimens.TouchTarget)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.softFill)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draftText.isEmpty()) {
                    Text(
                        text = if (chat.isDirect) "Message ${chat.title}" else "Message #${chat.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = draftText,
                    onValueChange = { onDraftChange(it.take(1000)) },
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                    cursorBrush = SolidColor(colors.actionBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("squad_message_input")
                )
            }

            val canSend = draftText.isNotBlank()
            Box(
                modifier = Modifier
                    .size(WaylineDimens.TouchTarget)
                    .clickable(enabled = canSend) {
                        if (canSend) onSendMessage(draftText)
                    }
                    .testTag("send_squad_message_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (canSend) colors.actionBlue else colors.softFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = WaylineIcons.Send,
                        contentDescription = "Send",
                        tint = if (canSend) colors.onActionBlue else colors.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    // Compact Action Sheet for "+" sharing: Location, Active Route, Saved Trip Plans, Pinned Place
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.sheetSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = "Share in chat",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp)
                )
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                ActionSheetRow(
                    icon = WaylineIcons.Crosshair,
                    title = "Current location",
                    subtitle = "Drop your live GPS spot",
                    testTag = "chat_share_current_location_row",
                    onClick = {
                        showAttachSheet = false
                        onShareLiveLocation()
                    }
                )

                if (activeRoadRoute != null) {
                    HorizontalDivider(
                        thickness = WaylineDimens.DividerThickness,
                        color = colors.divider,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )
                    ActionSheetRow(
                        icon = WaylineIcons.Route,
                        title = "Active route · ${activeRoadRoute.destinationLabel}",
                        subtitle = "${activeRoadRoute.durationLabel} · ${GeoMath.formatDistance(activeRoadRoute.distanceKm)} (${activeRoadRoute.transportMode})",
                        testTag = "chat_share_active_route_row",
                        onClick = {
                            showAttachSheet = false
                            onShareActiveRoute()
                        }
                    )
                }

                if (trips.isNotEmpty()) {
                    HorizontalDivider(
                        thickness = WaylineDimens.DividerThickness,
                        color = colors.divider,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )
                    Text(
                        text = "Saved trip plans",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(
                            start = WaylineDimens.ScreenGutter,
                            end = WaylineDimens.ScreenGutter,
                            top = 12.dp,
                            bottom = 4.dp
                        )
                    )
                    trips.take(4).forEach { trip ->
                        val tripSub = if (trip.originSummaries.isNotEmpty()) {
                            "${trip.meetupPlaceName} · ${trip.originSummaries.size} origins"
                        } else {
                            trip.meetupPlaceName.ifBlank { "Tap to share trip plan" }
                        }
                        ActionSheetRow(
                            icon = WaylineIcons.Compass,
                            title = trip.title,
                            subtitle = tripSub,
                            testTag = "chat_share_trip_${trip.id}",
                            onClick = {
                                showAttachSheet = false
                                onShareTripPlan(trip)
                            }
                        )
                    }
                }

                if (customDestination != null) {
                    HorizontalDivider(
                        thickness = WaylineDimens.DividerThickness,
                        color = colors.divider,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )
                    ActionSheetRow(
                        icon = WaylineIcons.MapPin,
                        title = customDestination.label,
                        subtitle = "Share active pinned place",
                        testTag = "chat_share_custom_pin_row",
                        onClick = {
                            showAttachSheet = false
                            onShareCustomDestination(
                                customDestination.label,
                                customDestination.latitude,
                                customDestination.longitude,
                                "Tap to open on map"
                            )
                        }
                    )
                }
            }
        }
    }

    // Draggable Group / Member details sheet when tapping the chat title
    if (showDetailsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDetailsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.sheetSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileAvatar(
                        name = chat.title,
                        photoUrl = if (chat.isDirect) directFriend?.beacon?.photoUrl else "avatar:azure",
                        size = 44.dp
                    )
                    Column {
                        Text(
                            text = if (chat.isDirect) chat.title else "# ${chat.title}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.mainText
                        )
                        Text(
                            text = chat.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText
                        )
                    }
                }
                if (!chat.isDirect && activeGroup != null) {
                    HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable {
                                clipboard.setText(AnnotatedString(activeGroup.joinCode))
                                onCopiedNotice("Copied ${activeGroup.joinCode}")
                                showDetailsSheet = false
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Circle code", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                        Text(activeGroup.joinCode, style = MaterialTheme.typography.labelLarge, color = colors.actionBlue)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String = "",
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.actionBlue,
            modifier = Modifier.size(WaylineDimens.IconSize)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.mainText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GroupedChatMessageRow(
    message: GroupMessage,
    isMine: Boolean,
    isFirstInRun: Boolean,
    isLastInRun: Boolean,
    showReadReceipt: Boolean,
    senderLiveGreen: Boolean,
    senderPhotoUrl: String?,
    maxBubbleWidth: androidx.compose.ui.unit.Dp,
    onTapPlace: (String, Double, Double) -> Unit
) {
    val colors = WaylineTheme.colors
    val hasPlace = message.pinLat != null && message.pinLng != null
    val isTripCard = message.resolvedType() == GroupMessageType.MEETUP_CARD

    val bubbleShape = when {
        isMine && isFirstInRun && isLastInRun -> RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
        isMine && isFirstInRun -> RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
        isMine && isLastInRun -> RoundedCornerShape(18.dp, 6.dp, 18.dp, 18.dp)
        isMine -> RoundedCornerShape(18.dp, 6.dp, 6.dp, 18.dp)
        isFirstInRun && isLastInRun -> RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
        isFirstInRun -> RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
        isLastInRun -> RoundedCornerShape(6.dp, 18.dp, 18.dp, 18.dp)
        else -> RoundedCornerShape(6.dp, 18.dp, 18.dp, 6.dp)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isMine) {
                Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.BottomStart) {
                    if (isLastInRun) {
                        Box(modifier = Modifier.size(32.dp)) {
                            ProfileAvatar(
                                name = message.senderName,
                                photoUrl = senderPhotoUrl,
                                size = 30.dp
                            )
                            if (senderLiveGreen) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(colors.sheetSurface)
                                        .padding(1.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.liveStatus)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
            ) {
                if (!isMine && isFirstInRun) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                    )
                }

                if (hasPlace) {
                    val lat = message.pinLat!!
                    val lng = message.pinLng!!
                    val placeTitle = message.pinLabel ?: "Shared place"
                    SharedPlaceChatCard(
                        placeName = placeTitle,
                        subtitle = message.text,
                        isTripCard = isTripCard,
                        isMine = isMine,
                        maxWidth = maxBubbleWidth,
                        onClick = { onTapPlace(placeTitle, lat, lng) }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .widthIn(max = maxBubbleWidth)
                            .clip(bubbleShape)
                            .background(if (isMine) colors.actionBlue else colors.softFill)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isMine) colors.onActionBlue else colors.mainText
                        )
                    }
                }
            }
        }

        if (showReadReceipt) {
            Text(
                text = "Read · ${GeoMath.formatRelativeTime(message.createdAt?.toDate()?.time)}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryText,
                modifier = Modifier.padding(top = 4.dp, end = 4.dp)
            )
        }
    }
}

/**
 * Compact map preview card embedded directly in the chat stream for shared trip plans, routes, and places.
 * One tap opens that exact spot on the Circle map.
 */
@Composable
private fun SharedPlaceChatCard(
    placeName: String,
    subtitle: String,
    isTripCard: Boolean,
    isMine: Boolean,
    maxWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    val pinAccent = if (isTripCard) colors.liveStatus else colors.actionBlue
    Column(
        modifier = Modifier
            .widthIn(min = 216.dp, max = maxWidth)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.sheetSurface)
            .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("shared_place_chat_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(if (isTripCard) Color(0xFFF0FDF4) else Color(0xFFF6F7F9))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val road = Color(0xFFE3E7EE)
                drawLine(road, Offset(0f, h * 0.35f), Offset(w, h * 0.25f), strokeWidth = 5f)
                drawLine(road, Offset(0f, h * 0.72f), Offset(w, h * 0.62f), strokeWidth = 4f)
                drawLine(road, Offset(w * 0.28f, 0f), Offset(w * 0.36f, h), strokeWidth = 5f)
                drawLine(road, Offset(w * 0.7f, 0f), Offset(w * 0.64f, h), strokeWidth = 4f)
                if (isTripCard) {
                    drawLine(
                        color = pinAccent.copy(alpha = 0.55f),
                        start = Offset(w * 0.18f, h * 0.7f),
                        end = Offset(w * 0.5f, h * 0.48f),
                        strokeWidth = 6f
                    )
                    drawLine(
                        color = pinAccent.copy(alpha = 0.55f),
                        start = Offset(w * 0.5f, h * 0.48f),
                        end = Offset(w * 0.82f, h * 0.32f),
                        strokeWidth = 6f
                    )
                }
                val center = Offset(w * 0.5f, h * 0.48f)
                drawCircle(pinAccent.copy(alpha = 0.18f), radius = 26f, center = center)
                drawCircle(Color.White, radius = 11f, center = center)
                drawCircle(pinAccent, radius = 7f, center = center)
            }
            if (isTripCard) {
                Surface(
                    color = colors.liveStatus,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "TRIP PLAN",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = placeName,
                style = MaterialTheme.typography.titleMedium,
                color = colors.mainText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = when {
                    isTripCard -> "Trip plan · Tap to open on map"
                    isMine -> "Shared place · Open on map"
                    else -> "Open on map"
                },
                style = MaterialTheme.typography.labelMedium,
                color = pinAccent,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

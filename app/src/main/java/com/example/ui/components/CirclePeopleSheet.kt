package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectedFriend
import com.example.data.model.MotionTelemetry
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WebSocketStatus
import com.example.data.service.GeoMath
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Draggable People sheet sitting directly above the Circle · Meetup · Trip tab bar.
 * - Rule 2 (Shared Element Transition): Tapping a person row smoothly morphs their avatar & name
 *   directly into the Member Detail header inside SharedTransitionLayout.
 * - Rule 8 (Skeleton Screens): Renders shimmering PersonRowSkeleton rows while loading.
 * - Rule 3 & 13 (Chunking + Inline Validation): Referral codes auto-chunk and validate live as typed.
 * - Rule 6 (Odometer Effect): Live distances & speeds roll smoothly with tabular figures.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CirclePeopleSheet(
    circleName: String,
    profileState: UiState<UserProfile?>,
    friendsState: UiState<List<ConnectedFriend>>,
    selectedMember: ConnectedFriend?,
    telemetry: MotionTelemetry,
    wsStatus: WebSocketStatus,
    onConnectCode: (String) -> Unit,
    onSelectFriend: (ConnectedFriend) -> Unit,
    onClearSelectedMember: () -> Unit,
    onMessageFriend: (ConnectedFriend) -> Unit,
    onStartEtaToFriend: (ConnectedFriend) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestExpandSheet: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onRetryLoad: () -> Unit = {}
) {
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = selectedMember,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(160))
            },
            label = "people_sheet_shared_transition"
        ) { member ->
            if (member != null) {
                MemberDetailSheetBody(
                    friend = member,
                    telemetry = telemetry,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@AnimatedContent,
                    onClose = onClearSelectedMember,
                    onMessage = { onMessageFriend(member) },
                    onStartEta = { onStartEtaToFriend(member) },
                    onRemove = { onRemoveFriend(member.link.friendUid) }
                )
            } else {
                PeopleListSheetBody(
                    circleName = circleName,
                    profileState = profileState,
                    friendsState = friendsState,
                    telemetry = telemetry,
                    wsStatus = wsStatus,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@AnimatedContent,
                    onConnectCode = onConnectCode,
                    onSelectFriend = onSelectFriend,
                    onRequestLocationPermission = onRequestLocationPermission,
                    onRequestExpandSheet = onRequestExpandSheet,
                    onCopiedNotice = onCopiedNotice,
                    onRetryLoad = onRetryLoad
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PeopleListSheetBody(
    circleName: String,
    profileState: UiState<UserProfile?>,
    friendsState: UiState<List<ConnectedFriend>>,
    telemetry: MotionTelemetry,
    wsStatus: WebSocketStatus,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onConnectCode: (String) -> Unit,
    onSelectFriend: (ConnectedFriend) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestExpandSheet: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onRetryLoad: () -> Unit = {}
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showAddRow by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }

    val profile = (profileState as? UiState.Success)?.data
    val myCode = formatChunkedCode(profile?.inviteCode ?: "WL-84K9MX", prefix = "WL")
    val friends = (friendsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.sheetSurface),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Sheet Header: "People" on left + "Add" on right
        item(key = "people_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onRequestExpandSheet() }
                ) {
                    Text(
                        text = stringResource(R.string.people_heading),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.mainText
                    )
                    val liveCount = friends.count { it.isLiveGreen }
                    Text(
                        text = if (friends.isEmpty()) {
                            "$circleName · ${wsStatus.label}"
                        } else {
                            "$liveCount of ${friends.size} live · $circleName"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (liveCount > 0) colors.liveStatus else colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = {
                        showAddRow = !showAddRow
                        if (showAddRow) onRequestExpandSheet()
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = WaylineDimens.TouchTarget, minHeight = WaylineDimens.TouchTarget)
                        .testTag("toggle_add_person_button")
                ) {
                    Text(
                        text = if (showAddRow) "Done" else "Add",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.actionBlue
                    )
                }
            }
        }

        // Optional GPS permission row
        if (!telemetry.hasLocationPermission) {
            item(key = "gps_permission_row") {
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Location off",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.mainText
                        )
                        Text(
                            text = "Turn on GPS to share live distance",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { openAppSettings(context) },
                            modifier = Modifier
                                .heightIn(min = WaylineDimens.TouchTarget)
                                .testTag("open_location_settings_button")
                        ) {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.actionBlue
                            )
                        }
                        UberMorphButton(
                            text = "Enable",
                            onClick = onRequestLocationPermission,
                            testTag = "enable_gps_button",
                            modifier = Modifier.width(96.dp)
                        )
                    }
                }
            }
        }

        // Expandable Add-by-Code & Share-Code inline section (Rule 3 Chunking + Rule 13 Inline Validation)
        if (showAddRow || (friendsState is UiState.Success && friends.isEmpty())) {
            item(key = "add_friend_section") {
                val cleanedCount = codeInput.filter { it.isLetterOrDigit() }.length
                val isCodeValid = cleanedCount >= 6
                val codeFeedback = when {
                    codeInput.isEmpty() -> "Codes auto-group as you type (e.g. WL-7K9P-2M)"
                    !isCodeValid -> "${6 - cleanedCount} more characters needed"
                    else -> "Valid code · Ready to connect"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = WaylineDimens.ButtonHeight)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (codeInput.isEmpty()) {
                                Text(
                                    text = "Friend code (WL-7K9P-2M)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.secondaryText
                                )
                            }
                            BasicTextField(
                                value = codeInput,
                                onValueChange = { raw ->
                                    codeInput = formatChunkedCode(raw, prefix = "WL")
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = colors.mainText,
                                    fontFeatureSettings = "tnum"
                                ),
                                cursorBrush = SolidColor(colors.actionBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("friend_code_input")
                            )
                        }

                        UberMorphButton(
                            text = "Add",
                            onClick = {
                                if (isCodeValid) {
                                    onConnectCode(codeInput)
                                    codeInput = ""
                                }
                            },
                            enabled = isCodeValid,
                            testTag = "connect_friend_button",
                            modifier = Modifier.width(88.dp)
                        )
                    }

                    InlineValidationText(
                        message = codeFeedback,
                        isValid = isCodeValid,
                        isError = codeInput.isNotEmpty() && !isCodeValid
                    )

                    // Flat inline referral code share bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your code · $myCode",
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.mainText
                            )
                            Text(
                                text = "Share to connect on live map",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(myCode))
                                    onCopiedNotice("Copied $myCode")
                                },
                                modifier = Modifier
                                    .size(WaylineDimens.TouchTarget)
                                    .testTag("copy_invite_code_button")
                            ) {
                                Icon(
                                    imageVector = WaylineIcons.Copy,
                                    contentDescription = "Copy invite code",
                                    tint = colors.mainText,
                                    modifier = Modifier.size(WaylineDimens.IconSize)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my $circleName circle on Quick Map! Code: $myCode"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share code"))
                                },
                                modifier = Modifier
                                    .size(WaylineDimens.TouchTarget)
                                    .testTag("share_invite_code_button")
                            ) {
                                Icon(
                                    imageVector = WaylineIcons.Share,
                                    contentDescription = "Share invite code",
                                    tint = colors.actionBlue,
                                    modifier = Modifier.size(WaylineDimens.IconSize)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Rule 8 (Skeleton Screens) when friends are loading
        if (friendsState is UiState.Loading) {
            items(3, key = { "skeleton_person_$it" }) {
                PersonRowSkeleton()
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(start = WaylineDimens.ScreenGutter + 52.dp, end = WaylineDimens.ScreenGutter)
                )
            }
        } else if (friendsState is UiState.Error) {
            item(key = "friends_error") {
                QuickMapErrorCard(
                    title = "Couldn't load your circle",
                    rawErrorMessage = friendsState.message,
                    onRetry = onRetryLoad,
                    testTag = "friends_error_card",
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp)
                )
            }
        } else if (friends.isNotEmpty()) {
            item(key = "friends_top_divider") {
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
            }
            items(friends, key = { it.link.friendUid }) { friend ->
                val distKm = GeoMath.distanceKm(
                    telemetry.latitude,
                    telemetry.longitude,
                    friend.latitude,
                    friend.longitude
                )
                Column(modifier = Modifier.animateItem()) {
                    PersonFlatRow(
                        friend = friend,
                        distanceKm = distKm,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = { onSelectFriend(friend) }
                    )
                    HorizontalDivider(
                        thickness = WaylineDimens.DividerThickness,
                        color = colors.divider,
                        modifier = Modifier.padding(start = WaylineDimens.ScreenGutter + 52.dp, end = WaylineDimens.ScreenGutter)
                    )
                }
            }
        }
    }
}

/**
 * First-glance flat row: Avatar + 12dp gap + Name (17sp semibold) & Place/Status on one left edge,
 * and rolling Odometer Distance (13sp medium) aligned cleanly to one right edge.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PersonFlatRow(
    friend: ConnectedFriend,
    distanceKm: Double,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit
) {
    val colors = WaylineTheme.colors
    val initials = friend.displayName
        .split(" ")
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .take(2)
        .joinToString("")
        .ifBlank { "P" }

    val placeOrStatus = when {
        friend.isLiveGreen && !friend.beacon?.cityLabel.isNullOrBlank() -> friend.beacon?.cityLabel.orEmpty()
        friend.isLiveGreen && friend.speedKmh >= 2.0 -> "Moving · ${friend.speedKmh.roundToInt()} km/h"
        friend.isLiveGreen -> "Live · GPS on"
        !friend.beacon?.cityLabel.isNullOrBlank() -> "${friend.beacon?.cityLabel} · ${GeoMath.formatRelativeTime(friend.lastUpdatedMs)}"
        else -> "Last seen ${GeoMath.formatRelativeTime(friend.lastUpdatedMs)}"
    }

    with(sharedTransitionScope) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp)
                .testTag("friend_card_${friend.link.friendUid}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar with sharedElement key so tapping morphs it straight into Member Detail
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .sharedElement(
                        state = rememberSharedContentState(key = "avatar_${friend.link.friendUid}"),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
            ) {
                ProfileAvatar(
                    name = friend.displayName,
                    photoUrl = friend.beacon?.photoUrl,
                    size = 40.dp
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(colors.sheetSurface)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (friend.isLiveGreen) colors.liveStatus else colors.secondaryText.copy(alpha = 0.5f))
                )
            }

            Spacer(modifier = Modifier.width(WaylineDimens.AvatarTextGap))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = friend.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.mainText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "name_${friend.link.friendUid}"),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                )
                Text(
                    text = placeOrStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (friend.isLiveGreen) colors.liveStatus else colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Rule 6 (Odometer Effect) + right-aligned distance
            OdometerText(
                text = GeoMath.formatDistance(distanceKm),
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryText
            )
        }
    }
}

/**
 * Member profile detail revealed inside the draggable sheet via shared element transition.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MemberDetailSheetBody(
    friend: ConnectedFriend,
    telemetry: MotionTelemetry,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClose: () -> Unit,
    onMessage: () -> Unit,
    onStartEta: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = WaylineTheme.colors
    val distKm = GeoMath.distanceKm(telemetry.latitude, telemetry.longitude, friend.latitude, friend.longitude)
    val initials = friend.displayName
        .split(" ")
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .take(2)
        .joinToString("")
        .ifBlank { "P" }

    with(sharedTransitionScope) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.sheetSurface),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "member_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = WaylineDimens.ScreenGutter, end = 8.dp, top = 4.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .sharedElement(
                                state = rememberSharedContentState(key = "avatar_${friend.link.friendUid}"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                    ) {
                        ProfileAvatar(
                            name = friend.displayName,
                            photoUrl = friend.beacon?.photoUrl,
                            size = 46.dp
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(colors.sheetSurface)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(if (friend.isLiveGreen) colors.liveStatus else colors.secondaryText.copy(alpha = 0.5f))
                        )
                    }

                    Spacer(modifier = Modifier.width(WaylineDimens.AvatarTextGap))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.mainText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(key = "name_${friend.link.friendUid}"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                        )
                        OdometerText(
                            text = if (friend.isLiveGreen) {
                                "Live · ${GeoMath.formatDistance(distKm)} away"
                            } else {
                                "Last known · ${GeoMath.formatDistance(distKm)} away"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (friend.isLiveGreen) colors.liveStatus else colors.secondaryText
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(WaylineDimens.TouchTarget)
                            .testTag("close_member_sheet_button")
                    ) {
                        Icon(
                            imageVector = WaylineIcons.Close,
                            contentDescription = "Close",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(WaylineDimens.IconSize)
                        )
                    }
                }
            }

            // Uber Base Primary + Secondary Actions: Message + Trip ETA
            item(key = "member_actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UberMorphButton(
                        text = stringResource(R.string.action_message),
                        onClick = onMessage,
                        testTag = "member_message_button",
                        modifier = Modifier.weight(1f)
                    )
                    UberSecondaryButton(
                        text = "Trip ETA",
                        onClick = onStartEta,
                        testTag = "member_eta_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Flat metadata rows with thin dividers & Odometer speed
            item(key = "member_stats") {
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
                MemberDetailStatRow(
                    label = "Signal",
                    value = if (friend.isLiveGreen) "GPS + Internet on" else "Offline · last pin",
                    animateDigits = false
                )
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
                MemberDetailStatRow(
                    label = "Speed",
                    value = "${String.format(Locale.US, "%.1f", friend.speedKmh)} km/h",
                    animateDigits = true
                )
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
                MemberDetailStatRow(
                    label = "Updated",
                    value = GeoMath.formatRelativeTime(friend.lastUpdatedMs),
                    animateDigits = false
                )
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
                MemberDetailStatRow(
                    label = "Coordinates",
                    value = String.format(Locale.US, "%.4f, %.4f", friend.latitude, friend.longitude),
                    animateDigits = false
                )
                HorizontalDivider(
                    thickness = WaylineDimens.DividerThickness,
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                )
            }

            // Remove action (with Undo toast support in ViewModel)
            item(key = "member_remove") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier.heightIn(min = WaylineDimens.TouchTarget)
                    ) {
                        Text(
                            text = "Remove from circle",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberDetailStatRow(
    label: String,
    value: String,
    animateDigits: Boolean
) {
    val colors = WaylineTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondaryText
        )
        if (animateDigits) {
            OdometerText(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mainText
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.mainText
            )
        }
    }
}

package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.WebSocketStatus
import com.example.data.service.LiveLocationWebSocketClient
import com.example.ui.components.InlineValidationText
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.QuickMapAvatarPresets
import com.example.ui.components.UberMorphButton
import com.example.ui.components.copyPickedPhotoToInternalAvatar
import com.example.ui.components.formatChunkedCode
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import kotlinx.coroutines.launch

/**
 * Full-screen Edit profile flow:
 * - Zero-permission Android Photo Picker (`PickVisualMedia`) + 6 cloud-synced Quick Map avatar presets.
 * - Editable Username synced to Firestore users, live beacons, and invite codes.
 * - Dedicated Location sharing section, referral code sharing, advanced relay toggle, and account controls.
 */
@Composable
fun EditProfileScreen(
    profile: UserProfile?,
    effectivePhotoUrl: String?,
    userKey: String,
    circleName: String,
    shareWithCircle: Boolean,
    wsStatus: WebSocketStatus,
    isSignedIn: Boolean = false,
    onSave: (displayName: String, photoUrl: String?, shareWithCircle: Boolean, wsRelayUrl: String) -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onBack: () -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var nameInput by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "You") }
    var selectedPhotoUrl by remember(effectivePhotoUrl) { mutableStateOf(effectivePhotoUrl) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var sharingEnabled by remember(shareWithCircle) { mutableStateOf(shareWithCircle) }
    var wsInput by remember(profile?.wsRelayUrl) { mutableStateOf(profile?.wsRelayUrl.orEmpty()) }
    var showAdvancedRelay by remember { mutableStateOf(!profile?.wsRelayUrl.isNullOrBlank()) }
    val myCode = formatChunkedCode(profile?.inviteCode ?: "WL-84K9MX", prefix = "WL")
    val googlePhotoUrl = profile?.photoUrl?.takeIf { it.startsWith("http", ignoreCase = true) }

    // Zero-permission Android Photo Picker (decoded off Main thread on Dispatchers.IO)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            coroutineScope.launch {
                val savedPath = copyPickedPhotoToInternalAvatar(context, uri, userKey)
                isProcessingPhoto = false
                if (savedPath != null) {
                    selectedPhotoUrl = savedPath
                    onCopiedNotice("Profile photo updated — tap Save to keep")
                } else {
                    onCopiedNotice("Could not load that photo. Try another image.")
                }
            }
        }
    }

    val isNameValid = nameInput.trim().length >= 2
    val trimmedWs = wsInput.trim()
    val isWsValid = trimmedWs.isEmpty() || LiveLocationWebSocketClient.isSafeRelayUrl(trimmedWs)
    val canSave = isNameValid && isWsValid

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.sheetSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Bar: Back left + short title "Edit profile"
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
                    .testTag("edit_profile_back_button")
            ) {
                Icon(
                    imageVector = WaylineIcons.ArrowLeft,
                    contentDescription = "Back",
                    tint = colors.mainText,
                    modifier = Modifier.size(WaylineDimens.IconSize)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.edit_profile_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.mainText
            )
        }
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

        // Scrollable Content
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaylineDimens.SectionGap)
        ) {
            // STEP 1: Profile Photo & Username
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Tappable 72dp Avatar with badge that launches zero-permission Photo Picker
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("edit_profile_avatar_picker"),
                        contentAlignment = Alignment.Center
                    ) {
                        ProfileAvatar(
                            name = nameInput.ifBlank { "You" },
                            photoUrl = selectedPhotoUrl,
                            size = 72.dp,
                            darkInitialsFallback = true
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(colors.sheetSurface)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(colors.actionBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isProcessingPhoto) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    color = colors.onActionBlue,
                                    strokeWidth = 1.8.dp
                                )
                            } else {
                                Icon(
                                    imageVector = WaylineIcons.Plus,
                                    contentDescription = "Change profile photo",
                                    tint = colors.onActionBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = nameInput.ifBlank { "Your username" },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.mainText
                        )
                        Text(
                            text = "Code · $myCode",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.secondaryText
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = colors.softFill,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .heightIn(min = 34.dp)
                                    .clickable {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("choose_gallery_photo_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Choose photo",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.actionBlue
                                    )
                                }
                            }
                            if (!selectedPhotoUrl.isNullOrBlank()) {
                                Surface(
                                    color = colors.sheetSurface,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, colors.divider),
                                    modifier = Modifier
                                        .heightIn(min = 34.dp)
                                        .clickable {
                                            selectedPhotoUrl = if (selectedPhotoUrl != googlePhotoUrl && googlePhotoUrl != null) {
                                                googlePhotoUrl
                                            } else {
                                                null
                                            }
                                        }
                                        .testTag("reset_profile_photo_button")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (selectedPhotoUrl != googlePhotoUrl && googlePhotoUrl != null) "Google" else "Initials",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Cloud-synced Avatar Styles row (visible to friends on other devices)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cloud avatar styles · visible to friends",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(horizontal = WaylineDimens.ScreenGutter)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = WaylineDimens.ScreenGutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(QuickMapAvatarPresets, key = { it.id }) { preset ->
                            val isSelected = selectedPhotoUrl == preset.storageToken
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedPhotoUrl = preset.storageToken }
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                                    .testTag("avatar_preset_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) colors.actionBlue else colors.divider,
                                            shape = CircleShape
                                        )
                                        .padding(3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileAvatar(
                                        name = preset.label,
                                        photoUrl = preset.storageToken,
                                        size = 46.dp
                                    )
                                }
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.actionBlue else colors.secondaryText
                                )
                            }
                        }
                    }
                }

                // Username input
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WaylineDimens.ScreenGutter),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Username",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryText
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.softFill)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (nameInput.isEmpty()) {
                            Text(
                                text = "Enter your username",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.secondaryText
                            )
                        }
                        BasicTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(40) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                            cursorBrush = SolidColor(colors.actionBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_name_input")
                        )
                    }
                    InlineValidationText(
                        message = when {
                            nameInput.trim().isEmpty() -> "Enter a username for your circle"
                            !isNameValid -> "Username must be at least 2 characters"
                            else -> "Shown to friends on map pins, circles & chat"
                        },
                        isValid = isNameValid,
                        isError = !isNameValid
                    )
                }
            }

            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            // STEP 2: Location Sharing (explicit audience step)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WaylineDimens.ScreenGutter),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.location_sharing_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Share with $circleName",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.mainText
                        )
                        Text(
                            text = if (sharingEnabled) {
                                "People in $circleName see your live location when GPS and internet are on."
                            } else {
                                "Paused. Only your last known spot stays visible."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (sharingEnabled) colors.liveStatus else colors.secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = sharingEnabled,
                        onCheckedChange = { sharingEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.sheetSurface,
                            checkedTrackColor = colors.liveStatus,
                            uncheckedThumbColor = colors.sheetSurface,
                            uncheckedTrackColor = colors.divider
                        ),
                        modifier = Modifier.testTag("share_with_circle_switch")
                    )
                }
            }

            HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

            // Referral code + Progressive Disclosure for Advanced WebSocket Relay
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .padding(horizontal = WaylineDimens.ScreenGutter),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Referral code",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                        Text(
                            text = myCode,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.mainText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(myCode))
                                onCopiedNotice("Copied $myCode")
                            },
                            modifier = Modifier.size(WaylineDimens.TouchTarget)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Copy,
                                contentDescription = "Copy code",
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
                                        "Join $circleName on Quick Map! My code: $myCode"
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share code"))
                            },
                            modifier = Modifier.size(WaylineDimens.TouchTarget)
                        ) {
                            Icon(
                                imageVector = WaylineIcons.Share,
                                contentDescription = "Share code",
                                tint = colors.actionBlue,
                                modifier = Modifier.size(WaylineDimens.IconSize)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = WaylineDimens.TouchTarget)
                        .clickable { showAdvancedRelay = !showAdvancedRelay }
                        .testTag("toggle_advanced_relay_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advanced · Live relay",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.mainText
                        )
                        Text(
                            text = wsStatus.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                    }
                    Icon(
                        imageVector = WaylineIcons.ChevronDown,
                        contentDescription = if (showAdvancedRelay) "Hide advanced relay" else "Show advanced relay",
                        tint = colors.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = showAdvancedRelay) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Node.js WebSocket URL",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.softFill)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (wsInput.isEmpty()) {
                                Text(
                                    text = "wss://your-relay:8090 (optional)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.secondaryText
                                )
                            }
                            BasicTextField(
                                value = wsInput,
                                onValueChange = { wsInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.mainText),
                                cursorBrush = SolidColor(colors.actionBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ws_relay_url_input")
                            )
                        }
                        InlineValidationText(
                            message = when {
                                trimmedWs.isEmpty() -> "Leave blank to sync automatically without a custom relay"
                                !isWsValid -> "Use an encrypted public wss:// relay URL (private/local hosts blocked)"
                                else -> "Valid encrypted WebSocket relay endpoint"
                            },
                            isValid = trimmedWs.isNotEmpty() && isWsValid,
                            isError = !isWsValid
                        )
                    }
                }

                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = WaylineDimens.TouchTarget)
                        .clickable(onClick = onOpenPrivacyPolicy)
                        .testTag("profile_privacy_policy_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.privacy_policy_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.mainText
                        )
                        Text(
                            text = "Google Cloud sync, permissions & delete data",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                    }
                    Text(
                        text = "View",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.actionBlue
                    )
                }

                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = WaylineDimens.TouchTarget)
                        .clickable { if (isSignedIn) onSignOut() else onOpenSignIn() }
                        .testTag("profile_account_action_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Account",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.mainText
                        )
                        Text(
                            text = if (isSignedIn) "Signed in with Google · Cloud sync active" else "Preview mode · Sign in to sync circles",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText
                        )
                    }
                    Text(
                        text = if (isSignedIn) "Sign out" else "Sign in",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSignedIn) MaterialTheme.colorScheme.error else colors.actionBlue
                    )
                }
            }
        }

        // Fixed Bottom Save Bar
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.sheetSurface)
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp)
        ) {
            UberMorphButton(
                text = stringResource(R.string.action_save),
                onClick = { onSave(nameInput.trim(), selectedPhotoUrl, sharingEnabled, trimmedWs) },
                enabled = canSave,
                testTag = "edit_profile_save_button"
            )
        }
    }
}

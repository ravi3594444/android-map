package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.openAppSettings
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme

/**
 * Play-compliant Privacy Policy, Data Safety Disclosure, and Account/Data Controls screen.
 * Accessible both before signing in (from AuthScreen) and inside the app (from EditProfileScreen).
 *
 * Clearly explains:
 * - What Quick Map saves in Google Cloud (Firebase Firestore) under the user's Google account.
 * - What stays strictly on-device (gallery avatar files, offline location cache, AI companion memory).
 * - Prominent permission disclosures (Location, Bluetooth LE Offline Relay, AI Trip Co-pilot).
 * - Live controls: Pause/Resume location sharing, Clear local cache, and 2-step Delete Cloud Data & Account.
 */
@Composable
fun PrivacyPolicyScreen(
    isSignedIn: Boolean,
    showInAppControls: Boolean = true,
    shareWithCircle: Boolean = true,
    bleRelayEnabled: Boolean = false,
    isDeletingAccount: Boolean = false,
    onToggleShareWithCircle: (Boolean) -> Unit = {},
    onToggleBleRelay: (Boolean) -> Unit = {},
    onClearLocalData: () -> Unit = {},
    onConfirmDeleteCloudData: () -> Unit = {},
    onBack: () -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("privacy_policy_screen")
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.sheetSurface)
                .heightIn(min = WaylineDimens.TopBarMinHeight)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(WaylineDimens.TouchTarget)
                    .testTag("privacy_policy_back_button")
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
                text = stringResource(R.string.privacy_policy_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.mainText
            )
        }
        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Core Privacy Commitment Card
            Surface(
                color = colors.sheetSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.6.dp, colors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.actionBlue.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = WaylineIcons.ShieldAlert,
                                contentDescription = null,
                                tint = colors.actionBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Quick Map Privacy Commitment",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.mainText
                            )
                            Text(
                                text = "Zero third-party ads · Zero location data resale",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.liveStatus
                            )
                        }
                    }
                    Text(
                        text = "Your live coordinates, circle messages, and tracked devices are strictly protected by owner-only and verified-circle access rules. Quick Map never shares your location publicly or sells personal data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText
                    )
                }
            }

            // What is saved in Google Cloud (Firebase Firestore)
            PrivacySectionCard(
                title = "Saved in Your Google Cloud Account",
                subtitle = "Encrypted in transit & at rest in Firebase Firestore so your data stays synced across devices"
            ) {
                PrivacyBulletRow(
                    icon = WaylineIcons.Users,
                    heading = "Profile & Circle Connections",
                    body = "Username, chosen cloud avatar style or Google photo URL, invite code, friend links, circles, and circle chat messages."
                )
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                PrivacyBulletRow(
                    icon = WaylineIcons.MapPin,
                    heading = "Live & Last-Known Location Beacon",
                    body = "Shared only with friends you explicitly connect via invite code, and paused immediately whenever you switch off Location Sharing."
                )
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                PrivacyBulletRow(
                    icon = WaylineIcons.Smartphone,
                    heading = "My Devices, Trips & Synced Preferences",
                    body = "Your paired phones/accessories, Lost Mode notes, remote Play Sound requests, saved meetup trips, and Location Sharing / BLE Relay preferences."
                )
            }

            // What stays On-Device Only
            PrivacySectionCard(
                title = "Stored Only on This Device",
                subtitle = "Excluded from Android cloud backup & device-to-device auto-transfer"
            ) {
                PrivacyBulletRow(
                    icon = WaylineIcons.Compass,
                    heading = "Offline Location & Device Cache",
                    body = "Last-known coordinates (saved before battery shutdown), local gallery avatar copy (via Android's zero-permission Photo Picker), and Trip Co-pilot memory."
                )
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                PrivacyBulletRow(
                    icon = WaylineIcons.Bluetooth,
                    heading = "Offline BLE Crowd-Relay Disclosure",
                    body = "When enabled, Quick Map broadcasts a rotating anonymous device token over Bluetooth LE. Nearby Quick Map phones can relay an approximate encrypted sighting without seeing your name or Google account."
                )
                HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)
                PrivacyBulletRow(
                    icon = WaylineIcons.Sparkles,
                    heading = "AI Trip Co-pilot & Precision Boost",
                    body = "Only sends your prompt and approximate area to Gemini when you actively ask the Co-pilot or run AI boost. Never listens passively."
                )
            }

            // Live In-App Privacy & Data Controls
            if (showInAppControls) {
                PrivacySectionCard(
                    title = "Your Privacy Controls",
                    subtitle = "Manage sharing, system permissions, and your data anytime"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Share live location with Circle",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                            Text(
                                text = if (shareWithCircle) "Active · Synced with your Google account" else "Paused · Friends see last known spot only",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (shareWithCircle) colors.liveStatus else colors.secondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = shareWithCircle,
                            onCheckedChange = onToggleShareWithCircle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.sheetSurface,
                                checkedTrackColor = colors.liveStatus,
                                uncheckedThumbColor = colors.sheetSurface,
                                uncheckedTrackColor = colors.divider
                            ),
                            modifier = Modifier.testTag("privacy_share_location_switch")
                        )
                    }

                    HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline Bluetooth LE Relay",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                            Text(
                                text = if (bleRelayEnabled) "Enabled · Broadcasts anonymous token" else "Off · Bluetooth relay inactive",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = bleRelayEnabled,
                            onCheckedChange = onToggleBleRelay,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.sheetSurface,
                                checkedTrackColor = colors.actionBlue,
                                uncheckedThumbColor = colors.sheetSurface,
                                uncheckedTrackColor = colors.divider
                            ),
                            modifier = Modifier.testTag("privacy_ble_relay_switch")
                        )
                    }

                    HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = WaylineDimens.TouchTarget)
                            .clickable { openAppSettings(context) }
                            .padding(vertical = 4.dp)
                            .testTag("privacy_open_system_settings_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Android System Permissions",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                            Text(
                                text = "Review Location, Bluetooth & Notification access",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                        }
                        Text(
                            text = stringResource(R.string.action_open_settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.actionBlue
                        )
                    }

                    HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = WaylineDimens.TouchTarget)
                            .clickable { showClearCacheDialog = true }
                            .padding(vertical = 4.dp)
                            .testTag("privacy_clear_local_cache_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Clear On-Device Cache & AI Memory",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.mainText
                            )
                            Text(
                                text = "Wipes local cached pins, avatars & Co-pilot memory",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                        }
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.actionBlue
                        )
                    }

                    if (isSignedIn) {
                        HorizontalDivider(thickness = WaylineDimens.DividerThickness, color = colors.divider)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = WaylineDimens.TouchTarget)
                                .clickable(enabled = !isDeletingAccount) { showDeleteConfirmDialog = true }
                                .padding(vertical = 4.dp)
                                .testTag("privacy_delete_cloud_data_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Delete Cloud Data & Sign Out",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Permanently erases your profile, beacon, devices, friends & trips from Google Cloud",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryText
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isDeletingAccount) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.error,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = "Delete",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.heightIn(min = 12.dp))
        }
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            containerColor = colors.sheetSurface,
            title = {
                Text(
                    text = "Clear on-device cache?",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.mainText
                )
            },
            text = {
                Text(
                    text = "This clears cached coordinates, local avatar copies, and Trip Co-pilot memory on this phone. Your Google Cloud data stays intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCacheDialog = false
                        onClearLocalData()
                    }
                ) {
                    Text("Clear cache", color = colors.actionBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text("Cancel", color = colors.secondaryText)
                }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = colors.sheetSurface,
            title = {
                Text(
                    text = "Delete all cloud data?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Text(
                    text = "This permanently removes your Quick Map profile, live location beacon, friend links, tracked devices, and saved meetup trips from Google Cloud, clears local cache, and signs you out. This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onConfirmDeleteCloudData()
                    }
                ) {
                    Text("Delete permanently", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Keep my data", color = colors.mainText)
                }
            }
        )
    }
}

@Composable
private fun PrivacySectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val colors = WaylineTheme.colors
    Surface(
        color = colors.sheetSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.6.dp, colors.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.mainText
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryText
                )
            }
            content()
        }
    }
}

@Composable
private fun PrivacyBulletRow(
    icon: ImageVector,
    heading: String,
    body: String
) {
    val colors = WaylineTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.actionBlue,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall,
                color = colors.mainText
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryText
            )
        }
    }
}

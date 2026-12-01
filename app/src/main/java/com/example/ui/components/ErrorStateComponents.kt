package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme

/**
 * Translates raw Firebase, network, AI, or platform exception messages into calm,
 * actionable plain-English copy so users never see cryptic stack or error codes.
 */
object FriendlyErrorMapper {
    fun toFriendlyMessage(raw: String?, fallback: String = "Something went wrong. Please try again."): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return fallback
        val lower = text.lowercase()
        return when {
            "gemini_api_key" in lower || "ai endpoint not deployed" in lower || "sign in with google to use ai" in lower ->
                text
            "too many ai requests" in lower ->
                text
            "app check" in lower || "appcheck" in lower || "attestation" in lower || "recaptcha" in lower ||
                ("403" in lower && ("firebase" in lower || "gemini" in lower || "ai" in lower)) ->
                "AI request was blocked by security verification (${text.take(140)})."
            "firebasevertexai" in lower || "generativelanguage" in lower ||
                ("api" in lower && ("not enabled" in lower || "has not been used" in lower)) ->
                "Gemini API is not enabled on this project yet (${text.take(140)})."
            "permission_denied" in lower || "missing or insufficient permissions" in lower ->
                "You don't have access to this data right now. Try signing in again or refreshing."
            "unavailable" in lower || "failed to connect" in lower || "unable to resolve host" in lower ||
                "network" in lower || "offline" in lower || "unknownhost" in lower ->
                "You appear to be offline or have a weak connection. Check your internet and try again."
            "timeout" in lower || "deadline_exceeded" in lower || "timed out" in lower ->
                "That took too long to reach the server. Check your connection and try again."
            "unauthenticated" in lower || "must be signed in" in lower ->
                "Please sign in with your Google account to sync cloud data."
            "quota" in lower || "resource_exhausted" in lower || "rate limit" in lower ->
                "The service is briefly busy. Please wait a moment and try again."
            "credential" in lower || "no google account" in lower ->
                "No Google account was found on this device. Add one in Settings to sign in."
            text.length > 260 -> text.take(257) + "…"
            else -> text
        }
    }
}

/**
 * Opens Android's App Info screen so users who permanently denied Location or Bluetooth
 * permissions can re-enable them in one tap instead of hitting a dead-end button.
 */
fun openAppSettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/**
 * Cohesive Material 3 inline/empty error recovery card with clear icon, friendly copy,
 * primary Retry button, and optional secondary action (e.g., Open Settings).
 */
@Composable
fun QuickMapErrorCard(
    title: String,
    rawErrorMessage: String?,
    modifier: Modifier = Modifier,
    fallbackMessage: String = "We couldn't load this right now. Check your connection and try again.",
    retryLabel: String = stringResource(R.string.action_retry),
    onRetry: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    testTag: String = "quickmap_error_card"
) {
    val colors = WaylineTheme.colors
    val errorColor = MaterialTheme.colorScheme.error
    val friendlyMessage = FriendlyErrorMapper.toFriendlyMessage(rawErrorMessage, fallbackMessage)

    Surface(
        color = colors.sheetSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, errorColor.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(errorColor.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = WaylineIcons.ShieldAlert,
                        contentDescription = null,
                        tint = errorColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.mainText
                    )
                    Text(
                        text = friendlyMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }

            if (onRetry != null || (secondaryLabel != null && onSecondaryAction != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRetry != null) {
                        Surface(
                            color = colors.primaryButtonBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onRetry)
                                .testTag("${testTag}_retry")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = retryLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primaryButtonText
                                )
                            }
                        }
                    }
                    if (secondaryLabel != null && onSecondaryAction != null) {
                        Surface(
                            color = colors.softFill,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onSecondaryAction)
                                .testTag("${testTag}_secondary")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = secondaryLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.actionBlue
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Subtle, non-intrusive offline indicator banner shown when the device loses internet connectivity.
 * Reassures the user that offline map pins, cached devices, and BLE relay continue working.
 */
@Composable
fun OfflineStatusBanner(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = colors.mainText,
            shape = RoundedCornerShape(50),
            shadowElevation = 4.dp,
            modifier = Modifier.testTag("offline_status_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = WaylineIcons.Wifi,
                    contentDescription = "Offline mode",
                    tint = colors.primaryButtonText.copy(alpha = 0.85f),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.offline_banner_message),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryButtonText
                )
            }
        }
    }
}

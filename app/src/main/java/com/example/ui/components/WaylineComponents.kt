package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.material3.Icon
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineTheme

data class WaylineToast(
    val id: String,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

/**
 * Rule 11 (Shape Morphing) + Uber Base Primary Button:
 * Solid #151719 Ink button (52dp touch height, 4dp grid), tactile 0.97f press scale,
 * and smooth rectangle-to-circle morph into a centered spinner while loading.
 */
@Composable
fun UberMorphButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    val colors = WaylineTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !loading) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "uber_btn_scale"
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val targetWidth by animateDpAsState(
            targetValue = if (loading) WaylineDimens.ButtonHeight else maxWidth,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
            label = "morph_width"
        )
        val targetRadius by animateDpAsState(
            targetValue = if (loading) 24.dp else 10.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "morph_radius"
        )

        val bgColor = when {
            loading -> colors.primaryButtonBg
            enabled -> colors.primaryButtonBg
            else -> colors.softFill
        }
        val contentColor = if (enabled || loading) colors.primaryButtonText else colors.secondaryText

        Box(
            modifier = Modifier
                .scale(pressScale)
                .width(targetWidth)
                .height(WaylineDimens.ButtonHeight)
                .clip(RoundedCornerShape(targetRadius))
                .background(bgColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(color = colors.primaryButtonText.copy(alpha = 0.2f)),
                    enabled = enabled && !loading,
                    onClick = onClick
                )
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = loading,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "morph_content"
            ) { isLoading ->
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        color = colors.primaryButtonText,
                        strokeWidth = 2.dp
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 18.dp)
                    ) {
                        if (leadingIcon != null) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(WaylineDimens.ButtonIconSize)
                            )
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Uber Base Secondary Button: crisp #EFF0F1 fill, 48dp height, 10dp radius, optical icon margins.
 */
@Composable
fun UberSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    iconTint: Color = WaylineTheme.colors.mainText,
    testTag: String? = null
) {
    val colors = WaylineTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "uber_sec_scale"
    )

    Box(
        modifier = modifier
            .scale(pressScale)
            .height(WaylineDimens.ButtonHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.softFill)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(WaylineDimens.ButtonIconSize)
                )
            }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mainText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Rule 6 (Odometer Effect) + Rule 1 (Visual Stability via tabular figures):
 * Digits roll vertically when their value changes while keeping fixed horizontal advance.
 */
@Composable
fun OdometerText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val tabularStyle = remember(style) {
        style.copy(fontFeatureSettings = "tnum")
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { idx, ch ->
            if (ch.isDigit()) {
                key(idx) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            (slideInVertically(tween(180)) { height -> height / 2 } + fadeIn(tween(140)))
                                .togetherWith(
                                    slideOutVertically(tween(180)) { height -> -height / 2 } + fadeOut(tween(120))
                                )
                        },
                        label = "odo_$idx"
                    ) { digit ->
                        Text(
                            text = digit.toString(),
                            style = tabularStyle,
                            color = color,
                            softWrap = false
                        )
                    }
                }
            } else {
                Text(
                    text = ch.toString(),
                    style = tabularStyle,
                    color = color,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Rule 8 (Skeleton Screens) & Rule 1 (Visual Stability):
 * Subtle shimmer placeholders preserving exact row geometry while data or AI results load.
 */
@Composable
fun ShimmerSkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(Color(0xFFEFF0F1), Color(0xFFE2E5EA), Color(0xFFEFF0F1)),
        start = Offset(shift, 0f),
        end = Offset(shift + 260f, 0f)
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun PersonRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerSkeletonBox(modifier = Modifier.size(40.dp), cornerRadius = 20.dp)
        Spacer(modifier = Modifier.width(WaylineDimens.AvatarTextGap))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerSkeletonBox(modifier = Modifier.fillMaxWidth(0.48f).height(15.dp))
            ShimmerSkeletonBox(modifier = Modifier.fillMaxWidth(0.32f).height(12.dp))
        }
        ShimmerSkeletonBox(modifier = Modifier.width(48.dp).height(13.dp))
    }
}

@Composable
fun MeetupResultSkeleton(
    progress: Float,
    statusLabel: String
) {
    val colors = WaylineTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WaylineDimens.ScreenGutter, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SteppedProgressBanner(progress = progress, statusLabel = statusLabel)
        ShimmerSkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(24.dp))
        ShimmerSkeletonBox(modifier = Modifier.fillMaxWidth(0.92f).height(14.dp))
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerSkeletonBox(modifier = Modifier.width(120.dp).height(14.dp))
                    ShimmerSkeletonBox(modifier = Modifier.width(90.dp).height(11.dp))
                }
                ShimmerSkeletonBox(modifier = Modifier.width(56.dp).height(13.dp))
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Balancing distance across every city",
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryText
        )
    }
}

/**
 * Rule 18 (Visibility of System Status):
 * Determinate smooth progress bar paired with clear step label (not just an opaque spinner).
 */
@Composable
fun SteppedProgressBanner(
    progress: Float,
    statusLabel: String,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.05f, 1f),
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "stepped_progress"
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium,
                color = colors.actionBlue
            )
            Text(
                text = "${(animatedProgress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.secondaryText
            )
        }
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = colors.actionBlue,
            trackColor = colors.softFill,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(50))
        )
    }
}

/**
 * Rule 13 (Inline Validation):
 * Displays immediate live validation feedback directly below an input as the user types.
 */
@Composable
fun InlineValidationText(
    message: String?,
    isValid: Boolean,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        Text(
            text = message.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = when {
                isError -> MaterialTheme.colorScheme.error
                isValid -> colors.liveStatus
                else -> colors.secondaryText
            },
            modifier = modifier.padding(top = 4.dp, start = 2.dp)
        )
    }
}

/**
 * Rule 3 (Chunking):
 * Formats referral / circle codes cleanly into readable chunks (e.g. WL-7K9P-2M or GRP-WAY-101).
 */
fun formatChunkedCode(raw: String, prefix: String = "WL"): String {
    val cleaned = raw.uppercase().filter { it.isLetterOrDigit() || it == '-' }
    if (cleaned.contains("-")) return cleaned.take(16)
    return if (cleaned.startsWith(prefix) && cleaned.length > prefix.length) {
        val body = cleaned.removePrefix(prefix)
        val chunkedBody = body.chunked(4).joinToString("-")
        "$prefix-$chunkedBody".take(16)
    } else {
        cleaned.chunked(4).joinToString("-").take(16)
    }
}

/**
 * Rule 19 (Toast Stacking) + Rule 5 (User Control & Freedom — Undo button):
 * Renders up to 3 stacked toasts where the latest toast sits crisply on top and previous
 * active toasts tuck visibly underneath with subtle scale & offset depth.
 */
@Composable
fun StackedToastHost(
    toasts: List<WaylineToast>,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WaylineTheme.colors
    val visibleStack = toasts.takeLast(3)

    if (visibleStack.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WaylineDimens.ScreenGutter),
        contentAlignment = Alignment.TopCenter
    ) {
        visibleStack.forEachIndexed { index, toast ->
            val depthFromTop = (visibleStack.lastIndex - index) // 0 = latest on top
            val offsetY by animateDpAsState(
                targetValue = (depthFromTop * 10).dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "toast_y_${toast.id}"
            )
            val scale by animateFloatAsState(
                targetValue = 1f - (depthFromTop * 0.045f),
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "toast_scale_${toast.id}"
            )
            val alpha by animateFloatAsState(
                targetValue = (1f - depthFromTop * 0.16f).coerceAtLeast(0.6f),
                animationSpec = tween(180),
                label = "toast_alpha_${toast.id}"
            )

            Surface(
                color = colors.primaryButtonBg,
                shape = RoundedCornerShape(14.dp),
                shadowElevation = (10 - depthFromTop * 3).coerceAtLeast(2).dp,
                modifier = Modifier
                    .zIndex((index + 1).toFloat())
                    .offset(y = offsetY)
                    .scale(scale)
                    .alpha(alpha)
                    .fillMaxWidth()
                    .clickable { onDismiss(toast.id) }
                    .testTag("toast_item_${toast.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = WaylineDimens.TouchTarget)
                        .padding(start = 16.dp, end = if (toast.actionLabel != null) 6.dp else 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = toast.message,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryButtonText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (toast.actionLabel != null && toast.onAction != null) {
                        TextButton(
                            onClick = {
                                toast.onAction.invoke()
                                onDismiss(toast.id)
                            },
                            modifier = Modifier.testTag("toast_undo_button")
                        ) {
                            Text(
                                text = toast.actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF8CBAFF)
                            )
                        }
                    }
                }
            }
        }
    }
}

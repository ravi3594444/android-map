package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.ui.theme.ActionBlueLight
import com.example.ui.theme.LiveGreenLight
import com.example.ui.theme.WaylineTheme
import kotlinx.coroutines.delay

private val SplashPureWhite = Color(0xFFFFFFFF)
private const val SHARED_ICON_CENTER_Y_FRACTION = 0.455f

/**
 * Lottie-powered Quick Map startup splash screen that plays the custom 60fps vector
 * radar logo reveal (`R.raw.lottie_quickmap_logo_reveal`) anchored at the exact same
 * screen center (`0.455f` height fraction) as `AuthScreen`, then seamlessly cross-dissolves
 * into the Login screen with zero layout jump or flicker.
 */
@Composable
fun WaylineLogoRevealSplash(
    onBeginTransition: () -> Unit = {},
    onRevealFinished: () -> Unit
) {
    val colors = WaylineTheme.colors
    val logoDescription = stringResource(R.string.splash_logo_content_description)

    val compositionResult = rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_quickmap_logo_reveal)
    )
    val composition = compositionResult.value

    var isHandingOff by remember { mutableStateOf(false) }
    val handoffProgress = remember { Animatable(0f) }

    val lottieProgress by animateLottieCompositionAsState(
        composition = composition,
        iterations = 1,
        isPlaying = composition != null && !isHandingOff,
        speed = 1.45f,
        restartOnPlay = false
    )

    // Trigger seamless handoff as the Lottie radar lock-on ping completes
    LaunchedEffect(lottieProgress, compositionResult.isFailure) {
        if (!isHandingOff && (lottieProgress >= 0.88f || compositionResult.isFailure)) {
            isHandingOff = true
        }
    }

    // Safety fallback so startup can never stall if rendering is interrupted
    LaunchedEffect(Unit) {
        delay(1350L)
        if (!isHandingOff) {
            isHandingOff = true
        }
    }

    // Coordinated cross-dissolve: wake up AuthScreen immediately while splash dissolves smoothly
    LaunchedEffect(isHandingOff) {
        if (isHandingOff) {
            onBeginTransition()
            handoffProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
            onRevealFinished()
        }
    }

    val splashAlpha = (1f - handoffProgress.value).coerceIn(0f, 1f)
    val rawWordmark = ((lottieProgress - 0.30f) / 0.24f).coerceIn(0f, 1f)
    val easedWordmark = 1f - (1f - rawWordmark) * (1f - rawWordmark) * (1f - rawWordmark)
    val wordmarkAlpha = (easedWordmark * ((1f - handoffProgress.value * 1.45f).coerceIn(0f, 1f)))

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = splashAlpha }
            .background(SplashPureWhite)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (!isHandingOff) {
                        isHandingOff = true
                    }
                }
            )
            .testTag("wayline_logo_reveal_splash")
    ) {
        val totalHeight = maxHeight
        val lottieSize = 172.dp
        val iconCenterY = totalHeight * SHARED_ICON_CENTER_Y_FRACTION
        val lottieTopY = iconCenterY - (lottieSize / 2f)

        // Subtle atmospheric radial emerald-azure aura centered behind the Lottie radar icon
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * SHARED_ICON_CENTER_Y_FRACTION)
            val auraRadius = size.minDimension * 0.52f
            val auraIntensity = (0.25f + 0.75f * lottieProgress.coerceIn(0f, 1f)) * splashAlpha
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ActionBlueLight.copy(alpha = 0.09f * auraIntensity),
                        LiveGreenLight.copy(alpha = 0.055f * auraIntensity),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = center
            )
        }

        // Lottie radar logo composition locked to AuthScreen's exact 0.455f vertical icon anchor
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = lottieTopY),
            contentAlignment = Alignment.TopCenter
        ) {
            LottieAnimation(
                composition = composition,
                progress = { lottieProgress },
                modifier = Modifier
                    .size(lottieSize)
                    .graphicsLayer {
                        val handoffScale = 1f - 0.035f * handoffProgress.value
                        scaleX = handoffScale
                        scaleY = handoffScale
                    }
                    .semantics { contentDescription = logoDescription }
                    .testTag("lottie_logo_reveal_animation")
            )
        }

        // Synchronized Quick Map wordmark & live spatial badge directly beneath the radar tile
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = iconCenterY + 72.dp + ((1f - easedWordmark) * 16f).dp)
                .alpha(wordmarkAlpha)
                .padding(horizontal = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.1 + (1f - easedWordmark) * 2.0f).sp
                ),
                color = colors.mainText,
                textAlign = TextAlign.Center
            )
            Surface(
                color = colors.liveStatusTint,
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.liveStatus)
                    )
                    Text(
                        text = stringResource(R.string.splash_brand_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp
                        ),
                        color = colors.liveStatus
                    )
                }
            }
        }
    }
}

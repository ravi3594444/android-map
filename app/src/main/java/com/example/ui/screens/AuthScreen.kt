package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.ui.components.FriendlyErrorMapper
import com.example.ui.components.QuickMapRadarTileIcon
import com.example.ui.components.RadarSpotlightMapBackdrop
import com.example.ui.theme.ActionBlueLight
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.WaylineTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LoginPureWhite = Color(0xFFFFFFFF)
private val LoginCtaTopBlue = Color(0xFF3E8BFF)
private val LoginCtaBottomBlue = Color(0xFF1A73F7)

/**
 * Apple Find My inspired 2-Stage Studio Morphing Login Screen for Quick Map:
 *
 * Synchronized with the app's opening logo reveal (`startAnimation`):
 * Stage 0 (0ms–780ms):
 *  - Pure #FFFFFF canvas with whisper-faint ambient aerial map wash
 *  - Studio-rendered 3D isometric white ceramic radar pedestal
 *  - Centered tight-tracked "Welcome to\nQuick Map" + crisp 2-line subtitle
 *
 * Stage 1 (780ms–1580ms):
 *  - Smooth spring morph from 3D ceramic pedestal -> crisp squircle radar tile
 *  - Luminous azure V-shaped spotlight cone sweeps open upward directly out of the icon center,
 *    revealing the full-clarity daylight aerial map and all 3 smiling 3D friend pins inside the cone
 *  - Luminous azure gradient "Continue with Google" pill (real Jetpack Credential Manager)
 *    + crisp tonal "Explore map preview" pill + 2-line privacy reassurance glide gently into place
 */
@Composable
fun AuthScreen(
    startAnimation: Boolean = true,
    fromSplashReveal: Boolean = false,
    onAuthSuccess: () -> Unit,
    onContinuePreview: () -> Unit = {}
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    val iconEntranceScale = remember { Animatable(if (fromSplashReveal) 0.98f else 0.88f) }
    val iconEntranceAlpha = remember { Animatable(if (fromSplashReveal) 1f else 0f) }
    val isometricProgress = remember { Animatable(if (fromSplashReveal) 0f else 1f) } // Matches front ceramic Lottie tile 1:1 on handoff
    val coneOpenProgress = remember { Animatable(0f) }
    val headlineAlpha = remember { Animatable(0f) }
    val ctaProgress = remember { Animatable(0f) }
    val errorShakeX = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "beacon_pulse_login")
    val beaconPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beacon_pulse"
    )

    LaunchedEffect(startAnimation) {
        if (!startAnimation) return@LaunchedEffect

        // Stage 0: Seamless anchor lock from Lottie splash reveal + headline glide-in
        launch {
            iconEntranceAlpha.animateTo(1f, tween(if (fromSplashReveal) 120 else 300, easing = FastOutSlowInEasing))
        }
        launch {
            iconEntranceScale.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 260f))
        }
        launch {
            delay(if (fromSplashReveal) 140L else 110L)
            headlineAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }

        // Stage 1: Settle into front-facing ceramic squircle + sweep open luminous azure V-cone spotlight over aerial map
        delay(if (fromSplashReveal) 320L else 780L)
        launch {
            isometricProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 185f)
            )
        }
        launch {
            delay(60L)
            coneOpenProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 145f)
            )
        }
        launch {
            delay(180L)
            ctaProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 235f)
            )
        }

        // Silent Jetpack Credential Manager auto sign-in once the reveal settles
        delay(420L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Remain on interactive Login screen */ },
            scope = scope
        )
    }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            listOf(-12f, 10f, -7f, 4f, 0f).forEach { target ->
                errorShakeX.animateTo(target, tween(42))
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LoginPureWhite)
            .testTag("quick_map_login_screen")
    ) {
        val totalHeight = maxHeight
        // Exact pixel-locked icon center fraction so Lottie handoff aligns at 0.455f and V-cone emerges dead-center!
        val stageShift = if (fromSplashReveal) coneOpenProgress.value else (1f - isometricProgress.value)
        val iconCenterYFraction = 0.455f + (0.075f * stageShift)
        val iconSize = 138.dp
        val iconTopY = (totalHeight * iconCenterYFraction) - (iconSize / 2f)

        // 1. Studio daylight aerial map & 3D avatar pins revealed inside the expanding luminous azure V-cone
        RadarSpotlightMapBackdrop(
            coneOpenProgress = coneOpenProgress.value,
            coneOriginYFraction = iconCenterYFraction,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Icon anchored at the EXACT mathematical apex of the spotlight cone (zero vertical drift on any screen!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = iconTopY + ((1f - iconEntranceScale.value) * 20f).dp),
            contentAlignment = Alignment.TopCenter
        ) {
            QuickMapRadarTileIcon(
                size = iconSize,
                isometricProgress = isometricProgress.value,
                beaconPulse = if (isometricProgress.value < 0.15f) beaconPulse else 0f,
                modifier = Modifier.alpha(iconEntranceAlpha.value)
            )
        }

        // 3. Lower Editorial Headline + Luminous Azure Google Sign-In CTA + Privacy Reassurance
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 26.dp, end = 26.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Exact vertical offset directly below the radar icon (same coordinate space as iconTopY)
            Spacer(modifier = Modifier.height((iconTopY + iconSize + 10.dp).coerceAtLeast(196.dp)))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .alpha(headlineAlpha.value)
                    .offset(y = ((1f - headlineAlpha.value) * 14f).dp)
            ) {
                Text(
                    text = "Welcome to\nQuick Map",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 36.sp,
                        lineHeight = 39.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.15).sp
                    ),
                    color = colors.mainText,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Easily locate your devices,\nfriends, and family.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp
                    ),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(ctaProgress.value)
                    .offset(
                        x = errorShakeX.value.dp,
                        y = ((1f - ctaProgress.value) * 26f).dp
                    )
            ) {
                AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }

                // Signature Luminous Azure Pill CTA: Continue with Google (real Jetpack Credential Manager)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = ActionBlueLight.copy(alpha = 0.42f),
                            spotColor = ElectricBlueDeep.copy(alpha = 0.45f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(LoginCtaTopBlue, LoginCtaBottomBlue)
                            )
                        )
                        .clickable(enabled = !isLoading && ctaProgress.value > 0.3f) {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = FriendlyErrorMapper.toFriendlyMessage(
                                        msg,
                                        "Couldn't sign in with Google right now. Please try again."
                                    )
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        }
                        .testTag("google_sign_in_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = LoginPureWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.signing_in),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp
                                ),
                                color = LoginPureWhite
                            )
                        } else {
                            CrispWhiteGoogleMark(modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.sign_in_with_google),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp
                                ),
                                color = LoginPureWhite
                            )
                        }
                    }
                }

                // Crisp tonal secondary pill for quick map exploration
                Surface(
                    color = colors.softFill,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.7.dp, colors.divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !isLoading && ctaProgress.value > 0.3f, onClick = onContinuePreview)
                        .testTag("explore_preview_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Explore map preview",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp
                            ),
                            color = colors.mainText
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showPrivacyPolicy = true }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("auth_privacy_policy_button")
                ) {
                    Text(
                        text = "Your privacy is our priority. We do not share your\nlocation without your consent.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = colors.secondaryText.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.privacy_policy_link),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.actionBlue,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (showPrivacyPolicy) {
            PrivacyPolicyScreen(
                isSignedIn = false,
                showInAppControls = false,
                onBack = { showPrivacyPolicy = false }
            )
        }
    }
}

@Composable
private fun CrispWhiteGoogleMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.17f, cap = StrokeCap.Round)
        val inset = w * 0.14f
        val arcSize = Size(w - inset * 2f, h - inset * 2f)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = LoginPureWhite,
            startAngle = -35f,
            sweepAngle = -275f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawLine(
            color = LoginPureWhite,
            start = Offset(w * 0.52f, h * 0.50f),
            end = Offset(w * 0.86f, h * 0.50f),
            strokeWidth = w * 0.17f,
            cap = StrokeCap.Round
        )
    }
}

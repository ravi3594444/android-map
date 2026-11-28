package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ActionBlueLight
import com.example.ui.theme.LiveGreenLight

private val RadarBlueBeam = Color(0xFF257AFD)
private val RadarAquaGlow = Color(0xFF38BDF8)
private val LoginPureWhite = Color(0xFFFFFFFF)

/**
 * Seamless radial edge-alpha masked studio image modifier:
 * Softly feathers the outer perimeter to transparent alpha via BlendMode.DstIn
 * so studio-rendered white-backdrop 3D icons blend invisibly into #FFFFFF with zero rectangular seam.
 */
fun Modifier.seamlessRadialMask(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.radialGradient(
                0.00f to Color.Black,
                0.76f to Color.Black,
                0.93f to Color(0x55000000),
                0.99f to Color.Transparent,
                1.00f to Color.Transparent,
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.minDimension * 0.53f
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Studio-rendered Quick Map Radar Tile icon (zero letters) that smoothly crossfades & morphs between:
 *  - `isometricProgress = 1f`: Glossy 3D isometric white ceramic radar pedestal with translucent blue sweep wedge
 *  - `isometricProgress = 0f`: Crisp front-facing ceramic squircle radar tile with clean elevation shadow
 */
@Composable
fun QuickMapRadarTileIcon(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
    isometricProgress: Float = 0f,
    beaconPulse: Float = 0f
) {
    val iso = isometricProgress.coerceIn(0f, 1f)
    val flatAlpha = (1f - iso).coerceIn(0f, 1f)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (beaconPulse > 0.01f && flatAlpha > 0.55f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxR = this.size.minDimension * 0.54f
                drawCircle(
                    color = RadarBlueBeam.copy(alpha = (1f - beaconPulse) * 0.24f * flatAlpha),
                    radius = maxR * (0.48f + 0.52f * beaconPulse)
                )
                drawCircle(
                    color = LiveGreenLight.copy(alpha = (1f - beaconPulse) * 0.22f * flatAlpha),
                    radius = maxR * (0.42f + 0.44f * beaconPulse),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }

        // Front-facing flat studio ceramic radar squircle (cleanly framed with soft ambient depth)
        if (flatAlpha > 0.01f) {
            val squircleCorner = size * 0.22f
            Box(
                modifier = Modifier
                    .size(size * 0.78f)
                    .graphicsLayer {
                        alpha = flatAlpha
                        val s = 0.90f + 0.10f * flatAlpha
                        scaleX = s
                        scaleY = s
                    }
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(squircleCorner),
                        ambientColor = Color(0x301A73F7),
                        spotColor = Color(0x380F172A)
                    )
                    .clip(RoundedCornerShape(squircleCorner))
                    .background(LoginPureWhite),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_quickmap_icon_flat_1795847091690),
                    contentDescription = "Quick Map radar icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Zoom gently past the baked white margin so the glossy ceramic tile fills the squircle cleanly
                            scaleX = 1.24f
                            scaleY = 1.24f
                        }
                )
            }
        }

        // 3D isometric ceramic radar pedestal (Stage 0)
        if (iso > 0.01f) {
            Image(
                painter = painterResource(id = R.drawable.img_quickmap_icon_3d_1795847087451),
                contentDescription = "Quick Map 3D radar icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = iso
                        val s = (0.93f + 0.07f * iso) * 1.08f
                        scaleX = s
                        scaleY = s
                    }
                    .seamlessRadialMask()
            )
        }
    }
}

/**
 * Full-screen Find My-style spotlight backdrop using studio-rendered aerial map & 3D smiling avatar pins:
 *  - Ultra-faint ambient aerial map across the upper viewport fading softly into pure #FFFFFF
 *  - Expanding luminous azure V-shaped spotlight cone emerging dead-center from the radar icon apex
 *  - Crystal-clear daylight green/aqua aerial map + all 3 smiling 3D avatar pins positioned cleanly inside the cone!
 */
@Composable
fun RadarSpotlightMapBackdrop(
    coneOpenProgress: Float,
    coneOriginYFraction: Float,
    modifier: Modifier = Modifier
) {
    val open = coneOpenProgress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LoginPureWhite)
    ) {
        // 1. Ultra-subtle ambient daylight map texture in the upper half fading smoothly to pure #FFFFFF
        Image(
            painter = painterResource(id = R.drawable.img_quickmap_spotlight_map_1795847090013),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .alpha(0.085f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color(0x14FFFFFF),
                        0.34f to Color(0xB8FFFFFF),
                        0.58f to LoginPureWhite,
                        1.00f to LoginPureWhite
                    )
                )
        )

        // 2. Expanding V-shaped Spotlight Cone revealing the vibrant aerial map & 3D avatar pins
        if (open > 0.01f) {
            val coneShape = remember(open, coneOriginYFraction) {
                GenericShape { size, _ ->
                    val apexX = size.width * 0.5f
                    val apexY = size.height * coneOriginYFraction
                    val halfSpanX = size.width * (0.05f + 0.66f * open)
                    val topY = apexY - (apexY + size.height * 0.04f) * open
                    moveTo(apexX, apexY)
                    lineTo(apexX - halfSpanX, topY)
                    lineTo(apexX + halfSpanX, topY)
                    close()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(coneShape)
            ) {
                // Anchor the portrait map specifically to the upper spotlight region so all 3 avatars sit inside the cone!
                Image(
                    painter = painterResource(id = R.drawable.img_quickmap_spotlight_map_1795847090013),
                    contentDescription = "Quick Map live friend radar spotlight",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight((coneOriginYFraction + 0.06f).coerceIn(0.52f, 0.70f))
                        .graphicsLayer {
                            val zoom = 1.07f - 0.07f * open
                            scaleX = zoom
                            scaleY = zoom
                            alpha = (0.35f + 0.65f * open).coerceIn(0f, 1f)
                        }
                )

                // Crisp luminous azure spotlight beam rising from the icon center, leaving upper map vivid & clear
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val apexY = size.height * coneOriginYFraction
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.48f to RadarAquaGlow.copy(alpha = 0.06f * open),
                            0.74f to RadarBlueBeam.copy(alpha = 0.34f * open),
                            0.92f to RadarBlueBeam.copy(alpha = 0.72f * open),
                            1.00f to ActionBlueLight.copy(alpha = 0.88f * open),
                            startY = 0f,
                            endY = apexY
                        )
                    )
                }
            }

            // Soft glowing edge rays defining the V-cone beam
            Canvas(modifier = Modifier.fillMaxSize()) {
                val apex = Offset(size.width * 0.5f, size.height * coneOriginYFraction)
                val halfSpanX = size.width * (0.05f + 0.66f * open)
                val topY = (apex.y - (apex.y + size.height * 0.04f) * open).coerceAtLeast(0f)
                val rayBrush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, RadarBlueBeam.copy(alpha = 0.38f * open)),
                    startY = topY,
                    endY = apex.y
                )
                drawLine(
                    brush = rayBrush,
                    start = Offset(apex.x - halfSpanX, topY),
                    end = apex,
                    strokeWidth = 1.4.dp.toPx()
                )
                drawLine(
                    brush = rayBrush,
                    start = Offset(apex.x + halfSpanX, topY),
                    end = apex,
                    strokeWidth = 1.4.dp.toPx()
                )
            }
        }
    }
}

/**
 * Compact wrapper retained so existing callers (`WaylineLogoMark`) render the crisp
 * front-facing Quick Map Radar Tile emblem consistently everywhere in the app.
 */
@Composable
fun WaylineLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    QuickMapRadarTileIcon(
        modifier = modifier,
        size = size,
        isometricProgress = 0f
    )
}


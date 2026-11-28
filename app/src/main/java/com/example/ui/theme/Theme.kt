package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shared layout & spacing tokens used across every screen, sheet, bar, and chat surface.
 */
object WaylineDimens {
    val ScreenGutter = 20.dp
    val AvatarTextGap = 12.dp
    val SectionGap = 24.dp
    val TopBarMinHeight = 52.dp
    val BottomBarHeight = 58.dp
    val IconSize = 18.dp
    val TabIconSize = 19.dp
    val ButtonIconSize = 15.dp
    val ButtonHeight = 48.dp
    val TouchTarget = 48.dp
    val SameSpeakerGap = 4.dp
    val SpeakerChangeGap = 16.dp
    val DividerThickness = 0.65.dp
}

/**
 * Semantic color roles exposed via [WaylineTheme.colors] so every screen pulls
 * permanent shades from one central source of truth.
 */
@Immutable
data class WaylineColors(
    val canvasBg: Color,
    val sheetSurface: Color,
    val softFill: Color,
    val mainText: Color,
    val secondaryText: Color,
    val actionBlue: Color,
    val onActionBlue: Color,
    val liveStatus: Color,
    val liveStatusTint: Color,
    val divider: Color,
    val hairlineBorder: Color,
    val primaryButtonBg: Color,
    val primaryButtonText: Color,
    val offlineStatus: Color
)

private val LightWaylineColors = WaylineColors(
    canvasBg = CanvasBgLight,
    sheetSurface = SheetSurfaceLight,
    softFill = SoftFillLight,
    mainText = MainTextLight,
    secondaryText = SecondaryTextLight,
    actionBlue = ActionBlueLight,
    onActionBlue = OnActionBlueLight,
    liveStatus = LiveGreenLight,
    liveStatusTint = LiveGreenTintLight,
    divider = DividerLight,
    hairlineBorder = HairlineBorderLight,
    primaryButtonBg = PrimaryButtonLight,
    primaryButtonText = SheetSurfaceLight,
    offlineStatus = OfflineAmber
)

private val DarkWaylineColors = WaylineColors(
    canvasBg = CanvasBgDark,
    sheetSurface = SheetSurfaceDark,
    softFill = SoftFillDark,
    mainText = MainTextDark,
    secondaryText = SecondaryTextDark,
    actionBlue = ActionBlueDark,
    onActionBlue = OnActionBlueDark,
    liveStatus = LiveGreenDark,
    liveStatusTint = LiveGreenTintDark,
    divider = DividerDark,
    hairlineBorder = HairlineBorderDark,
    primaryButtonBg = PrimaryButtonDark,
    primaryButtonText = SheetSurfaceDark,
    offlineStatus = OfflineAmber
)

val LocalWaylineColors = staticCompositionLocalOf { LightWaylineColors }

private val WaylineLightScheme = lightColorScheme(
    primary = ActionBlueLight,
    onPrimary = OnActionBlueLight,
    primaryContainer = ElectricBlueTint,
    onPrimaryContainer = ActionBlueLight,
    secondary = MainTextLight,
    onSecondary = SheetSurfaceLight,
    secondaryContainer = SoftFillLight,
    onSecondaryContainer = MainTextLight,
    tertiary = LiveGreenLight,
    onTertiary = SheetSurfaceLight,
    background = SheetSurfaceLight,
    onBackground = MainTextLight,
    surface = SheetSurfaceLight,
    onSurface = MainTextLight,
    surfaceVariant = SoftFillLight,
    onSurfaceVariant = SecondaryTextLight,
    surfaceContainerLowest = SheetSurfaceLight,
    surfaceContainerLow = SheetSurfaceLight,
    surfaceContainer = SoftFillLight,
    surfaceContainerHigh = SoftFillLight,
    outline = DividerLight,
    outlineVariant = DividerLight,
    error = AlertRed,
    onError = SheetSurfaceLight
)

private val WaylineDarkScheme = darkColorScheme(
    primary = ActionBlueDark,
    onPrimary = OnActionBlueDark,
    primaryContainer = Color(0xFF1A2D4A),
    onPrimaryContainer = ActionBlueDark,
    secondary = MainTextDark,
    onSecondary = SheetSurfaceDark,
    secondaryContainer = SoftFillDark,
    onSecondaryContainer = MainTextDark,
    tertiary = LiveGreenDark,
    onTertiary = SheetSurfaceDark,
    background = SheetSurfaceDark,
    onBackground = MainTextDark,
    surface = SheetSurfaceDark,
    onSurface = MainTextDark,
    surfaceVariant = SoftFillDark,
    onSurfaceVariant = SecondaryTextDark,
    surfaceContainerLowest = SheetSurfaceDark,
    surfaceContainerLow = SheetSurfaceDark,
    surfaceContainer = SoftFillDark,
    surfaceContainerHigh = SoftFillDark,
    outline = DividerDark,
    outlineVariant = DividerDark,
    error = AlertRed,
    onError = SheetSurfaceDark
)

val WaylineShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object WaylineTheme {
    val colors: WaylineColors
        @Composable get() = LocalWaylineColors.current
}

@Composable
fun WaylineTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WaylineDarkScheme else WaylineLightScheme
    val semanticColors = if (darkTheme) DarkWaylineColors else LightWaylineColors

    CompositionLocalProvider(LocalWaylineColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WaylineTypography,
            shapes = WaylineShapes,
            content = content
        )
    }
}

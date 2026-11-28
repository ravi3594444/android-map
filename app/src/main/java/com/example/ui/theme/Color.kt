package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Quick Map Daylight Spatial Emerald & Azure Palette (vibrant, crisp, cohesive with radar icon)
// Light Mode Roles
val CanvasBgLight = Color(0xFFF4F7FC)         // Cool porcelain-sky page canvas
val SheetSurfaceLight = Color(0xFFFFFFFF)     // Pure luminous ceramic sheet / bar / pill
val SoftFillLight = Color(0xFFEEF3FA)         // Fresh cool-ice input, chip & action tile fill
val MainTextLight = Color(0xFF0F172A)         // Deep crisp slate-navy ink
val PrimaryButtonLight = Color(0xFF101828)    // Rich midnight-sapphire primary button
val SecondaryTextLight = Color(0xFF526075)    // Clean cool-slate secondary copy
val ActionBlueLight = Color(0xFF1A73F7)       // Vivid luminous Find-My cobalt-azure
val OnActionBlueLight = Color(0xFFFFFFFF)     // Crisp white on azure
val LiveGreenLight = Color(0xFF12A854)        // Signature Quick Map emerald radar green
val LiveGreenTintLight = Color(0xFFE4F8ED)    // Fresh emerald mist badge fill
val DividerLight = Color(0xFFE3EAF4)          // Delicate cool hairline divider
val HairlineBorderLight = Color(0x160F172A)   // Precision rim stroke for map-floating pills

// Dark Mode Roles (deep midnight spatial parity)
val CanvasBgDark = Color(0xFF0D131D)
val SheetSurfaceDark = Color(0xFF141C2A)
val SoftFillDark = Color(0xFF1E293B)
val MainTextDark = Color(0xFFF5F8FD)
val PrimaryButtonDark = Color(0xFFF1F5FB)
val SecondaryTextDark = Color(0xFF9FB0C7)
val ActionBlueDark = Color(0xFF5BA2FF)
val OnActionBlueDark = Color(0xFF0B1F3A)
val LiveGreenDark = Color(0xFF34D399)
val LiveGreenTintDark = Color(0xFF123026)
val DividerDark = Color(0xFF263348)
val HairlineBorderDark = Color(0x24FFFFFF)

// Secondary status accents
val OfflineAmber = Color(0xFFD97706)
val OfflineAmberTint = Color(0xFFFEF5E7)
val AlertRed = Color(0xFFE53935)

// Compatibility aliases mapped strictly to the refined semantic roles above
val PureWhite = SheetSurfaceLight
val PorcelainSurface = SoftFillLight
val MistContainer = SoftFillLight
val HairlineLight = DividerLight
val ObsidianBlack = MainTextLight
val CarbonSurface = SheetSurfaceDark
val GraphiteCard = SoftFillDark
val SlateBorderDark = DividerDark
val ElectricBlue = ActionBlueLight
val ElectricBlueDeep = Color(0xFF155CE0)
val ElectricBlueTint = Color(0xFFEAF2FF)
val OnlineGreen = LiveGreenLight
val OnlineGreenBg = LiveGreenTintLight

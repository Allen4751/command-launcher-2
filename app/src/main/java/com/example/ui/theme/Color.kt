package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Primary accent palette (iOS-refined Azure)
val AuraBlueLight = Color(0xFF007AFF)
val AuraBlueDark = Color(0xFF0A84FF)
val AuraIndigoLight = Color(0xFF5856D6)
val AuraIndigoDark = Color(0xFF7D7AFF)
val AuraTealLight = Color(0xFF0E9F9A)
val AuraTealDark = Color(0xFF34D1C6)

// Light mode neutrals (clean, airy, flat-with-subtle-depth default)
val LightBackground = Color(0xFFF4F6FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EDF5)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceMuted = Color(0xFF64748B)
val LightOutline = Color(0xFFD6DCE8)
val LightDestructive = Color(0xFFFF3B30)

// Dark mode neutrals (deep obsidian-slate)
val DarkBackground = Color(0xFF0B0F19)
val DarkSurface = Color(0xFF151C2C)
val DarkSurfaceVariant = Color(0xFF1F293D)
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceMuted = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF2D3A54)
val DarkDestructive = Color(0xFFFF453A)

/**
 * Semantic tokens for frosted-glass panels, dock pills, folder surfaces,
 * and wallpaper-adaptive hairline highlights.
 */
@Immutable
data class AuraGlassPalette(
    val dockFill: Color,
    val surfaceFill: Color,
    val sheetFill: Color,
    val drawerFill: Color,
    val controlTileFill: Color,
    val controlTileActive: Color,
    val controlCenterVeil: Color,
    val searchPillFill: Color,
    val borderHighlight: Color,
    val borderSubtle: Color,
    val iconShadowTint: Color,
    val iconLabelText: Color,
    val iconLabelShadow: Color,
    val scrim: Color,
    val pillIndicatorActive: Color,
    val pillIndicatorInactive: Color,
    val accentBlue: Color,
    val destructive: Color
)

val LightGlassPalette = AuraGlassPalette(
    dockFill = Color(0x9EFFFFFF),
    surfaceFill = Color(0xB8FFFFFF),
    sheetFill = Color(0xD6F6F8FC),
    drawerFill = Color(0xA6F4F7FC),
    controlTileFill = Color(0x9EFFFFFF),
    controlTileActive = AuraBlueLight,
    controlCenterVeil = Color(0x38EEF2FA),
    searchPillFill = Color(0x8CE8EDF6),
    borderHighlight = Color(0xCCFFFFFF),
    borderSubtle = Color(0x280F172A),
    iconShadowTint = Color(0x1F0F172A),
    iconLabelText = Color(0xFF0F172A),
    iconLabelShadow = Color(0xB3FFFFFF),
    scrim = Color(0x380F172A),
    pillIndicatorActive = Color(0xFF0F172A),
    pillIndicatorInactive = Color(0x400F172A),
    accentBlue = AuraBlueLight,
    destructive = LightDestructive
)

val DarkGlassPalette = AuraGlassPalette(
    dockFill = Color(0x78141B2B),
    surfaceFill = Color(0x94161F31),
    sheetFill = Color(0xD10E1320),
    drawerFill = Color(0x9E0B101C),
    controlTileFill = Color(0x781C2538),
    controlTileActive = AuraBlueDark,
    controlCenterVeil = Color(0x47090D16),
    searchPillFill = Color(0x80243048),
    borderHighlight = Color(0x42FFFFFF),
    borderSubtle = Color(0x2BFFFFFF),
    iconShadowTint = Color(0x52000000),
    iconLabelText = Color(0xFFF8FAFC),
    iconLabelShadow = Color(0x99000000),
    scrim = Color(0x5C000000),
    pillIndicatorActive = Color(0xFFFFFFFF),
    pillIndicatorInactive = Color(0x52FFFFFF),
    accentBlue = AuraBlueDark,
    destructive = DarkDestructive
)

val LocalAuraGlass = staticCompositionLocalOf { LightGlassPalette }

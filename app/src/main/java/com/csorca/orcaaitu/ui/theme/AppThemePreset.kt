package com.csorca.orcaaitu.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemePreset(
    val id: String,
    val isLight: Boolean,
    val swatchColor: Color,
    val selectionRingColor: Color
) {
    OBSIDIAN(
        id = "obsidian",
        isLight = false,
        swatchColor = Color(0xFF141824),
        selectionRingColor = Color(0xFF60A5FA)
    ),
    SWISS_PAPER(
        id = "swiss_paper",
        isLight = true,
        swatchColor = Color(0xFFF3EFE6),
        selectionRingColor = Color(0xFFE11D48)
    ),
    SAKURA_BLUSH(
        id = "sakura_blush",
        isLight = true,
        swatchColor = Color(0xFFF472B6),
        selectionRingColor = Color(0xFFEC4899)
    );

    companion object {
        fun fromId(id: String?): AppThemePreset {
            return entries.find { it.id.equals(id, ignoreCase = true) } ?: OBSIDIAN
        }
    }
}

@Immutable
data class AituPalette(
    val preset: AppThemePreset,
    val isLight: Boolean,
    val isCustomWallpaper: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val emerald: Color,
    val rose: Color,
    val amber: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val glassSurface: Color,
    val glassSurfaceCard: Color,
    val glassSurfaceInner: Color,
    val glassBorder: Color,
    val glassBorderSubtle: Color,
    val glassBorderHighlight: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val activePillBg: Color,
    val activePillText: Color,
    val dockBackground: Color,
    val dockTopLine: Color,
    val dockFluidColor: Color,
    val dockIconActive: Color,
    val dockIconMuted: Color,
    val dockIconFillHint: Color,
    val iconStrokeWidth: Float,
    val iconSharpCorners: Boolean,
    val useSliderSettingsIcon: Boolean,
    val useSerifHeaders: Boolean
)

private val ObsidianPalette = AituPalette(
    preset = AppThemePreset.OBSIDIAN,
    isLight = false,
    isCustomWallpaper = false,
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF04101D),
    accent = Color(0xFF60A5FA),
    emerald = Color(0xFF34D399),
    rose = Color(0xFFFB7185),
    amber = Color(0xFFFBBF24),
    background = Color(0xFF08090C),
    surface = Color(0xFF111318),
    surfaceVariant = Color(0xFF1A1E27),
    glassSurface = Color(0xFF111318),
    glassSurfaceCard = Color(0xFF0D0F14),
    glassSurfaceInner = Color(0xFF0B0C10),
    glassBorder = Color(0xFF232834),
    glassBorderSubtle = Color(0xFF1B1F29),
    glassBorderHighlight = Color(0xFF3A4458),
    cardBorder = Color(0xFF1E222B),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    activePillBg = Color(0xFFF1F5F9),
    activePillText = Color(0xFF090A0D),
    dockBackground = Color(0xFF0D0F14),
    dockTopLine = Color(0xFF1C2029),
    dockFluidColor = Color(0x3360A5FA),
    dockIconActive = Color(0xFFFFFFFF),
    dockIconMuted = Color(0xFF64748B),
    dockIconFillHint = Color(0x2E60A5FA),
    iconStrokeWidth = 1.7f,
    iconSharpCorners = true,
    useSliderSettingsIcon = true,
    useSerifHeaders = false
)

private val SwissPaperPalette = AituPalette(
    preset = AppThemePreset.SWISS_PAPER,
    isLight = true,
    isCustomWallpaper = false,
    primary = Color(0xFFE11D48),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFFE11D48),
    emerald = Color(0xFF059669),
    rose = Color(0xFFDC2626),
    amber = Color(0xFFD97706),
    background = Color(0xFFF4F0E8),
    surface = Color(0xFFFFFDF8),
    surfaceVariant = Color(0xFFEDE6D7),
    glassSurface = Color(0xFFFFFDF8),
    glassSurfaceCard = Color(0xFFFFFDF8),
    glassSurfaceInner = Color(0xFFF6F2E9),
    glassBorder = Color(0xFFDFD7C8),
    glassBorderSubtle = Color(0xFFE8E1D3),
    glassBorderHighlight = Color(0xFFCBBFA9),
    cardBorder = Color(0xFFDFD7C8),
    textPrimary = Color(0xFF161513),
    textSecondary = Color(0xFF57534E),
    textMuted = Color(0xFF8C857B),
    activePillBg = Color(0xFF161513),
    activePillText = Color(0xFFFFFFFF),
    dockBackground = Color(0xFFFBF8F1),
    dockTopLine = Color(0x1A161513),
    dockFluidColor = Color(0xFF161513),
    dockIconActive = Color(0xFFFFFFFF),
    dockIconMuted = Color(0xFF78716C),
    dockIconFillHint = Color(0x1FE11D48),
    iconStrokeWidth = 1.5f,
    iconSharpCorners = false,
    useSliderSettingsIcon = false,
    useSerifHeaders = true
)

private val SakuraBlushPalette = AituPalette(
    preset = AppThemePreset.SAKURA_BLUSH,
    isLight = true,
    isCustomWallpaper = false,
    primary = Color(0xFFEC4899),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFFEC4899),
    emerald = Color(0xFF059669),
    rose = Color(0xFFE11D48),
    amber = Color(0xFFD97706),
    background = Color(0xFFFDF2F6),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFFCE7F3),
    glassSurface = Color(0xFFFFFFFF),
    glassSurfaceCard = Color(0xFFFFFFFF),
    glassSurfaceInner = Color(0xFFFDF5F8),
    glassBorder = Color(0xFFF2D7E3),
    glassBorderSubtle = Color(0xFFF5E2EB),
    glassBorderHighlight = Color(0xFFF9A8D4),
    cardBorder = Color(0xFFF2D7E3),
    textPrimary = Color(0xFF27131D),
    textSecondary = Color(0xFF835B6E),
    textMuted = Color(0xFFA68091),
    activePillBg = Color(0xFFEC4899),
    activePillText = Color(0xFFFFFFFF),
    dockBackground = Color(0xFFFFF8FA),
    dockTopLine = Color(0xFFF0D5E0),
    dockFluidColor = Color(0xFFEC4899),
    dockIconActive = Color(0xFFFFFFFF),
    dockIconMuted = Color(0xFF9E7688),
    dockIconFillHint = Color(0x24EC4899),
    iconStrokeWidth = 1.75f,
    iconSharpCorners = false,
    useSliderSettingsIcon = true,
    useSerifHeaders = false
)

private fun liquidGlassPhotoPalette(basePreset: AppThemePreset) = AituPalette(
    preset = basePreset,
    isLight = false,
    isCustomWallpaper = true,
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF04121E),
    accent = Color(0xFF38BDF8),
    emerald = Color(0xFF34D399),
    rose = Color(0xFFFB7185),
    amber = Color(0xFFFBBF24),
    background = Color(0xFF090B10),
    surface = Color(0xFF111622),
    surfaceVariant = Color(0xFF1C2436),
    glassSurface = Color(0x8F0D111A),
    glassSurfaceCard = Color(0x8F0D111A),
    glassSurfaceInner = Color(0x8A090D15),
    glassBorder = Color(0x3BFFFFFF),
    glassBorderSubtle = Color(0x24FFFFFF),
    glassBorderHighlight = Color(0x66FFFFFF),
    cardBorder = Color(0x38FFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    activePillBg = Color(0xFF38BDF8),
    activePillText = Color(0xFF04121E),
    dockBackground = Color(0xDB0C101A),
    dockTopLine = Color(0x29FFFFFF),
    dockFluidColor = Color(0x5C38BDF8),
    dockIconActive = Color(0xFFFFFFFF),
    dockIconMuted = Color(0xFFCBD5E1),
    dockIconFillHint = Color(0x3638BDF8),
    iconStrokeWidth = 1.8f,
    iconSharpCorners = false,
    useSliderSettingsIcon = false,
    useSerifHeaders = false
)

fun resolveAituPalette(preset: AppThemePreset, useCustomWallpaper: Boolean): AituPalette {
    if (useCustomWallpaper) return liquidGlassPhotoPalette(preset)
    return when (preset) {
        AppThemePreset.OBSIDIAN -> ObsidianPalette
        AppThemePreset.SWISS_PAPER -> SwissPaperPalette
        AppThemePreset.SAKURA_BLUSH -> SakuraBlushPalette
    }
}

val LocalAituColors = staticCompositionLocalOf { ObsidianPalette }

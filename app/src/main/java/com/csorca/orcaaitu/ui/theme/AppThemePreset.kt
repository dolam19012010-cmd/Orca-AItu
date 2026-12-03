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
        swatchColor = Color(0xFFFAFAFA),
        selectionRingColor = Color(0xFF18181B)
    ),
    SAKURA_BLUSH(
        id = "sakura_blush",
        isLight = true,
        swatchColor = Color(0xFFF472B6),
        selectionRingColor = Color(0xFFEC4899)
    ),
    PIXEL_NATURE(
        id = "pixel_nature",
        isLight = true,
        swatchColor = Color(0xFF56B870),
        selectionRingColor = Color(0xFF0284C7)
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
    primary = Color(0xFF18181B),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF18181B),
    emerald = Color(0xFF059669),
    rose = Color(0xFFDC2626),
    amber = Color(0xFFD97706),
    background = Color(0xFFF5F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFECECEF),
    glassSurface = Color(0xFFFFFFFF),
    glassSurfaceCard = Color(0xFFFFFFFF),
    glassSurfaceInner = Color(0xFFF4F4F5),
    glassBorder = Color(0xFFE4E4E7),
    glassBorderSubtle = Color(0xFFEDEDEF),
    glassBorderHighlight = Color(0xFFD4D4D8),
    cardBorder = Color(0xFFE2E2E6),
    textPrimary = Color(0xFF09090B),
    textSecondary = Color(0xFF52525B),
    textMuted = Color(0xFF8E8E93),
    activePillBg = Color(0xFF18181B),
    activePillText = Color(0xFFFFFFFF),
    dockBackground = Color(0xFFFFFFFF),
    dockTopLine = Color(0xFFE4E4E7),
    dockFluidColor = Color(0xFF18181B),
    dockIconActive = Color(0xFFFFFFFF),
    dockIconMuted = Color(0xFF71717A),
    dockIconFillHint = Color(0x1418181B),
    iconStrokeWidth = 1.6f,
    iconSharpCorners = false,
    useSliderSettingsIcon = true,
    useSerifHeaders = false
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

private val PixelNaturePalette = AituPalette(
    preset = AppThemePreset.PIXEL_NATURE,
    isLight = true,
    isCustomWallpaper = false,
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF0369A1),
    emerald = Color(0xFF059669),
    rose = Color(0xFFDC2626),
    amber = Color(0xFFD97706),
    background = Color(0xFF8CCCF6),
    surface = Color(0xEEF4FAFF),
    surfaceVariant = Color(0xCFE6F4EC),
    glassSurface = Color(0x74FFFFFF),
    glassSurfaceCard = Color(0x78FFFFFF),
    glassSurfaceInner = Color(0x66FFFFFF),
    glassBorder = Color(0xB8FFFFFF),
    glassBorderSubtle = Color(0x88DCEEE2),
    glassBorderHighlight = Color(0xE0BAE6FD),
    cardBorder = Color(0x90CBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    activePillBg = Color(0xFF2CB5E8),
    activePillText = Color(0xFFFFFFFF),
    dockBackground = Color.Transparent,
    dockTopLine = Color.Transparent,
    dockFluidColor = Color(0xFF2CB5E8),
    dockIconActive = Color(0xFF0284C7),
    dockIconMuted = Color(0xFF5C3A21),
    dockIconFillHint = Color(0x2E0284C7),
    iconStrokeWidth = 1.75f,
    iconSharpCorners = true,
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
    surface = Color(0xFF141821),
    surfaceVariant = Color(0xFF202531),
    glassSurface = Color(0x3318181B),
    glassSurfaceCard = Color(0x2E09090B),
    glassSurfaceInner = Color(0x2418181B),
    glassBorder = Color(0x38FFFFFF),
    glassBorderSubtle = Color(0x22FFFFFF),
    glassBorderHighlight = Color(0x66FFFFFF),
    cardBorder = Color(0x33FFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE2E8F0),
    textMuted = Color(0xFFCBD5E1),
    activePillBg = Color(0xFF38BDF8),
    activePillText = Color(0xFF04121E),
    dockBackground = Color(0x4D09090B),
    dockTopLine = Color(0x29FFFFFF),
    dockFluidColor = Color(0x4D38BDF8),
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
        AppThemePreset.PIXEL_NATURE -> PixelNaturePalette
    }
}

val LocalAituColors = staticCompositionLocalOf { ObsidianPalette }

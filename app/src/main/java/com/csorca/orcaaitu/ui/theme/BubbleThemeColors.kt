package com.csorca.orcaaitu.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.csorca.orcaaitu.data.preferences.UserPreferences

private fun Color.toPureArgb(): Int {
    val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

private fun withAlphaInt(color: Color, alphaFactor: Float): Int {
    return color.copy(alpha = alphaFactor.coerceIn(0f, 1f)).toPureArgb()
}

@Immutable
data class CollapsedOrbStyle(
    val gradientColors: List<Int>,
    val borderColor: Int,
    val borderWidthDp: Float,
    val logoTintColor: Int? = null,
    val hasSpecularArc: Boolean = false,
    val radialCenterOffset: Boolean = false,
    val containerSizeDp: Int = 44,
    val logoSizeDp: Int = 28,
    val usePixelMeadowArt: Boolean = false,
    val usePixelPoppyUnreadBadge: Boolean = false
)

fun resolveCollapsedOrbStyle(
    preset: AppThemePreset,
    useCustomWallpaper: Boolean
): CollapsedOrbStyle {
    if (useCustomWallpaper) {
        return CollapsedOrbStyle(
            gradientColors = listOf(0xFF27272A.toInt(), 0xFF09090B.toInt()),
            borderColor = 0xFFFFFFFF.toInt(),
            borderWidthDp = 1.0f,
            logoTintColor = null,
            hasSpecularArc = false,
            radialCenterOffset = false
        )
    }
    return when (preset) {
        AppThemePreset.PIXEL_NATURE -> CollapsedOrbStyle(
            gradientColors = listOf(0xFF38BDF8.toInt(), 0xFF0284C7.toInt()),
            borderColor = 0xFFFFFFFF.toInt(),
            borderWidthDp = 0f,
            logoTintColor = 0xFF0B1120.toInt(),
            hasSpecularArc = false,
            radialCenterOffset = false,
            containerSizeDp = 50,
            logoSizeDp = 23,
            usePixelMeadowArt = true,
            usePixelPoppyUnreadBadge = true
        )
        AppThemePreset.SWISS_PAPER -> CollapsedOrbStyle(
            gradientColors = listOf(0xFFFFFFFF.toInt(), 0xFFF4F4F5.toInt(), 0xFFE4E4E7.toInt()),
            borderColor = 0xFF18181B.toInt(),
            borderWidthDp = 1.6f,
            logoTintColor = 0xFF09090B.toInt(),
            hasSpecularArc = true,
            radialCenterOffset = true
        )
        AppThemePreset.SAKURA_BLUSH -> CollapsedOrbStyle(
            gradientColors = listOf(0xFFFFFFFF.toInt(), 0xFFFDF2F8.toInt(), 0xFFFCE7F3.toInt()),
            borderColor = 0xFFEC4899.toInt(),
            borderWidthDp = 1.6f,
            logoTintColor = 0xFF9D174D.toInt(),
            hasSpecularArc = true,
            radialCenterOffset = true
        )
        AppThemePreset.OBSIDIAN -> CollapsedOrbStyle(
            gradientColors = listOf(0xFF27272A.toInt(), 0xFF09090B.toInt()),
            borderColor = 0xFFFFFFFF.toInt(),
            borderWidthDp = 1.0f,
            logoTintColor = null,
            hasSpecularArc = false,
            radialCenterOffset = false
        )
    }
}

@Immutable
data class BubbleThemeColors(
    val themeKey: String,
    val isLight: Boolean,
    val isCustomWallpaper: Boolean,
    val isPixelNature: Boolean = false,
    val collapsedOrb: CollapsedOrbStyle = resolveCollapsedOrbStyle(AppThemePreset.OBSIDIAN, useCustomWallpaper = false),
    val wallpaperAvgColor: Int,
    val cardBg: Int,
    val cardStroke: Int,
    val innerCardBg: Int,
    val innerCardStroke: Int,
    val inputContainerBg: Int,
    val inputFieldBg: Int,
    val inputFieldStroke: Int,
    val dialogBackdrop: Int,
    val dialogBg: Int,
    val dialogStroke: Int,
    val toolbarBg: Int,
    val toolbarStroke: Int,
    val toolbarDivider: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val onPrimary: Int,
    val primary: Int,
    val accent: Int,
    val emerald: Int,
    val rose: Int,
    val amber: Int,
    val selectionHighlight: Int,
    val sessionSelectedBg: Int,
    val sessionSelectedStroke: Int,
    val sessionSelectedText: Int,
    val sessionIdleBg: Int,
    val sessionIdleStroke: Int,
    val sessionIdleText: Int,
    val thinkingSelectedBg: Int,
    val thinkingSelectedStroke: Int,
    val thinkingSelectedText: Int,
    val thinkingIdleBg: Int,
    val thinkingIdleStroke: Int,
    val thinkingIdleText: Int,
    val deferActiveBg: Int,
    val deferActiveStroke: Int,
    val deferActiveText: Int,
    val stopBtnBg: Int,
    val stopBtnStroke: Int,
    val stopBtnText: Int,
    val sendIdleBg: Int,
    val sendIdleStroke: Int,
    val sendIdleText: Int,
    val queuedHintBg: Int,
    val queuedHintStroke: Int,
    val taskRowBg: Int,
    val taskRowCancelledBg: Int,
    val taskRowStrokeNormal: Int,
    val taskRowStrokePinned: Int,
    val taskRowStrokePlanned: Int,
    val taskRowStrokeCancelled: Int,
    val pinPillBg: Int,
    val pinPillText: Int,
    val deadlinePlannedBg: Int,
    val deadlinePlannedStroke: Int,
    val deadlinePlannedText: Int,
    val deadlineUrgentBg: Int,
    val deadlineUrgentStroke: Int,
    val deadlineUrgentText: Int,
    val sourcePillBg: Int,
    val sourcePillStroke: Int,
    val sourcePillText: Int,
    val alarmActiveBg: Int,
    val alarmActiveStroke: Int,
    val alarmActiveText: Int,
    val alarmIdleBg: Int,
    val alarmIdleStroke: Int,
    val alarmIdleText: Int,
    val cancelledPillBg: Int,
    val cancelledPillStroke: Int,
    val dragPillOutsideBg: Int,
    val dragPillOutsideStroke: Int,
    val dragPillInsideBg: Int,
    val dragPillInsideStroke: Int
)

fun resolveBubbleThemeColors(
    preset: AppThemePreset,
    useCustomWallpaper: Boolean,
    wallpaperAvgColor: Int = 0
): BubbleThemeColors {
    val palette = resolveAituPalette(preset, useCustomWallpaper)
    val isLight = palette.isLight
    val isPhoto = palette.isCustomWallpaper
    val isPixelNature = !isPhoto && preset == AppThemePreset.PIXEL_NATURE

    val cardBg = when {
        isPhoto -> 0xDD09090B.toInt()
        isPixelNature -> 0xEBF4FAFF.toInt()
        else -> palette.glassSurface.toPureArgb()
    }
    val innerBg = when {
        isPhoto -> 0x2618181B
        else -> palette.glassSurfaceInner.toPureArgb()
    }
    val inputContainerBg = when {
        isPhoto -> 0x4509090B
        isPixelNature -> 0xD8F2F9FC.toInt()
        isLight -> palette.dockBackground.toPureArgb()
        else -> 0xFF0B0C10.toInt()
    }
    val inputFieldBg = when {
        isPhoto -> 0x3018181B
        isPixelNature -> 0xA8FFFFFF.toInt()
        else -> palette.glassSurfaceInner.toPureArgb()
    }
    val amberInt = palette.amber.toPureArgb()
    val emeraldInt = palette.emerald.toPureArgb()
    val roseInt = palette.rose.toPureArgb()
    val accentInt = palette.accent.toPureArgb()
    val primaryInt = palette.primary.toPureArgb()

    return BubbleThemeColors(
        themeKey = "${preset.id}|$useCustomWallpaper|$wallpaperAvgColor",
        isLight = isLight,
        isCustomWallpaper = isPhoto,
        isPixelNature = isPixelNature,
        collapsedOrb = resolveCollapsedOrbStyle(preset = preset, useCustomWallpaper = isPhoto),
        wallpaperAvgColor = wallpaperAvgColor,
        cardBg = cardBg,
        cardStroke = palette.glassBorder.toPureArgb(),
        innerCardBg = innerBg,
        innerCardStroke = palette.glassBorderSubtle.toPureArgb(),
        inputContainerBg = inputContainerBg,
        inputFieldBg = inputFieldBg,
        inputFieldStroke = palette.glassBorderSubtle.toPureArgb(),
        dialogBackdrop = if (isLight) 0x6609090B else 0x8C000000.toInt(),
        dialogBg = palette.surface.toPureArgb(),
        dialogStroke = palette.glassBorder.toPureArgb(),
        toolbarBg = palette.surface.toPureArgb(),
        toolbarStroke = palette.glassBorderHighlight.toPureArgb(),
        toolbarDivider = palette.glassBorderSubtle.toPureArgb(),
        textPrimary = palette.textPrimary.toPureArgb(),
        textSecondary = palette.textSecondary.toPureArgb(),
        textMuted = palette.textMuted.toPureArgb(),
        onPrimary = palette.onPrimary.toPureArgb(),
        primary = primaryInt,
        accent = accentInt,
        emerald = emeraldInt,
        rose = roseInt,
        amber = amberInt,
        selectionHighlight = withAlphaInt(palette.accent, 0.30f),
        sessionSelectedBg = primaryInt,
        sessionSelectedStroke = if (isLight) primaryInt else palette.glassBorderHighlight.toPureArgb(),
        sessionSelectedText = palette.onPrimary.toPureArgb(),
        sessionIdleBg = if (isPhoto) 0x3318181B else palette.surfaceVariant.toPureArgb(),
        sessionIdleStroke = palette.glassBorderSubtle.toPureArgb(),
        sessionIdleText = palette.textSecondary.toPureArgb(),
        thinkingSelectedBg = withAlphaInt(palette.primary, if (isLight) 0.12f else 0.22f),
        thinkingSelectedStroke = primaryInt,
        thinkingSelectedText = primaryInt,
        thinkingIdleBg = innerBg,
        thinkingIdleStroke = palette.glassBorderSubtle.toPureArgb(),
        thinkingIdleText = palette.textMuted.toPureArgb(),
        deferActiveBg = withAlphaInt(palette.amber, if (isLight) 0.16f else 0.22f),
        deferActiveStroke = amberInt,
        deferActiveText = if (isLight) 0xFF92400E.toInt() else amberInt,
        stopBtnBg = withAlphaInt(palette.rose, if (isLight) 0.12f else 0.18f),
        stopBtnStroke = roseInt,
        stopBtnText = roseInt,
        sendIdleBg = innerBg,
        sendIdleStroke = palette.glassBorderSubtle.toPureArgb(),
        sendIdleText = palette.textMuted.toPureArgb(),
        queuedHintBg = withAlphaInt(palette.amber, if (isLight) 0.12f else 0.18f),
        queuedHintStroke = withAlphaInt(palette.amber, 0.45f),
        taskRowBg = when {
            isPhoto -> 0x2918181B
            isPixelNature -> 0x82FFFFFF.toInt()
            isLight -> palette.glassSurfaceInner.toPureArgb()
            else -> palette.glassSurfaceInner.toPureArgb()
        },
        taskRowCancelledBg = withAlphaInt(palette.surfaceVariant, if (isLight) 0.65f else 0.40f),
        taskRowStrokeNormal = palette.cardBorder.toPureArgb(),
        taskRowStrokePinned = amberInt,
        taskRowStrokePlanned = withAlphaInt(palette.amber, 0.45f),
        taskRowStrokeCancelled = withAlphaInt(palette.rose, 0.35f),
        pinPillBg = withAlphaInt(palette.amber, if (isLight) 0.14f else 0.18f),
        pinPillText = if (isLight) 0xFF92400E.toInt() else amberInt,
        deadlinePlannedBg = withAlphaInt(palette.amber, if (isLight) 0.14f else 0.18f),
        deadlinePlannedStroke = withAlphaInt(palette.amber, 0.42f),
        deadlinePlannedText = if (isLight) 0xFF92400E.toInt() else 0xFFFDE68A.toInt(),
        deadlineUrgentBg = withAlphaInt(palette.rose, if (isLight) 0.12f else 0.18f),
        deadlineUrgentStroke = withAlphaInt(palette.rose, 0.42f),
        deadlineUrgentText = if (isLight) 0xFF991B1B.toInt() else 0xFFFCA5A5.toInt(),
        sourcePillBg = if (isLight) palette.surfaceVariant.toPureArgb() else innerBg,
        sourcePillStroke = palette.glassBorderSubtle.toPureArgb(),
        sourcePillText = palette.textSecondary.toPureArgb(),
        alarmActiveBg = withAlphaInt(palette.emerald, if (isLight) 0.14f else 0.20f),
        alarmActiveStroke = withAlphaInt(palette.emerald, 0.55f),
        alarmActiveText = emeraldInt,
        alarmIdleBg = withAlphaInt(palette.accent, if (isLight) 0.10f else 0.16f),
        alarmIdleStroke = withAlphaInt(palette.accent, 0.42f),
        alarmIdleText = accentInt,
        cancelledPillBg = withAlphaInt(palette.rose, 0.14f),
        cancelledPillStroke = withAlphaInt(palette.rose, 0.35f),
        dragPillOutsideBg = 0xE60284C7.toInt(),
        dragPillOutsideStroke = 0x9938BDF8.toInt(),
        dragPillInsideBg = withAlphaInt(palette.surface, 0.94f),
        dragPillInsideStroke = palette.glassBorder.toPureArgb()
    )
}

fun resolveBubbleThemeColors(context: Context): BubbleThemeColors {
    val prefs = UserPreferences.getInstance(context)
    return resolveBubbleThemeColors(
        preset = prefs.getSelectedTheme(),
        useCustomWallpaper = prefs.isUsingCustomWallpaper(),
        wallpaperAvgColor = prefs.getWallpaperAvgColor()
    )
}

package com.csorca.orcaaitu.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun AituTheme(
    preset: AppThemePreset = AppThemePreset.OBSIDIAN,
    useCustomWallpaper: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = resolveAituPalette(preset = preset, useCustomWallpaper = useCustomWallpaper)
    val isPixelNature = !useCustomWallpaper && preset == AppThemePreset.PIXEL_NATURE
    val colorScheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accent,
            onSecondary = palette.onPrimary,
            tertiary = palette.emerald,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            outlineVariant = palette.glassBorderSubtle,
            error = palette.rose
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accent,
            onSecondary = palette.onPrimary,
            tertiary = palette.emerald,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            outlineVariant = palette.glassBorderSubtle,
            error = palette.rose
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            try {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    window.statusBarColor = palette.background.toArgb()
                    window.navigationBarColor = palette.dockBackground.toArgb()
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = palette.isLight
                    controller.isAppearanceLightNavigationBars = palette.isLight
                }
            } catch (_: Throwable) {
                // Ignore window insets styling exceptions on custom ROMs
            }
        }
    }

    CompositionLocalProvider(LocalAituColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isPixelNature) PixelNatureTypography else Typography,
            content = content
        )
    }
}

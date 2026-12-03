package com.csorca.orcaaitu.ui.theme

import androidx.compose.ui.graphics.Color
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeAndColorTest {

    @Test
    fun `fromId resolves all built-in presets case-insensitively and falls back to obsidian`() {
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromId("obsidian"))
        assertEquals(AppThemePreset.SWISS_PAPER, AppThemePreset.fromId("SWISS_PAPER"))
        assertEquals(AppThemePreset.SAKURA_BLUSH, AppThemePreset.fromId("sakura_blush"))
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromId("unknown_theme"))
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromId(null))
    }

    @Test
    fun `resolveAituPalette configures distinct visual traits per preset`() {
        val obsidian = resolveAituPalette(AppThemePreset.OBSIDIAN, useCustomWallpaper = false)
        assertFalse(obsidian.isLight)
        assertFalse(obsidian.isCustomWallpaper)
        assertTrue(obsidian.useSliderSettingsIcon)
        assertTrue(obsidian.iconSharpCorners)
        assertFalse(obsidian.useSerifHeaders)

        val swiss = resolveAituPalette(AppThemePreset.SWISS_PAPER, useCustomWallpaper = false)
        assertTrue(swiss.isLight)
        assertFalse(swiss.useSliderSettingsIcon)
        assertTrue(swiss.useSerifHeaders)
        assertNotEquals(swiss.dockIconActive, swiss.dockIconMuted)

        val sakura = resolveAituPalette(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = false)
        assertTrue(sakura.isLight)
        assertTrue(sakura.useSliderSettingsIcon)
        assertFalse(sakura.useSerifHeaders)
        assertEquals(Color(0xFFFDF2F6), sakura.background)
    }

    @Test
    fun `resolveAituPalette enables liquid glass dark smoked surfaces when custom wallpaper is active`() {
        val customFromSakura = resolveAituPalette(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = true)
        assertTrue(customFromSakura.isCustomWallpaper)
        assertFalse(customFromSakura.isLight)
        assertEquals(AppThemePreset.SAKURA_BLUSH, customFromSakura.preset)
        assertFalse(customFromSakura.useSliderSettingsIcon)
    }

    @Test
    fun `computeAverageArgb handles empty and transparent inputs safely`() {
        val fallback = 0xFF64748B.toInt()
        assertEquals(fallback, WallpaperColorExtractor.computeAverageArgb(intArrayOf()))
        assertEquals(fallback, WallpaperColorExtractor.computeAverageArgb(intArrayOf(0x00FF0000, 0x10FFFFFF)))
    }

    @Test
    fun `computeAverageArgb computes arithmetic mean across opaque pixels and skips transparent ones`() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val transparentGreen = 0x0500FF00
        val avg = WallpaperColorExtractor.computeAverageArgb(intArrayOf(red, blue, transparentGreen))

        // Mean of (255,0,0) and (0,0,255) = (127, 0, 127)
        assertEquals(0xFF, (avg ushr 24) and 0xFF)
        assertEquals(127, (avg ushr 16) and 0xFF)
        assertEquals(0, (avg ushr 8) and 0xFF)
        assertEquals(127, avg and 0xFF)
    }
}

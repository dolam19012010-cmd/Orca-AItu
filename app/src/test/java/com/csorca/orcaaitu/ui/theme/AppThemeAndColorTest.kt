package com.csorca.orcaaitu.ui.theme

import androidx.compose.ui.graphics.Color
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import com.csorca.orcaaitu.ui.wallpaper.WallpaperMode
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
        assertEquals(AppThemePreset.PIXEL_NATURE, AppThemePreset.fromId("pixel_nature"))
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromId("unknown_theme"))
        assertEquals(AppThemePreset.OBSIDIAN, AppThemePreset.fromId(null))
    }

    @Test
    fun `resolveAituPalette configures monochrome white-black swiss preset without crimson or serif`() {
        val obsidian = resolveAituPalette(AppThemePreset.OBSIDIAN, useCustomWallpaper = false)
        assertFalse(obsidian.isLight)
        assertFalse(obsidian.isCustomWallpaper)
        assertTrue(obsidian.useSliderSettingsIcon)
        assertTrue(obsidian.iconSharpCorners)
        assertFalse(obsidian.useSerifHeaders)

        val monoWhite = resolveAituPalette(AppThemePreset.SWISS_PAPER, useCustomWallpaper = false)
        assertTrue(monoWhite.isLight)
        assertTrue(monoWhite.useSliderSettingsIcon)
        assertFalse(monoWhite.useSerifHeaders)
        assertEquals(Color(0xFF18181B), monoWhite.primary)
        assertEquals(Color(0xFF18181B), monoWhite.accent)
        assertNotEquals(Color(0xFFE11D48), monoWhite.primary)
        assertNotEquals(monoWhite.dockIconActive, monoWhite.dockIconMuted)

        val sakura = resolveAituPalette(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = false)
        assertTrue(sakura.isLight)
        assertTrue(sakura.useSliderSettingsIcon)
        assertFalse(sakura.useSerifHeaders)
        assertEquals(Color(0xFFFDF2F6), sakura.background)

        val pixel = resolveAituPalette(AppThemePreset.PIXEL_NATURE, useCustomWallpaper = false)
        assertTrue(pixel.isLight)
        assertFalse(pixel.isCustomWallpaper)
        assertTrue(pixel.iconSharpCorners)
        assertTrue(pixel.glassSurfaceCard.alpha in 0.40f..0.55f)
        assertEquals(Color(0xFF0284C7), pixel.primary)
        assertEquals(Color(0xFF0F172A), pixel.textPrimary)
        assertEquals(Color.Transparent, pixel.dockBackground)
    }

    @Test
    fun `resolveAituPalette restores translucent liquid glass alphas when custom wallpaper is active`() {
        val custom = resolveAituPalette(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = true)
        assertTrue(custom.isCustomWallpaper)
        assertFalse(custom.isLight)
        assertEquals(AppThemePreset.SAKURA_BLUSH, custom.preset)
        assertFalse(custom.useSliderSettingsIcon)
        assertTrue("Expected translucent glassSurface alpha <= 0.25f", custom.glassSurface.alpha <= 0.25f)
        assertTrue("Expected translucent glassSurfaceCard alpha <= 0.25f", custom.glassSurfaceCard.alpha <= 0.25f)
        assertTrue("Expected translucent glassSurfaceInner alpha <= 0.25f", custom.glassSurfaceInner.alpha <= 0.25f)
        assertTrue("Expected translucent dockBackground alpha <= 0.35f", custom.dockBackground.alpha <= 0.35f)
    }

    @Test
    fun `computeAdaptiveScrimAlphas keeps dark photos clear and scales up scrim on bright photos`() {
        val (darkTop, darkBottom) = WallpaperColorExtractor.computeAdaptiveScrimAlphas(0xFF111827.toInt(), WallpaperMode.CLEAR)
        val (whiteTop, whiteBottom) = WallpaperColorExtractor.computeAdaptiveScrimAlphas(0xFFFFFFFF.toInt(), WallpaperMode.CLEAR)
        assertTrue("Dark photo clear scrim should be light ($darkTop)", darkTop <= 0.17f)
        assertTrue("Dark photo clear bottom scrim should be light ($darkBottom)", darkBottom <= 0.25f)
        assertTrue("White photo scrim should be stronger than dark photo", whiteTop > darkTop + 0.10f)
        assertTrue("White photo bottom scrim should stay under 0.50f", whiteBottom < 0.50f)

        val (blurTop, blurBottom) = WallpaperColorExtractor.computeAdaptiveScrimAlphas(0xFF1E293B.toInt(), WallpaperMode.BLURRED)
        assertTrue(blurTop >= darkTop)
        assertTrue(blurBottom >= darkBottom)
    }

    @Test
    fun `resolveBubbleThemeColors maps high-contrast colors across dark, light, and custom wallpaper modes`() {
        val obsidian = resolveBubbleThemeColors(AppThemePreset.OBSIDIAN, useCustomWallpaper = false)
        assertFalse(obsidian.isLight)
        assertNotEquals(obsidian.textPrimary, obsidian.cardBg)

        val monoWhite = resolveBubbleThemeColors(AppThemePreset.SWISS_PAPER, useCustomWallpaper = false)
        assertTrue(monoWhite.isLight)
        assertEquals(0xFFFFFFFF.toInt(), monoWhite.cardBg)
        assertEquals(0xFF09090B.toInt(), monoWhite.textPrimary)
        assertEquals(0xFF18181B.toInt(), monoWhite.primary)

        val sakura = resolveBubbleThemeColors(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = false)
        assertTrue(sakura.isLight)
        assertEquals(0xFF27131D.toInt(), sakura.textPrimary)

        val glass = resolveBubbleThemeColors(AppThemePreset.OBSIDIAN, useCustomWallpaper = true, wallpaperAvgColor = 0xFF223344.toInt())
        assertTrue(glass.isCustomWallpaper)
        assertFalse(glass.isPixelNature)
        assertFalse(glass.isLight)
        assertEquals(0xFFFFFFFF.toInt(), glass.textPrimary)

        val pixelBubble = resolveBubbleThemeColors(AppThemePreset.PIXEL_NATURE, useCustomWallpaper = false)
        assertTrue(pixelBubble.isPixelNature)
        assertFalse(pixelBubble.isCustomWallpaper)
        assertTrue(pixelBubble.isLight)
        assertEquals(0xFF0F172A.toInt(), pixelBubble.textPrimary)
        assertEquals(0xFF0284C7.toInt(), pixelBubble.primary)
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

        assertEquals(0xFF, (avg ushr 24) and 0xFF)
        assertEquals(127, (avg ushr 16) and 0xFF)
        assertEquals(0, (avg ushr 8) and 0xFF)
        assertEquals(127, avg and 0xFF)
    }

    @Test
    fun `resolveCollapsedOrbStyle applies S3 for swiss paper, K1 for sakura, and keeps default orb for obsidian and custom wallpaper`() {
        val obsidianOrb = resolveBubbleThemeColors(AppThemePreset.OBSIDIAN, useCustomWallpaper = false).collapsedOrb
        assertEquals(listOf(0xFF27272A.toInt(), 0xFF09090B.toInt()), obsidianOrb.gradientColors)
        assertEquals(0xFFFFFFFF.toInt(), obsidianOrb.borderColor)
        assertEquals(null, obsidianOrb.logoTintColor)
        assertFalse(obsidianOrb.hasSpecularArc)
        assertFalse(obsidianOrb.radialCenterOffset)

        val swissS3 = resolveBubbleThemeColors(AppThemePreset.SWISS_PAPER, useCustomWallpaper = false).collapsedOrb
        assertEquals(listOf(0xFFFFFFFF.toInt(), 0xFFF4F4F5.toInt(), 0xFFE4E4E7.toInt()), swissS3.gradientColors)
        assertEquals(0xFF18181B.toInt(), swissS3.borderColor)
        assertEquals(0xFF09090B.toInt(), swissS3.logoTintColor)
        assertTrue(swissS3.hasSpecularArc)
        assertTrue(swissS3.radialCenterOffset)

        val sakuraK1 = resolveBubbleThemeColors(AppThemePreset.SAKURA_BLUSH, useCustomWallpaper = false).collapsedOrb
        assertEquals(listOf(0xFFFFFFFF.toInt(), 0xFFFDF2F8.toInt(), 0xFFFCE7F3.toInt()), sakuraK1.gradientColors)
        assertEquals(0xFFEC4899.toInt(), sakuraK1.borderColor)
        assertEquals(0xFF9D174D.toInt(), sakuraK1.logoTintColor)
        assertTrue(sakuraK1.hasSpecularArc)
        assertTrue(sakuraK1.radialCenterOffset)

        val pixelOrb = resolveBubbleThemeColors(AppThemePreset.PIXEL_NATURE, useCustomWallpaper = false).collapsedOrb
        assertEquals(listOf(0xFF38BDF8.toInt(), 0xFF0284C7.toInt()), pixelOrb.gradientColors)
        assertEquals(0xFF0B1120.toInt(), pixelOrb.logoTintColor)
        assertEquals(50, pixelOrb.containerSizeDp)
        assertEquals(23, pixelOrb.logoSizeDp)
        assertTrue(pixelOrb.usePixelMeadowArt)
        assertTrue(pixelOrb.usePixelPoppyUnreadBadge)
        assertFalse(pixelOrb.hasSpecularArc)

        // Custom Liquid Glass wallpaper keeps the default black-white orb regardless of underlying preset
        AppThemePreset.entries.forEach { preset ->
            val customOrb = resolveBubbleThemeColors(preset, useCustomWallpaper = true).collapsedOrb
            assertEquals("Custom wallpaper on $preset should keep default orb", obsidianOrb, customOrb)
            assertEquals(44, customOrb.containerSizeDp)
            assertFalse(customOrb.usePixelMeadowArt)
            assertFalse(customOrb.usePixelPoppyUnreadBadge)
        }
    }

    @Test
    fun `pixelMeadowOrbArt generates 64x64 Q4-B meadow orb and 16x16 scarlet poppy badge with transparent margins`() {
        val orb = PixelMeadowOrbArt.buildMeadowOrbPixels()
        assertEquals(64 * 64, orb.size)
        // Outer corners stay transparent so overhanging foliage/wood keep a natural silhouette
        assertEquals(0, orb[0])
        assertEquals(0, orb[63])
        assertEquals(0, orb[63 * 64])
        assertEquals(0, orb[63 * 64 + 63])
        // Center contains meadow/water sky pixels and overhanging top-left canopy / bottom-right oak branch
        assertTrue(orb.any { it == 0xFF4ADE80.toInt() || it == 0xFFBEF264.toInt() })
        assertTrue(orb.any { it == 0xFF3E2718.toInt() || it == 0xFF966A47.toInt() })

        val poppy = PixelMeadowOrbArt.buildPixelPoppyBadgePixels()
        assertEquals(16 * 16, poppy.size)
        assertEquals(0, poppy[0])
        assertEquals(0, poppy[15])
        assertTrue(poppy.any { it == 0xFFEF4444.toInt() || it == 0xFFDC2626.toInt() })
        assertTrue(poppy.any { it == 0xFFFDE047.toInt() })
        assertTrue(poppy.any { it == 0xF0FFFFFF.toInt() })
    }
}

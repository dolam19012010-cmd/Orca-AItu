package com.csorca.orcaaitu.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDissolveEngineTest {

    @Test
    fun `generateDustParticles is deterministic and honors requested count`() {
        val a = TaskDissolveEngine.generateDustParticles(seed = 42, count = 56, kind = TaskDissolveKind.DUST_COMPLETE)
        val b = TaskDissolveEngine.generateDustParticles(seed = 42, count = 56, kind = TaskDissolveKind.DUST_COMPLETE)

        assertEquals(56, a.size)
        assertEquals(a, b)
        assertTrue(a.all { it.nx in 0.03f..0.97f && it.ny in 0.08f..0.92f && it.delay in 0f..0.48f })
    }

    @Test
    fun `sampleCardContentAlpha fades smoothly from 1 to 0 over first half of progress`() {
        assertEquals(1f, TaskDissolveEngine.sampleCardContentAlpha(0f), 1e-4f)
        assertEquals(0.5f, TaskDissolveEngine.sampleCardContentAlpha(0.25f), 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleCardContentAlpha(0.5f), 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleCardContentAlpha(1f), 1e-4f)
    }

    @Test
    fun `sampleParticle floats upward on complete and crumbles downward on cancel`() {
        val completeParticles = TaskDissolveEngine.generateDustParticles(seed = 99, count = 24, kind = TaskDissolveKind.DUST_COMPLETE)
        val cancelParticles = TaskDissolveEngine.generateDustParticles(seed = 99, count = 24, kind = TaskDissolveKind.DUST_CANCEL)

        val delayedComplete = completeParticles.first { it.delay > 0.05f }
        assertEquals(0f, TaskDissolveEngine.sampleParticle(delayedComplete, 0f).alpha, 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleParticle(delayedComplete, 1f).alpha, 1e-4f)

        val completeMid = completeParticles.map { TaskDissolveEngine.sampleParticle(it, 0.65f) }
        assertTrue("Expected positive particle alpha mid-flight", completeMid.any { it.alpha > 0.2f })
        assertTrue(
            "Complete dust motes should float upward overall",
            completeMid.zip(completeParticles).all { (sampled, base) ->
                sampled.alpha <= 0.01f || sampled.yNorm < base.ny
            }
        )

        val cancelMid = cancelParticles.map { TaskDissolveEngine.sampleParticle(it, 0.65f) }
        assertTrue(
            "Cancel dust motes should crumble downward overall",
            cancelMid.zip(cancelParticles).all { (sampled, base) ->
                sampled.alpha <= 0.01f || sampled.yNorm > base.ny
            }
        )
    }

    @Test
    fun `isCompleteKind treats DUST_COMPLETE and PIXEL_SMOKE as completion`() {
        assertTrue(TaskDissolveKind.DUST_COMPLETE.isCompleteKind)
        assertTrue(TaskDissolveKind.PIXEL_SMOKE.isCompleteKind)
        assertFalse(TaskDissolveKind.DUST_CANCEL.isCompleteKind)
        assertFalse(TaskDissolveKind.PIXEL_BURN.isCompleteKind)
    }

    @Test
    fun `PixelVfxParticleEngine varies formations uniquely per seed and exits screen edges completely`() {
        val seedA = PixelVfxParticleEngine.uniqueRuntimeSeed(123, 1_000_000L)
        val seedB = PixelVfxParticleEngine.uniqueRuntimeSeed(123, 2_000_000L)
        assertNotEquals(seedA, seedB)

        val smokeA = PixelVfxParticleEngine.generateBurstPlan(TaskDissolveKind.PIXEL_SMOKE, seedA)
        val smokeB = PixelVfxParticleEngine.generateBurstPlan(TaskDissolveKind.PIXEL_SMOKE, seedB)
        assertTrue(smokeA.smokePuffs.size >= 15)
        assertNotEquals(smokeA.smokePuffs, smokeB.smokePuffs)

        val screenH = 2400f
        val density = 3f
        val cardMidScreen = Rect(40f, 1100f, 1040f, 1320f)
        val activeSmoke = ActivePixelVfxBurst(cardMidScreen, smokeA)
        activeSmoke.elapsedSec = 0.45f
        assertFalse("Smoke clouds must keep floating upward past top of screen", activeSmoke.isFinished(screenH, density))
        activeSmoke.elapsedSec = 3.2f
        assertTrue("Smoke clouds must finish after clearing top screen edge", activeSmoke.isFinished(screenH, density))

        val burnA = PixelVfxParticleEngine.generateBurstPlan(TaskDissolveKind.PIXEL_BURN, seedA)
        val burnB = PixelVfxParticleEngine.generateBurstPlan(TaskDissolveKind.PIXEL_BURN, seedB)
        assertTrue(burnA.burnPockets.size in 4..6)
        assertTrue(burnA.burnAshFlakes.size >= 56)
        assertNotEquals(burnA.burnAshFlakes, burnB.burnAshFlakes)

        val activeBurn = ActivePixelVfxBurst(cardMidScreen, burnA)
        activeBurn.elapsedSec = 0.65f
        assertFalse("Burn ash flakes must continue falling past bottom edge", activeBurn.isFinished(screenH, density))
        activeBurn.elapsedSec = 3.5f
        assertTrue("Burn ash flakes must finish after clearing bottom screen edge", activeBurn.isFinished(screenH, density))
    }

    @Test
    fun `pixelPanelFrame geometry helpers guard degenerate sizes and map 4 corners cleanly`() {
        assertEquals(2f, computePixelPanelStepPx(0.5f), 1e-4f)
        assertEquals(6f, computePixelPanelStepPx(3.0f), 1e-4f)

        val zeroCorners = resolvePixelPanelCornerArcDists(0f, 0f, 24f)
        assertTrue(zeroCorners.all { it == 0f })

        val w = 360f
        val h = 180f
        val r = 32f
        val corners = resolvePixelPanelCornerArcDists(w, h, r)
        assertEquals(4, corners.size)
        val samples = corners.map { d -> roundedRectBorderPoint(w, h, r, d) }
        assertTrue(samples.all { s -> !s.x.isNaN() && !s.y.isNaN() && s.x in 0f..w && s.y in 0f..h })
        // TL, TR, BR, BL quadrant ordering
        assertTrue("Top-left corner must be in upper-left quadrant", samples[0].x < w * 0.5f && samples[0].y < h * 0.5f)
        assertTrue("Top-right corner must be in upper-right quadrant", samples[1].x > w * 0.5f && samples[1].y < h * 0.5f)
        assertTrue("Bottom-right corner must be in lower-right quadrant", samples[2].x > w * 0.5f && samples[2].y > h * 0.5f)
        assertTrue("Bottom-left corner must be in lower-left quadrant", samples[3].x < w * 0.5f && samples[3].y > h * 0.5f)
    }
}

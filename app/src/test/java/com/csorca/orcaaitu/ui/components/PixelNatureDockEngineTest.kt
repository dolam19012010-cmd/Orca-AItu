package com.csorca.orcaaitu.ui.components

import com.csorca.orcaaitu.domain.alarm.ParsedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.math.abs

class PixelNatureDockEngineTest {

    @Test
    fun `far tab switch triggers LEAPING once then enforces FAST_SWIM during cooldown`() {
        val engine = PixelNatureDockEngine(initialTab = 0)
        assertEquals(OrcaSwimState.SWIMMING, engine.orcaState)

        // First far jump (0 -> 2) triggers LEAPING
        engine.onTargetTabChanged(newTab = 2, random01 = 0.5f)
        assertEquals(OrcaSwimState.LEAPING, engine.orcaState)

        // Step until splashdown
        var safety = 0
        while (engine.orcaState == OrcaSwimState.LEAPING && safety < 240) {
            engine.step(dtSec = 1f / 60f)
            safety++
        }
        assertEquals(OrcaSwimState.SWIMMING, engine.orcaState)
        assertTrue("Splashdown must engage leap cooldown", engine.leapCooldownSec > 1.0f)

        // Immediate far jump (2 -> 0) during cooldown must use FAST_SWIM instead of leap spam
        engine.onTargetTabChanged(newTab = 0, random01 = 0.01f)
        assertEquals(OrcaSwimState.FAST_SWIM, engine.orcaState)
    }

    @Test
    fun `mid-air redirect uses coupled ODE to splash down accurately on target pond`() {
        val engine = PixelNatureDockEngine(initialTab = 0)
        engine.onTargetTabChanged(newTab = 2, random01 = 0.5f)
        assertEquals(OrcaSwimState.LEAPING, engine.orcaState)

        // Step partway into the leap, then redirect mid-air to center pond (tab 1)
        repeat(18) { engine.step(dtSec = 1f / 60f) }
        assertTrue("Orca should be airborne before redirect", engine.orcaYUnits < 0f)
        engine.onTargetTabChanged(newTab = 1, random01 = 0.5f)
        assertTrue(engine.redirectedMidAir)

        var ticks = 0
        while (engine.orcaState == OrcaSwimState.LEAPING && ticks < 240) {
            engine.step(dtSec = 1f / 60f)
            ticks++
        }
        assertEquals(OrcaSwimState.SWIMMING, engine.orcaState)
        assertTrue(
            "Splashdown X (${engine.orcaXTab}) must track moving waterHead (${engine.waterHead})",
            abs(engine.orcaXTab - engine.waterHead) < 0.25f
        )
    }

    @Test
    fun `short adjacent switch only hops below probability threshold and bankScale turns smoothly`() {
        val engine = PixelNatureDockEngine(initialTab = 0)
        engine.onTargetTabChanged(newTab = 1, random01 = 0.80f)
        assertEquals(OrcaSwimState.SWIMMING, engine.orcaState)

        val engineHop = PixelNatureDockEngine(initialTab = 0)
        engineHop.onTargetTabChanged(newTab = 1, random01 = 0.04f)
        assertEquals(OrcaSwimState.LEAPING, engineHop.orcaState)

        // Turning left updates facing immediately while bankScale interpolates smoothly
        engine.onTargetTabChanged(newTab = 2, random01 = 0.80f)
        repeat(15) { engine.step(1f / 60f) }
        engine.onTargetTabChanged(newTab = 0, random01 = 0.80f)
        engine.step(1f / 60f)
        assertTrue("3D bankScale roll must not teleport across -1..1 in a single 16ms frame", abs(engine.orcaBankScale) > 0.1f)
    }

    @Test
    fun `roundedRectBorderPoint stays strictly on card bounds and handles degenerate sizes`() {
        val zeroPt = roundedRectBorderPoint(0f, 0f, 10f, 5f)
        assertFalse(zeroPt.x.isNaN() || zeroPt.y.isNaN())

        val w = 320f
        val h = 96f
        val r = 20f
        for (step in -50..900 step 17) {
            val pt = roundedRectBorderPoint(w, h, r, step.toFloat())
            assertFalse(pt.x.isNaN() || pt.y.isNaN() || pt.nx.isNaN() || pt.ny.isNaN())
            assertTrue("x=${pt.x} out of [0, $w]", pt.x in -0.01f..(w + 0.01f))
            assertTrue("y=${pt.y} out of [0, $h]", pt.y in -0.01f..(h + 0.01f))
        }
    }

    @Test
    fun `resolvePixelTaskVisualState distinguishes all four task ecosystems`() {
        val futureDt = ParsedDateTime(Calendar.getInstance(), isFarFuture = true, dateLabel = "Tuần sau", timeLabel = "09:00")
        val nearDt = ParsedDateTime(Calendar.getInstance(), isFarFuture = false, dateLabel = "Hôm nay", timeLabel = "13:15")

        assertEquals(
            PixelTaskVisualState.CANCELLED,
            resolvePixelTaskVisualState(isCompleted = true, isCancelled = true, isToDoSection = true, isPinned = true, parsedDeadline = nearDt)
        )
        assertEquals(
            PixelTaskVisualState.COMPLETED,
            resolvePixelTaskVisualState(isCompleted = true, isCancelled = false, isToDoSection = true, isPinned = false, parsedDeadline = nearDt)
        )
        assertEquals(
            PixelTaskVisualState.IMMINENT,
            resolvePixelTaskVisualState(isCompleted = false, isCancelled = false, isToDoSection = true, isPinned = false, parsedDeadline = null)
        )
        assertEquals(
            PixelTaskVisualState.IMMINENT,
            resolvePixelTaskVisualState(isCompleted = false, isCancelled = false, isToDoSection = false, isPinned = false, parsedDeadline = nearDt)
        )
        assertEquals(
            PixelTaskVisualState.UPCOMING,
            resolvePixelTaskVisualState(isCompleted = false, isCancelled = false, isToDoSection = false, isPinned = false, parsedDeadline = futureDt)
        )
    }
}

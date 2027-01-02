package com.csorca.orcaaitu.service

import android.hardware.SensorManager
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {

    @Test
    fun testMagnitudeSquaredThreshold_belowOrEqual144IsIgnored() {
        var callbackTriggered = false
        val detector = ShakeDetector { callbackTriggered = true }

        val t0 = 1_000_000_000L

        assertFalse(detector.processAcceleration(12.0f, 0f, 0f, t0))
        assertFalse(detector.processAcceleration(-12.0f, 0f, 0f, t0 + 100_000_000L))
        assertFalse(detector.processAcceleration(12.0f, 0f, 0f, t0 + 200_000_000L))
        assertFalse(callbackTriggered)

        assertFalse(detector.processAcceleration(8.0f, 8.0f, 0f, t0 + 300_000_000L))
        assertFalse(detector.processAcceleration(-8.0f, -8.0f, 0f, t0 + 400_000_000L))
        assertFalse(detector.processAcceleration(8.0f, 8.0f, 0f, t0 + 500_000_000L))
        assertFalse(callbackTriggered)
    }

    @Test
    fun testMagnitudeSquaredThreshold_above144TriggersCadence() {
        var callbackTriggered = false
        val detector = ShakeDetector { callbackTriggered = true }

        val t0 = 1_000_000_000L

        assertFalse(detector.processAcceleration(12.01f, 0f, 0f, t0))
        assertFalse(detector.processAcceleration(-12.01f, 0f, 0f, t0 + 150_000_000L))
        val triggered = detector.processAcceleration(12.01f, 0f, 0f, t0 + 300_000_000L)

        assertTrue("Should trigger shake when magSq > 144.0f on all 3 alternating reversals", triggered)
        assertTrue("Callback should be invoked", callbackTriggered)
    }

    @Test
    fun testThreeAlternatingPulsesWithin750ms_triggersShake() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val baseTime = 10_000_000_000L

        val p1 = detector.processAcceleration(14.0f, 0f, 0f, baseTime)
        assertFalse("Pulse 1 (reversal 1) should not trigger shake yet", p1)
        assertEquals(0, shakeCount)

        val p2 = detector.processAcceleration(-14.0f, 0f, 0f, baseTime + 150_000_000L)
        assertFalse("Pulse 2 (reversal 2) should not trigger shake yet", p2)
        assertEquals(0, shakeCount)

        val p3 = detector.processAcceleration(14.0f, 0f, 0f, baseTime + 300_000_000L)
        assertTrue("Pulse 3 (reversal 3) should trigger shake", p3)
        assertEquals(1, shakeCount)
    }

    @Test
    fun testNonAlternatingPulses_doNotTriggerShake() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val baseTime = 10_000_000_000L

        detector.processAcceleration(14.0f, 0f, 0f, baseTime)
        detector.processAcceleration(14.0f, 0f, 0f, baseTime + 150_000_000L)
        val triggered = detector.processAcceleration(14.0f, 0f, 0f, baseTime + 300_000_000L)

        assertFalse("Same direction acceleration pulses must not trigger shake", triggered)
        assertEquals(0, shakeCount)
    }

    @Test
    fun testCadenceInterval_tooFastBelow70ms_isDiscarded() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val baseTime = 10_000_000_000L

        detector.processAcceleration(15.0f, 0f, 0f, baseTime)

        val p2 = detector.processAcceleration(-15.0f, 0f, 0f, baseTime + 40_000_000L)
        assertFalse("High frequency vibration (< 70ms) should be discarded", p2)

        val p3 = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 120_000_000L)
        assertFalse(p3)
        assertEquals(0, shakeCount)
    }

    @Test
    fun testCadenceInterval_tooSlowAbove420ms_resetsCadence() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val baseTime = 10_000_000_000L

        detector.processAcceleration(15.0f, 0f, 0f, baseTime)

        detector.processAcceleration(-15.0f, 0f, 0f, baseTime + 500_000_000L)

        val p3 = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 1_000_000_000L)

        assertFalse("Slow intervals (> 420ms) must reset cadence and never trigger shake", p3)
        assertEquals(0, shakeCount)
    }

    @Test
    fun testCooldown_preventsSubsequentTriggersWithin1_2Seconds() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val baseTime = 10_000_000_000L

        detector.processAcceleration(15.0f, 0f, 0f, baseTime)
        detector.processAcceleration(-15.0f, 0f, 0f, baseTime + 100_000_000L)
        val initialTrigger = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 200_000_000L)
        assertTrue("Initial shake gesture should trigger", initialTrigger)
        assertEquals(1, shakeCount)

        val cdPulse1 = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 700_000_000L)
        val cdPulse2 = detector.processAcceleration(-15.0f, 0f, 0f, baseTime + 800_000_000L)
        val cdPulse3 = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 900_000_000L)
        assertFalse(cdPulse1)
        assertFalse(cdPulse2)
        assertFalse(cdPulse3)
        assertEquals("No second callback during cooldown", 1, shakeCount)

        val edgeCooldown = detector.processAcceleration(15.0f, 0f, 0f, baseTime + 1_350_000_000L)
        assertFalse("At 1.15s (< 1.2s) cooldown is still active", edgeCooldown)

        val afterCdTime = baseTime + 1_550_000_000L
        detector.processAcceleration(15.0f, 0f, 0f, afterCdTime)
        detector.processAcceleration(-15.0f, 0f, 0f, afterCdTime + 100_000_000L)
        val secondTrigger = detector.processAcceleration(15.0f, 0f, 0f, afterCdTime + 200_000_000L)

        assertTrue("After 1.2s cooldown expires, shake should trigger again", secondTrigger)
        assertEquals(2, shakeCount)
    }

    @Test
    fun testMultiAxisSupport_yAxisAndZAxisAlternatingShake() {
        var yShakeCount = 0
        val yDetector = ShakeDetector { yShakeCount++ }
        val t0 = 20_000_000_000L

        yDetector.processAcceleration(0f, 16.0f, 0f, t0)
        yDetector.processAcceleration(0f, -16.0f, 0f, t0 + 120_000_000L)
        val yTrigger = yDetector.processAcceleration(0f, 16.0f, 0f, t0 + 240_000_000L)
        assertTrue("Y-axis shake should trigger", yTrigger)
        assertEquals(1, yShakeCount)

        var zShakeCount = 0
        val zDetector = ShakeDetector { zShakeCount++ }
        val t1 = 30_000_000_000L

        zDetector.processAcceleration(0f, 0f, 16.0f, t1)
        zDetector.processAcceleration(0f, 0f, -16.0f, t1 + 120_000_000L)
        val zTrigger = zDetector.processAcceleration(0f, 0f, 16.0f, t1 + 240_000_000L)
        assertTrue("Z-axis shake should trigger", zTrigger)
        assertEquals(1, zShakeCount)
    }

    @Test
    fun testTimeWindowStationaryReset_resetsCadence() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }
        val t0 = 40_000_000_000L

        detector.processAcceleration(15.0f, 0f, 0f, t0)
        detector.processAcceleration(-15.0f, 0f, 0f, t0 + 150_000_000L)

        detector.processAcceleration(0f, 0f, 0f, t0 + 950_000_000L)

        val nextPulse = detector.processAcceleration(15.0f, 0f, 0f, t0 + 1_050_000_000L)
        assertFalse("Cadence should have reset after stationary interval > 750ms", nextPulse)
        assertEquals(0, shakeCount)
    }

    @Test
    fun testInitialState_notInCooldownAtEarlyTimestamps() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }

        val earlyTime = 200_000_000L
        detector.processAcceleration(14.0f, 0f, 0f, earlyTime)
        detector.processAcceleration(-14.0f, 0f, 0f, earlyTime + 100_000_000L)
        val triggered = detector.processAcceleration(14.0f, 0f, 0f, earlyTime + 200_000_000L)

        assertTrue("Should not be blocked by cooldown on initial gesture at early boot timestamps", triggered)
        assertEquals(1, shakeCount)
    }

    @Test
    fun testSamplingConfig_lockedToGame50HzWithZeroLatency() {
        assertEquals(SensorManager.SENSOR_DELAY_GAME, ShakeDetector.SAMPLING_DELAY)
        assertEquals(0, ShakeDetector.MAX_REPORT_LATENCY_US)
    }

    @Test
    fun testContinuousBriskWristShakeAt50Hz_detectsAcrossPhases() {
        val scenarios = listOf(
            3.5 to 16.0f,
            4.5 to 16.0f,
            5.0 to 18.0f,
            6.0 to 22.0f
        )
        val dtMs = 20L
        val phaseCount = 16

        for ((freqHz, amp) in scenarios) {
            for (phaseIdx in 0 until phaseCount) {
                var shakeCount = 0
                val detector = ShakeDetector { shakeCount++ }
                val phi = (phaseIdx.toDouble() / phaseCount) * 2.0 * PI
                val durationMs = ((1.5 / freqHz) * 1000.0).toLong() + dtMs
                var triggered = false
                var elapsedMs = 0L
                while (elapsedMs <= durationMs) {
                    val x = (amp * sin(2.0 * PI * freqHz * (elapsedMs / 1000.0) + phi)).toFloat()
                    if (detector.processAcceleration(x, 0f, 0f, 1_000_000_000L + elapsedMs * 1_000_000L)) {
                        triggered = true
                        break
                    }
                    elapsedMs += dtMs
                }
                assertTrue("Expected 50Hz detection for freq=$freqHz Hz phaseIdx=$phaseIdx", triggered)
                assertEquals(1, shakeCount)
            }
        }
    }

    @Test
    fun testDiagonal45DegreeOppositeSignShake_triggersVia3DDotProduct() {
        var shakeCount = 0
        val detector = ShakeDetector { shakeCount++ }
        val t0 = 50_000_000_000L

        assertFalse(detector.processAcceleration(11.0f, -10.0f, 0f, t0))
        assertFalse(detector.processAcceleration(-10.0f, 11.0f, 0f, t0 + 110_000_000L))
        val triggered = detector.processAcceleration(11.0f, -10.0f, 0f, t0 + 220_000_000L)

        assertTrue("Diagonal 45-degree shake with swapped dominant axes must trigger via 3D dot product", triggered)
        assertEquals(1, shakeCount)
    }
}

package com.csorca.orcaaitu.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingBubbleVoiceHelperTest {

    @Test
    fun testHoldThresholdConstant_isOneSecond() {
        assertEquals(
            "Hold threshold for voice recording must be exactly 1.0 second (1000ms)",
            1000L,
            FloatingBubbleVoiceHelper.HOLD_THRESHOLD_MS
        )
        assertEquals(50f, FloatingBubbleVoiceHelper.CANCEL_THRESHOLD_DP, 0.001f)
        assertEquals(450L, FloatingBubbleVoiceHelper.OUTSIDE_HOLD_ABORT_THRESHOLD_MS)
    }

    @Test
    fun testShouldCollapseOnOutsideRelease() {
        assertTrue(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = true,
                isReleaseOutside = true,
                pressDurationMs = 150L,
                isHoldAborted = false
            )
        )

        assertFalse(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = true,
                isReleaseOutside = true,
                pressDurationMs = 450L,
                isHoldAborted = false
            )
        )
        assertFalse(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = true,
                isReleaseOutside = true,
                pressDurationMs = 600L,
                isHoldAborted = false
            )
        )

        assertFalse(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = true,
                isReleaseOutside = true,
                pressDurationMs = 200L,
                isHoldAborted = true
            )
        )

        assertFalse(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = true,
                isReleaseOutside = false,
                pressDurationMs = 150L,
                isHoldAborted = false
            )
        )

        assertFalse(
            FloatingBubbleVoiceHelper.shouldCollapseOnOutsideRelease(
                downStartedOutside = false,
                isReleaseOutside = true,
                pressDurationMs = 150L,
                isHoldAborted = false
            )
        )
    }

    @Test
    fun testResolveTouchAction_whenHoldNotTriggered_withoutSlop_alwaysResolvesToTap() {
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.TAP,
            FloatingBubbleVoiceHelper.resolveTouchAction(isHoldTriggered = false, isSlideCancelled = false)
        )
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.TAP,
            FloatingBubbleVoiceHelper.resolveTouchAction(isHoldTriggered = false, isSlideCancelled = true)
        )
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.TAP,
            FloatingBubbleVoiceHelper.resolveTouchAction(isHoldTriggered = false, isSlideCancelled = false, isSlopExceeded = false)
        )
    }

    @Test
    fun testResolveTouchAction_whenHoldNotTriggered_andSlopExceeded_resolvesToIgnore() {
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.IGNORE,
            FloatingBubbleVoiceHelper.resolveTouchAction(
                isHoldTriggered = false,
                isSlideCancelled = false,
                isSlopExceeded = true
            )
        )
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.IGNORE,
            FloatingBubbleVoiceHelper.resolveTouchAction(
                isHoldTriggered = false,
                isSlideCancelled = true,
                isSlopExceeded = true
            )
        )
    }

    @Test
    fun testResolveTouchAction_whenHoldTriggeredAndNotCancelled_resolvesToCommit() {
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_COMMIT,
            FloatingBubbleVoiceHelper.resolveTouchAction(isHoldTriggered = true, isSlideCancelled = false)
        )
    }

    @Test
    fun testResolveTouchAction_whenHoldTriggeredAndCancelled_resolvesToCancel() {
        assertEquals(
            FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_CANCEL,
            FloatingBubbleVoiceHelper.resolveTouchAction(isHoldTriggered = true, isSlideCancelled = true)
        )
    }

    @Test
    fun testCalculateCancelProgress_exactCalculationsAndClamping() {
        val threshold = 100f

        assertEquals(0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 200f, threshold), 0.0001f)

        assertEquals(0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 250f, threshold), 0.0001f)

        assertEquals(0.5f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 150f, threshold), 0.0001f)

        assertEquals(1.0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 100f, threshold), 0.0001f)

        assertEquals(1.0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 50f, threshold), 0.0001f)
    }

    @Test
    fun testCalculateCancelProgress_degenerateThresholdReturnsZero() {
        assertEquals(0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 100f, 0f), 0.0001f)
        assertEquals(0f, FloatingBubbleVoiceHelper.calculateCancelProgress(200f, 100f, -50f), 0.0001f)
    }

    @Test
    fun testIsCancelThresholdExceeded_boundaryChecks() {
        val threshold = 50f
        val downX = 100f

        assertFalse(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX - 49.9f, threshold))

        assertTrue(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX - 50.0f, threshold))

        assertTrue(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX - 50.1f, threshold))

        assertFalse(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX + 20f, threshold))

        assertFalse(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX - 100f, 0f))
        assertFalse(FloatingBubbleVoiceHelper.isCancelThresholdExceeded(downX, downX - 100f, -10f))
    }

    @Test
    fun testDidCrossCancelThreshold_detectsLeadingEdgeOnly() {
        assertTrue(FloatingBubbleVoiceHelper.didCrossCancelThreshold(wasExceeded = false, isNowExceeded = true))

        assertFalse(FloatingBubbleVoiceHelper.didCrossCancelThreshold(wasExceeded = true, isNowExceeded = true))

        assertFalse(FloatingBubbleVoiceHelper.didCrossCancelThreshold(wasExceeded = true, isNowExceeded = false))

        assertFalse(FloatingBubbleVoiceHelper.didCrossCancelThreshold(wasExceeded = false, isNowExceeded = false))
    }

    @Test
    fun testDidRevertFromCancel_detectsTrailingEdgeOnly() {
        assertTrue(FloatingBubbleVoiceHelper.didRevertFromCancel(wasExceeded = true, isNowExceeded = false))

        assertFalse(FloatingBubbleVoiceHelper.didRevertFromCancel(wasExceeded = false, isNowExceeded = false))

        assertFalse(FloatingBubbleVoiceHelper.didRevertFromCancel(wasExceeded = false, isNowExceeded = true))

        assertFalse(FloatingBubbleVoiceHelper.didRevertFromCancel(wasExceeded = true, isNowExceeded = true))
    }

    @Test
    fun testCombineTranscribedText_variousCombinations() {
        assertEquals("Xin chào", FloatingBubbleVoiceHelper.combineTranscribedText("", "Xin chào"))
        assertEquals("Xin chào", FloatingBubbleVoiceHelper.combineTranscribedText("   ", "Xin chào"))

        assertEquals("Đã có", FloatingBubbleVoiceHelper.combineTranscribedText("Đã có", ""))
        assertEquals("Đã có", FloatingBubbleVoiceHelper.combineTranscribedText("Đã có", "   "))

        assertEquals(
            "Hôm nay trời đẹp tôi đi dạo",
            FloatingBubbleVoiceHelper.combineTranscribedText("Hôm nay trời đẹp", "tôi đi dạo")
        )

        assertEquals(
            "Câu lệnh kiểm tra",
            FloatingBubbleVoiceHelper.combineTranscribedText("Câu lệnh   ", "   kiểm tra   ")
        )
    }

    @Test
    fun testShouldShowThinkingChips_focusAndTextRules() {
        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = true, text = null))
        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = true, text = ""))
        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = true, text = "   "))
        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = true, text = "Tóm tắt email"))

        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = "Tóm tắt email"))
        assertTrue(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = "  Nội dung  "))

        assertFalse(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = null))
        assertFalse(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = ""))
        assertFalse(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = "   "))
        assertFalse(FloatingBubbleVoiceHelper.shouldShowThinkingChips(hasFocus = false, text = "\n\t"))
    }

    @Test
    fun testResolveBubbleDragZone_allZonesAndTieBreak() {
        assertEquals(
            FloatingBubbleVoiceHelper.BubbleDragZone.SKYDIVE,
            FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                bubbleCenterX = 540f,
                bubbleCenterY = 180f,
                dismissCenterX = 540f,
                dismissCenterY = 2100f,
                dismissThresholdPx = 180f,
                skydiveEnabled = true,
                skydiveCenterX = 540f,
                skydiveCenterY = 170f,
                skydiveThresholdPx = 180f
            )
        )

        assertEquals(
            FloatingBubbleVoiceHelper.BubbleDragZone.DISMISS,
            FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                bubbleCenterX = 540f,
                bubbleCenterY = 2080f,
                dismissCenterX = 540f,
                dismissCenterY = 2100f,
                dismissThresholdPx = 180f,
                skydiveEnabled = true,
                skydiveCenterX = 540f,
                skydiveCenterY = 170f,
                skydiveThresholdPx = 180f
            )
        )

        assertEquals(
            FloatingBubbleVoiceHelper.BubbleDragZone.NONE,
            FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                bubbleCenterX = 200f,
                bubbleCenterY = 1100f,
                dismissCenterX = 540f,
                dismissCenterY = 2100f,
                dismissThresholdPx = 180f,
                skydiveEnabled = true,
                skydiveCenterX = 540f,
                skydiveCenterY = 170f,
                skydiveThresholdPx = 180f
            )
        )

        assertEquals(
            FloatingBubbleVoiceHelper.BubbleDragZone.NONE,
            FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                bubbleCenterX = 540f,
                bubbleCenterY = 180f,
                dismissCenterX = 540f,
                dismissCenterY = 2100f,
                dismissThresholdPx = 180f,
                skydiveEnabled = false,
                skydiveCenterX = 540f,
                skydiveCenterY = 170f,
                skydiveThresholdPx = 180f
            )
        )

        assertEquals(
            FloatingBubbleVoiceHelper.BubbleDragZone.SKYDIVE,
            FloatingBubbleVoiceHelper.resolveBubbleDragZone(
                bubbleCenterX = 540f,
                bubbleCenterY = 200f,
                dismissCenterX = 540f,
                dismissCenterY = 260f,
                dismissThresholdPx = 120f,
                skydiveEnabled = true,
                skydiveCenterX = 540f,
                skydiveCenterY = 170f,
                skydiveThresholdPx = 120f
            )
        )
    }

    @Test
    fun testComputeSafePostSkydiveY_clampsBelowTopPill() {
        assertEquals(300, FloatingBubbleVoiceHelper.computeSafePostSkydiveY(initialY = 80, minSafeY = 300, maxY = 2000))
        assertEquals(650, FloatingBubbleVoiceHelper.computeSafePostSkydiveY(initialY = 650, minSafeY = 300, maxY = 2000))
        assertEquals(2000, FloatingBubbleVoiceHelper.computeSafePostSkydiveY(initialY = 2400, minSafeY = 300, maxY = 2000))
        assertEquals(300, FloatingBubbleVoiceHelper.computeSafePostSkydiveY(initialY = 100, minSafeY = 300, maxY = 200))
    }
}

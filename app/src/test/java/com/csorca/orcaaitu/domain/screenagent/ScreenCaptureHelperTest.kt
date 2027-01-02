package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenCaptureHelperTest {

    @Test
    fun computesScaledDimensionsPreservingAspectAndSkippingUpscale() {
        assertEquals(230 to 512, ScreenCaptureHelper.computeScaledDimensions(1080, 2400))
        assertEquals(288 to 640, ScreenCaptureHelper.computeScaledDimensions(1080, 2400, 640))
        assertEquals(640 to 288, ScreenCaptureHelper.computeScaledDimensions(2400, 1080, 640))
        assertEquals(320 to 480, ScreenCaptureHelper.computeScaledDimensions(320, 480, 640))
        assertEquals(1 to 1, ScreenCaptureHelper.computeScaledDimensions(0, 1080, 640))
        assertEquals(1 to 1, ScreenCaptureHelper.computeScaledDimensions(-5, -5, 640))
    }

    @Test
    fun mapsAndPadsPasswordRectWithinScaledBounds() {
        val mapped = ScreenCaptureHelper.mapRectToScaledBounds(
            rect = ScreenBounds(100, 1000, 900, 1200),
            origW = 1000,
            origH = 2000,
            scaledW = 320,
            scaledH = 640,
            padPx = 4
        )
        assertEquals(ScreenBounds(28, 316, 292, 388), mapped)

        val clamped = ScreenCaptureHelper.mapRectToScaledBounds(
            rect = ScreenBounds(0, 0, 1000, 2000),
            origW = 1000,
            origH = 2000,
            scaledW = 320,
            scaledH = 640,
            padPx = 10
        )
        assertEquals(ScreenBounds(0, 0, 320, 640), clamped)

        assertNull(
            ScreenCaptureHelper.mapRectToScaledBounds(
                rect = ScreenBounds(10, 10, 10, 20),
                origW = 1000,
                origH = 2000,
                scaledW = 320,
                scaledH = 640
            )
        )
    }

    @Test
    fun convertsNormalizedAndPixelCoordinatesSafely() {
        assertEquals(0, ScreenCaptureHelper.normalizedToPixel(0, 1080))
        assertEquals(540, ScreenCaptureHelper.normalizedToPixel(500, 1080))
        assertEquals(1079, ScreenCaptureHelper.normalizedToPixel(1000, 1080))
        assertEquals(2399, ScreenCaptureHelper.normalizedToPixel(1000, 2400))
        assertEquals(-1, ScreenCaptureHelper.normalizedToPixel(-1, 1080))
        assertEquals(-1, ScreenCaptureHelper.normalizedToPixel(1001, 1080))
        assertEquals(-1, ScreenCaptureHelper.normalizedToPixel(500, 0))

        assertEquals(0, ScreenCaptureHelper.pixelToNormalized(0, 1080))
        assertEquals(500, ScreenCaptureHelper.pixelToNormalized(540, 1080))
        assertEquals(500, ScreenCaptureHelper.pixelToNormalized(1200, 2400))
        assertEquals(1000, ScreenCaptureHelper.pixelToNormalized(1080, 1080))
        assertEquals(0, ScreenCaptureHelper.pixelToNormalized(10, 1))
    }

    @Test
    fun detectsSegmentCrossingAabbBetweenStartMidAndEnd() {
        val pwdBox = ScreenBounds(100, 660, 980, 780)
        assertEquals(true, ScreenCaptureHelper.segmentIntersectsBounds(540, 240, 540, 2159, pwdBox))
        assertEquals(true, ScreenCaptureHelper.segmentIntersectsBounds(0, 0, 1080, 1400, pwdBox))
        assertEquals(true, ScreenCaptureHelper.segmentIntersectsBounds(540, 720, 540, 720, pwdBox))
        assertEquals(false, ScreenCaptureHelper.segmentIntersectsBounds(100, 200, 900, 200, pwdBox))
        assertEquals(false, ScreenCaptureHelper.segmentIntersectsBounds(0, 0, 50, 1000, pwdBox))
    }
}

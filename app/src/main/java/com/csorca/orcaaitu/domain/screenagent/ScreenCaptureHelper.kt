package com.csorca.orcaaitu.domain.screenagent

import kotlin.math.roundToInt

object ScreenCaptureHelper {
    const val DEFAULT_MAX_LONG_EDGE = 512
    const val DEFAULT_JPEG_QUALITY = 55

    fun computeScaledDimensions(
        origW: Int,
        origH: Int,
        maxLongEdge: Int = DEFAULT_MAX_LONG_EDGE
    ): Pair<Int, Int> {
        if (origW <= 0 || origH <= 0) return 1 to 1
        val cap = maxLongEdge.coerceAtLeast(1)
        val longEdge = maxOf(origW, origH)
        if (longEdge <= cap) return origW to origH
        val scale = cap.toDouble() / longEdge.toDouble()
        val scaledW = (origW * scale).roundToInt().coerceAtLeast(1)
        val scaledH = (origH * scale).roundToInt().coerceAtLeast(1)
        return scaledW to scaledH
    }

    fun mapRectToScaledBounds(
        rect: ScreenBounds,
        origW: Int,
        origH: Int,
        scaledW: Int,
        scaledH: Int,
        padPx: Int = 4
    ): ScreenBounds? {
        if (!rect.isValid() || origW <= 0 || origH <= 0 || scaledW <= 0 || scaledH <= 0) {
            return null
        }
        val sx = scaledW.toDouble() / origW.toDouble()
        val sy = scaledH.toDouble() / origH.toDouble()
        val pad = padPx.coerceAtLeast(0)
        val left = ((rect.left * sx).roundToInt() - pad).coerceIn(0, scaledW)
        val top = ((rect.top * sy).roundToInt() - pad).coerceIn(0, scaledH)
        val right = ((rect.right * sx).roundToInt() + pad).coerceIn(0, scaledW)
        val bottom = ((rect.bottom * sy).roundToInt() + pad).coerceIn(0, scaledH)
        if (right <= left || bottom <= top) return null
        return ScreenBounds(left, top, right, bottom)
    }
}

package com.csorca.orcaaitu.domain.screenagent

import kotlin.math.roundToInt

object ScreenCaptureHelper {
    const val DEFAULT_MAX_LONG_EDGE = 512
    const val DEFAULT_JPEG_QUALITY = 55
    const val NORM_COORD_MAX = 1000

    fun normalizedToPixel(norm: Int, axisSizePx: Int): Int {
        if (axisSizePx <= 0 || norm !in 0..NORM_COORD_MAX) return -1
        return ((norm.toDouble() * (axisSizePx - 1)) / NORM_COORD_MAX.toDouble())
            .roundToInt()
            .coerceIn(0, axisSizePx - 1)
    }

    fun pixelToNormalized(px: Int, axisSizePx: Int): Int {
        if (axisSizePx <= 1) return 0
        return ((px.toDouble() * NORM_COORD_MAX.toDouble()) / axisSizePx.toDouble())
            .roundToInt()
            .coerceIn(0, NORM_COORD_MAX)
    }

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

    // Exact Liang-Barsky line-segment vs AABB test so drag guards catch boxes crossed between endpoints
    fun segmentIntersectsBounds(x1: Int, y1: Int, x2: Int, y2: Int, rect: ScreenBounds): Boolean {
        if (!rect.isValid()) return false
        val dx = (x2.toLong() - x1.toLong()).toDouble()
        val dy = (y2.toLong() - y1.toLong()).toDouble()
        var tMin = 0.0
        var tMax = 1.0
        val p = doubleArrayOf(-dx, dx, -dy, dy)
        val q = doubleArrayOf(
            (x1.toLong() - rect.left.toLong()).toDouble(),
            (rect.right.toLong() - x1.toLong()).toDouble(),
            (y1.toLong() - rect.top.toLong()).toDouble(),
            (rect.bottom.toLong() - y1.toLong()).toDouble()
        )
        for (i in 0..3) {
            if (p[i] == 0.0) {
                if (q[i] < 0.0) return false
            } else {
                val r = q[i] / p[i]
                if (p[i] < 0.0) {
                    if (r > tMax) return false
                    if (r > tMin) tMin = r
                } else {
                    if (r < tMin) return false
                    if (r < tMax) tMax = r
                }
            }
        }
        return tMin <= tMax
    }
}

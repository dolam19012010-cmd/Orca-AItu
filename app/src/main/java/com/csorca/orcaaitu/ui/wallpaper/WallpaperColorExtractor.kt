package com.csorca.orcaaitu.ui.wallpaper

import android.graphics.BitmapFactory
import java.io.File

object WallpaperColorExtractor {

    private const val FALLBACK_DOMINANT_COLOR = 0xFF64748B.toInt()

    /**
     * Pure Kotlin RGB average calculation so unit tests can verify color extraction deterministically.
     */
    fun computeAverageArgb(pixels: IntArray): Int {
        if (pixels.isEmpty()) return FALLBACK_DOMINANT_COLOR
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        for (px in pixels) {
            val a = (px ushr 24) and 0xFF
            if (a < 32) continue
            sumR += (px ushr 16) and 0xFF
            sumG += (px ushr 8) and 0xFF
            sumB += px and 0xFF
            count++
        }
        if (count == 0L) return FALLBACK_DOMINANT_COLOR
        val r = (sumR / count).toInt().coerceIn(0, 255)
        val g = (sumG / count).toInt().coerceIn(0, 255)
        val b = (sumB / count).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun extractAverageColorFromFile(filePath: String?): Int {
        if (filePath.isNullOrBlank()) return 0
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return 0
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return FALLBACK_DOMINANT_COLOR

            var sample = 1
            while ((width / sample) > 32 && (height / sample) > 32) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return FALLBACK_DOMINANT_COLOR
            try {
                val w = bmp.width.coerceAtLeast(1)
                val h = bmp.height.coerceAtLeast(1)
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                computeAverageArgb(pixels)
            } finally {
                bmp.recycle()
            }
        } catch (_: Throwable) {
            FALLBACK_DOMINANT_COLOR
        }
    }
}

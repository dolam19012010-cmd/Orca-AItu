package com.csorca.orcaaitu.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.csorca.orcaaitu.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class PixelCloudDef(
    val initialXFraction: Float,
    val yFraction: Float,
    val speedDpPerSec: Float,
    val scalePxFactor: Float,
    val sprite: ImageBitmap,
    val gridW: Int,
    val gridH: Int
)

private fun bakePixelCloudSprite(puffs: Array<FloatArray>): Triple<ImageBitmap, Int, Int> {
    var minX = 999f
    var minY = 999f
    var maxX = -999f
    var maxY = -999f
    for (p in puffs) {
        val px = p[0]
        val py = p[1]
        val r = p[2]
        minX = min(minX, px - r * 1.25f)
        minY = min(minY, py - r * 1.25f)
        maxX = max(maxX, px + r * 1.25f)
        maxY = max(maxY, py + r * 1.25f)
    }
    val w = max(8, ceil(maxX - minX).toInt() + 2)
    val h = max(8, ceil(maxY - minY).toInt() + 2)
    val ox = -minX + 1f
    val oy = -minY + 1f

    val inside = BooleanArray(w * h)
    for (y in 0 until h) {
        val fy = y - oy
        for (x in 0 until w) {
            val fx = x - ox
            var f = 0f
            for (p in puffs) {
                val dx = (fx - p[0]) / p[2]
                val dy = (fy - p[1]) / (p[2] * 0.76f)
                val d2 = dx * dx + dy * dy
                if (d2 < 1.85f) {
                    f += 1f / max(0.16f, d2)
                }
            }
            if (f >= 1.28f) inside[y * w + x] = true
        }
    }

    val colCrest = 0xFFFFFFFF.toInt()
    val colRim = 0xFFE6F4FF.toInt()
    val colBelly = 0xFFC5DFF5.toInt()
    val argb = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val idx = y * w + x
            if (!inside[idx]) continue
            val up = y > 0 && inside[(y - 1) * w + x]
            val dn = y < h - 1 && inside[(y + 1) * w + x]
            val dn2 = y < h - 2 && inside[(y + 2) * w + x]
            val lf = x > 0 && inside[y * w + (x - 1)]
            val rt = x < w - 1 && inside[y * w + (x + 1)]
            argb[idx] = when {
                !up || !dn || !lf || !rt -> if (!dn) colBelly else colRim
                !dn2 -> colBelly
                else -> colCrest
            }
        }
    }

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(argb, 0, w, 0, 0, w, h)
    return Triple(bmp.asImageBitmap(), w, h)
}

private val SharedSkyClouds: List<PixelCloudDef> by lazy {
    val specs = listOf(
        Triple(0.08f, 0.06f, 11f) to arrayOf(floatArrayOf(0f, 5f, 6f), floatArrayOf(7f, 2f, 8f), floatArrayOf(16f, 3f, 7f), floatArrayOf(23f, 5.5f, 5f)),
        Triple(0.62f, 0.10f, 8f) to arrayOf(floatArrayOf(0f, 4f, 5f), floatArrayOf(6f, 1f, 7f), floatArrayOf(13f, 3f, 5.5f)),
        Triple(0.36f, 0.165f, 14f) to arrayOf(floatArrayOf(0f, 4f, 4.5f), floatArrayOf(5.5f, 1.5f, 6.5f), floatArrayOf(12.5f, 2.5f, 5.5f), floatArrayOf(18f, 4.5f, 4f)),
        Triple(0.84f, 0.23f, 9.5f) to arrayOf(floatArrayOf(0f, 3.5f, 4f), floatArrayOf(5f, 1.5f, 5.5f), floatArrayOf(11f, 3f, 4.5f)),
        Triple(0.20f, 0.28f, 7.2f) to arrayOf(floatArrayOf(0f, 3f, 3.8f), floatArrayOf(4.5f, 1f, 5f), floatArrayOf(9.5f, 2.8f, 4f))
    )
    specs.mapIndexed { idx, (pos, puffs) ->
        val (img, w, h) = bakePixelCloudSprite(puffs)
        PixelCloudDef(
            initialXFraction = pos.first,
            yFraction = pos.second,
            speedDpPerSec = pos.third,
            scalePxFactor = if (idx % 2 == 0) 2.6f else 2.2f,
            sprite = img,
            gridW = w,
            gridH = h
        )
    }
}

/**
 * Stationary painted 16-bit alpine wildflower meadow backdrop with gentle
 * lifecycle-aware drifting pixel cumulus clouds across the upper sky.
 */
@Composable
fun PixelNatureBackdrop(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val meadowImage by produceState<ImageBitmap?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.bg_pixel_nature_meadow,
                    opts
                )?.asImageBitmap()
            } catch (t: Throwable) {
                android.util.Log.e("PixelNatureBackdrop", "Lỗi nạp nền Pixel Nature: ${t.message}")
                null
            }
        }
    }

    val clouds = remember { SharedSkyClouds }
    val cloudClockSec = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (isActive) {
                withFrameNanos { frameNs ->
                    if (lastNs != 0L) {
                        val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        cloudClockSec.floatValue = (cloudClockSec.floatValue + dt) % 10000f
                    }
                    lastNs = frameNs
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF83C6F5), Color(0xFFBBE3FA), Color(0xFF9ED57A))
                )
            )
    ) {
        val bmp = meadowImage
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Drifting cel-shaded pixel cumulus clouds across the upper sky only (zero background sway)
        Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.36f)) {
            val t = cloudClockSec.floatValue
            val wPx = size.width
            val hPx = size.height
            if (wPx <= 0f || hPx <= 0f) return@Canvas

            for (i in clouds.indices) {
                val c = clouds[i]
                val pixScale = (c.scalePxFactor * density).roundToInt().coerceAtLeast(2)
                val drawW = c.gridW * pixScale
                val drawH = c.gridH * pixScale
                val wrapWidth = wPx + drawW * 2f
                val rawX = (c.initialXFraction * wPx + t * c.speedDpPerSec * density) % wrapWidth
                val xPx = (rawX - drawW).roundToInt()
                val yPx = ((c.yFraction / 0.36f) * hPx).roundToInt()

                drawImage(
                    image = c.sprite,
                    dstOffset = IntOffset(xPx, yPx),
                    dstSize = IntSize(drawW, drawH),
                    alpha = 0.88f,
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}

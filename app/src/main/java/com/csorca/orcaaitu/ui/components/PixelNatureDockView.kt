package com.csorca.orcaaitu.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val COL_WATER_FOAM = Color(0xFFE0F2FE)
private val COL_WATER_RIM = Color(0xFF7DD3FC)
private val COL_WATER_BODY = Color(0xFF38BDF8)
private val COL_WATER_DEEP = Color(0xFF0284C7)

private val COL_WATER_FOAM_ARGB = COL_WATER_FOAM.toArgb()
private val COL_WATER_RIM_ARGB = COL_WATER_RIM.toArgb()
private val COL_WATER_BODY_ARGB = COL_WATER_BODY.toArgb()
private val COL_WATER_DEEP_ARGB = COL_WATER_DEEP.toArgb()

private val COL_WOOD_DARK = Color(0xFF5C3A21)
private val COL_WOOD_MID = Color(0xFF8B5A2B)
private val COL_WOOD_LIGHT = Color(0xFFC28546)
private val COL_SIGN_RIM_DRY = Color(0xFF3B2313)
private val COL_SIGN_RIM_WET = Color(0xFFE0F2FE)
private val COL_SIGN_ICON_DRY = Color(0xFFFFFBEB)
private val COL_SIGN_ICON_WET = Color(0xFFFEF08A)
private val COL_SIGN_NAIL = Color(0xFFE2E8F0)
private val COL_SIGN_KNOB_WET = Color(0xFF38BDF8)
private val COL_SIGN_KNOB_DRY = Color(0xFF86EFAC)

private val COL_ORCA_K = Color(0xFF0B1120)
private val COL_ORCA_D = Color(0xFF273449)
private val COL_ORCA_W = Color(0xFFFFFFFF)
private val COL_ORCA_P = Color(0xFFE2E8F0)

private val DROPLET_COLORS = arrayOf(
    Color(0xFFFFFFFF),
    Color(0xFFBAE6FD),
    Color(0xFF7DD3FC),
    Color(0xFF38BDF8)
)

private val ORCA_TAIL_FACTORS = FloatArray(ORCA_GRID_W) { rx ->
    max(0f, 1f - rx / 29f).pow(1.45f)
}

private val ORCA_ARCH_FACTORS = FloatArray(ORCA_GRID_W) { rx ->
    val u = (rx - 17f) / 17f
    -(1f - u * u) + 0.45f
}

private data class OrcaColumnRun(
    val rx: Int,
    val ryStart: Int,
    val count: Int,
    val color: Color
)

private fun buildOrcaColumnRuns(maxRowExclusive: Int): Array<OrcaColumnRun> {
    val runs = ArrayList<OrcaColumnRun>(96)
    for (rx in 0 until ORCA_GRID_W) {
        var ry = 0
        while (ry < maxRowExclusive) {
            val code = ORCA_C1_CELLS[ry * ORCA_GRID_W + rx].toInt()
            if (code == 0) {
                ry++
                continue
            }
            var endRy = ry + 1
            while (endRy < maxRowExclusive && ORCA_C1_CELLS[endRy * ORCA_GRID_W + rx].toInt() == code) {
                endRy++
            }
            val color = when (code) {
                1 -> COL_ORCA_K
                2 -> COL_ORCA_D
                3 -> COL_ORCA_W
                else -> COL_ORCA_P
            }
            runs.add(OrcaColumnRun(rx = rx, ryStart = ry, count = endRy - ry, color = color))
            ry = endRy
        }
    }
    return runs.toTypedArray()
}

private val ORCA_FULL_RUNS: Array<OrcaColumnRun> = buildOrcaColumnRuns(ORCA_GRID_H)
private val ORCA_SWIM_RUNS: Array<OrcaColumnRun> = buildOrcaColumnRuns(12)

private class SignpostSpriteCache {
    private val bitmaps = arrayOfNulls<Bitmap>(8)
    private val images = arrayOfNulls<ImageBitmap>(8)
    private var recycled = false

    fun get(kind: Int, inWater: Boolean, showRedDot: Boolean): ImageBitmap? {
        if (recycled) return null
        val clampedKind = kind.coerceIn(0, 2)
        val idx = if (clampedKind == 2 && showRedDot) {
            6 + if (inWater) 1 else 0
        } else {
            clampedKind * 2 + if (inWater) 1 else 0
        }
        images[idx]?.let { existing ->
            val bmp = bitmaps[idx]
            if (bmp != null && !bmp.isRecycled) return existing
        }
        val bmp = renderSignpostBitmap(clampedKind, inWater, showRedDot)
        val img = bmp.asImageBitmap()
        bitmaps[idx] = bmp
        images[idx] = img
        return img
    }

    fun recycle() {
        recycled = true
        for (i in bitmaps.indices) {
            images[i] = null
            val bmp = bitmaps[i]
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
            bitmaps[i] = null
        }
    }

    private fun renderSignpostBitmap(kind: Int, inWater: Boolean, showRedDot: Boolean): Bitmap {
        val w = 22
        val h = 23
        val pixels = IntArray(w * h)

        fun px(x: Int, y: Int, col: Color, wCells: Int = 1, hCells: Int = 1) {
            val argb = col.toArgb()
            val xEnd = min(w, x + wCells)
            val yEnd = min(h, y + hCells)
            for (yy in max(0, y) until yEnd) {
                val rowOff = yy * w
                for (xx in max(0, x) until xEnd) {
                    pixels[rowOff + xx] = argb
                }
            }
        }

        val rim = if (inWater) COL_SIGN_RIM_WET else COL_SIGN_RIM_DRY
        val iconCol = if (inWater) COL_SIGN_ICON_WET else COL_SIGN_ICON_DRY

        px(9, 13, COL_WOOD_DARK, 4, 10)
        px(10, 13, COL_WOOD_MID, 2, 10)

        px(1, 0, rim, 20, 13)
        px(2, 1, COL_WOOD_MID, 18, 11)
        px(2, 1, COL_WOOD_LIGHT, 18, 2)
        px(2, 10, COL_WOOD_DARK, 18, 2)
        px(3, 2, COL_SIGN_NAIL, 1, 1)
        px(18, 2, COL_SIGN_NAIL, 1, 1)

        when (kind) {
            0 -> {
                px(8, 3, iconCol, 6, 1)
                px(7, 4, iconCol, 1, 5)
                px(14, 4, iconCol, 1, 5)
                px(8, 9, iconCol, 6, 1)
                px(10, 5, iconCol, 1, 2)
                px(10, 6, iconCol, 3, 1)
            }
            1 -> {
                px(7, 3, iconCol, 8, 7)
                px(8, 4, COL_WOOD_DARK, 6, 1)
                px(8, 6, COL_WOOD_DARK, 6, 1)
                px(8, 8, COL_WOOD_DARK, 4, 1)
            }
            else -> {
                px(6, 4, iconCol, 10, 1)
                val knobCol = if (inWater) COL_SIGN_KNOB_WET else COL_SIGN_KNOB_DRY
                px(12, 3, knobCol, 2, 3)
                px(6, 8, iconCol, 10, 1)
                px(8, 7, knobCol, 2, 3)
            }
        }

        if (showRedDot) {
            px(17, 0, Color.White, 4, 4)
            px(18, 1, Color(0xFFEF4444), 2, 2)
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }
}

private class PondRasterBuffer {
    private var bitmap: Bitmap? = null
    private var imageBitmap: ImageBitmap? = null
    private var capW: Int = 0
    private var capH: Int = 0
    var pixels: IntArray = IntArray(0)
        private set
    var cosY: FloatArray = FloatArray(0)
        private set
    var sinPond0: FloatArray = FloatArray(0)
        private set
    var sinPond1: FloatArray = FloatArray(0)
        private set
    var sinPond2: FloatArray = FloatArray(0)
        private set
    var streamInvRy: FloatArray = FloatArray(0)
        private set
    var streamDxSqSin: FloatArray = FloatArray(0)
        private set
    private var recycled = false

    fun ensureCapacity(cols: Int, rows: Int): ImageBitmap? {
        if (recycled || cols <= 0 || rows <= 0) return null
        val curBmp = bitmap
        if (curBmp == null || curBmp.isRecycled || cols > capW || rows > capH) {
            if (curBmp != null && !curBmp.isRecycled) {
                curBmp.recycle()
            }
            val newW = max(cols + 16, 160)
            val newH = max(rows + 8, 36)
            val nextBmp = Bitmap.createBitmap(newW, newH, Bitmap.Config.ARGB_8888)
            bitmap = nextBmp
            imageBitmap = nextBmp.asImageBitmap()
            capW = newW
            capH = newH
            pixels = IntArray(newW * newH)
        }
        if (rows > cosY.size) {
            cosY = FloatArray(capH)
        }
        if (cols > sinPond0.size) {
            sinPond0 = FloatArray(capW)
            sinPond1 = FloatArray(capW)
            sinPond2 = FloatArray(capW)
            streamInvRy = FloatArray(capW)
            streamDxSqSin = FloatArray(capW)
        }
        return imageBitmap
    }

    fun upload(cols: Int, rows: Int): ImageBitmap? {
        val bmp = bitmap
        if (recycled || bmp == null || bmp.isRecycled) return null
        bmp.setPixels(pixels, 0, cols, 0, 0, cols, rows)
        return imageBitmap
    }

    fun recycle() {
        recycled = true
        imageBitmap = null
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            bmp.recycle()
        }
        bitmap = null
        capW = 0
        capH = 0
    }
}

/**
 * Unclipped 16-bit Pixel Nature bottom dock visual layer featuring wooden signposts,
 * a curved azure metaball water pond, and a flexible-spine Model C1 Orca with
 * leap cooldown and ODE landing intercept.
 */
@Composable
internal fun PixelNatureDockView(
    selectedTabIndex: Int,
    focusTab: Int,
    dragTabPos: Float?,
    showSettingsBadge: Boolean,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentFocusTab by rememberUpdatedState(focusTab.coerceIn(0, 2))
    val currentDragPos by rememberUpdatedState(dragTabPos)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    val engine = remember { PixelNatureDockEngine(initialTab = selectedTabIndex) }
    val animTick = remember { mutableLongStateOf(0L) }

    // Pre-allocated buffers for zero-GC pond rasterization and sprite caching inside Canvas onDraw
    val pondActive = remember { BooleanArray(3) }
    val pondCx = remember { FloatArray(3) }
    val pondInvRx = remember { FloatArray(3) }
    val pondInvRy = remember { FloatArray(3) }
    val pondPhase = remember { FloatArray(3) }
    val colDyBuffer = remember { FloatArray(ORCA_GRID_W) }
    val signpostCache = remember { SignpostSpriteCache() }
    val pondRaster = remember { PondRasterBuffer() }

    DisposableEffect(Unit) {
        onDispose {
            signpostCache.recycle()
            pondRaster.recycle()
        }
    }

    LaunchedEffect(focusTab) {
        val deterministicRoll = ((System.nanoTime().ushr(8) and 0xFFL).toFloat() / 256f)
        engine.onTargetTabChanged(focusTab, random01 = deterministicRoll)
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (isActive) {
                withFrameNanos { frameNs ->
                    val dt = if (lastNs == 0L) {
                        1f / 60f
                    } else {
                        ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                    }
                    lastNs = frameNs
                    if (engine.targetTab != currentFocusTab) {
                        val deterministicRoll = ((frameNs.ushr(8) and 0xFFL).toFloat() / 256f)
                        engine.onTargetTabChanged(currentFocusTab, random01 = deterministicRoll)
                    }
                    engine.step(dtSec = dt, dragPosTab = currentDragPos)
                    animTick.longValue = frameNs
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().graphicsLayer { clip = false }) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
        ) {
            @Suppress("UNUSED_VARIABLE")
            val frame = animTick.longValue

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val slotW = w / 3f
            fun tabToPx(t: Float): Float = (t + 0.5f) * slotW
            fun slotCenterPx(i: Int): Float = (i + 0.5f) * slotW

            val surfaceY = h * 0.64f
            val pixP = (2.15f * density).roundToInt().coerceAtLeast(2).toFloat()

            // 1. Curved organic pixel azure pond & rushing suction stream
            val headPx = tabToPx(engine.waterHead)
            val tailPx = tabToPx(engine.waterTail)
            val minSX = min(headPx, tailPx)
            val maxSX = max(headPx, tailPx)
            val streamLen = max(1f, maxSX - minSX)

            var scanMinX = w
            var scanMaxX = 0f
            var maxRy = 14f * density

            for (i in 0..2) {
                val f = engine.pondFill[i]
                if (f > 0.03f) {
                    pondActive[i] = true
                    val bcx = slotCenterPx(i)
                    val clampedF = min(1f, f)
                    val scx = if (i != engine.targetTab) {
                        bcx + (tailPx - bcx) * max(0f, 1f - clampedF).pow(0.72f)
                    } else {
                        bcx
                    }
                    val rx = (17f + 40f * clampedF.pow(0.76f)) * density
                    val ry = (9f + 13.5f * clampedF.pow(0.80f)) * density
                    pondCx[i] = scx
                    pondInvRx[i] = 1f / rx
                    pondInvRy[i] = 1f / ry
                    pondPhase[i] = i * 2.1f
                    scanMinX = min(scanMinX, scx - rx * 1.28f)
                    scanMaxX = max(scanMaxX, scx + rx * 1.28f)
                    maxRy = max(maxRy, ry)
                } else {
                    pondActive[i] = false
                }
            }

            if (streamLen > 4f || currentDragPos != null) {
                val extra = 32f * density
                scanMinX = min(scanMinX, minSX - extra)
                scanMaxX = max(scanMaxX, maxSX + extra)
            }

            val topScanY = surfaceY - maxRy * 1.18f
            val botScanY = surfaceY + maxRy * 1.18f + 4f * density
            val startCol = floor(max(0f, scanMinX) / pixP).toInt()
            val endCol = ceil(min(w - pixP, scanMaxX) / pixP).toInt()
            val startRow = floor(topScanY / pixP).toInt()
            val endRow = ceil(botScanY / pixP).toInt()
            val cols = endCol - startCol + 1
            val rows = endRow - startRow + 1

            val pondMidY = surfaceY + 4f * density
            if (cols > 0 && rows > 0 && pondRaster.ensureCapacity(cols, rows) != null) {
                val pixels = pondRaster.pixels
                val cosY = pondRaster.cosY
                val sin0 = pondRaster.sinPond0
                val sin1 = pondRaster.sinPond1
                val sin2 = pondRaster.sinPond2
                val streamInvRy = pondRaster.streamInvRy
                val streamDxSqSin = pondRaster.streamDxSqSin
                val hasStream = streamLen > 4f
                val kX012 = 0.12f / density
                val kY022 = 0.22f / density
                val kX018 = 0.18f / density
                val t28 = engine.timeSec * 2.8f
                val t22 = engine.timeSec * 2.2f
                val t90 = engine.timeSec * 9f
                val invStreamDxScale = 1f / (20f * density)
                val baseStreamRy = 12.5f * density

                for (r in 0 until rows) {
                    val py = (startRow + r) * pixP
                    cosY[r] = cos(py * kY022 - t22) * 0.07f
                }

                val active0 = pondActive[0]
                val active1 = pondActive[1]
                val active2 = pondActive[2]
                for (c in 0 until cols) {
                    val px = (startCol + c) * pixP
                    val baseAngle = px * kX012 + t28
                    if (active0) sin0[c] = sin(baseAngle + pondPhase[0]) * 0.09f
                    if (active1) sin1[c] = sin(baseAngle + pondPhase[1]) * 0.09f
                    if (active2) sin2[c] = sin(baseAngle + pondPhase[2]) * 0.09f
                    if (hasStream) {
                        val cx = px.coerceIn(minSX, maxSX)
                        val u = (cx - minSX) / streamLen
                        val waist = 1f - 0.30f * sin(u * PI.toFloat())
                        val sdx = (px - cx) * invStreamDxScale
                        streamInvRy[c] = 1f / (baseStreamRy * waist)
                        streamDxSqSin[c] = sdx * sdx + sin(px * kX018 + t90) * 0.08f
                    }
                }

                val cx0 = pondCx[0]
                val cx1 = pondCx[1]
                val cx2 = pondCx[2]
                val irx0 = pondInvRx[0]
                val irx1 = pondInvRx[1]
                val irx2 = pondInvRx[2]
                val iry0 = pondInvRy[0]
                val iry1 = pondInvRy[1]
                val iry2 = pondInvRy[2]

                for (r in 0 until rows) {
                    val py = (startRow + r) * pixP
                    val relY = py - pondMidY
                    val cosTerm = cosY[r]
                    val dySq0 = if (active0) { val dy = relY * iry0; dy * dy } else 0f
                    val dySq1 = if (active1) { val dy = relY * iry1; dy * dy } else 0f
                    val dySq2 = if (active2) { val dy = relY * iry2; dy * dy } else 0f
                    val rowOff = r * cols
                    val rowGrid = startRow + r

                    for (c in 0 until cols) {
                        val px = (startCol + c) * pixP
                        var field = 0f
                        if (active0) {
                            val dx = (px - cx0) * irx0
                            val d2 = dx * dx + dySq0 + sin0[c] + cosTerm
                            if (d2 < 1.38f) field += 1f / max(0.28f, d2)
                        }
                        if (active1) {
                            val dx = (px - cx1) * irx1
                            val d2 = dx * dx + dySq1 + sin1[c] + cosTerm
                            if (d2 < 1.38f) field += 1f / max(0.28f, d2)
                        }
                        if (active2) {
                            val dx = (px - cx2) * irx2
                            val d2 = dx * dx + dySq2 + sin2[c] + cosTerm
                            if (d2 < 1.38f) field += 1f / max(0.28f, d2)
                        }
                        if (hasStream) {
                            val sdy = relY * streamInvRy[c]
                            val sd2 = streamDxSqSin[c] + sdy * sdy
                            if (sd2 < 1.25f) field += 1.05f / max(0.32f, sd2)
                        }
                        pixels[rowOff + c] = if (field >= 1.02f) {
                            when {
                                field < 1.24f -> {
                                    val checker = (((startCol + c) + rowGrid) and 1) == 0
                                    if (checker) COL_WATER_FOAM_ARGB else COL_WATER_RIM_ARGB
                                }
                                field < 1.95f -> COL_WATER_BODY_ARGB
                                else -> COL_WATER_DEEP_ARGB
                            }
                        } else {
                            0
                        }
                    }
                }

                pondRaster.upload(cols, rows)?.let { pondImg ->
                    drawImage(
                        image = pondImg,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(cols, rows),
                        dstOffset = IntOffset((startCol * pixP).roundToInt(), (startRow * pixP).roundToInt()),
                        dstSize = IntSize((cols * pixP).roundToInt(), (rows * pixP).roundToInt()),
                        filterQuality = FilterQuality.None
                    )
                }
            }

            // 2. Three wooden pixel signposts shifted closer to column vertical center
            val signPx = 1.65f * density
            val signBaseY = surfaceY + 9f * density
            val signW = (22f * signPx).roundToInt()
            val signH = (23f * signPx).roundToInt()
            for (i in 0..2) {
                val inWater = engine.pondFill[i] > 0.38f || abs(engine.waterHead - i) < 0.28f
                val liftY = if (inWater) -1.2f * density else 0f
                val sprite = signpostCache.get(
                    kind = i,
                    inWater = inWater,
                    showRedDot = (i == 2 && showSettingsBadge)
                ) ?: continue
                val dstX = (slotCenterPx(i) - 11f * signPx).roundToInt()
                val dstY = (signBaseY + liftY - 22f * signPx).roundToInt()
                drawImage(
                    image = sprite,
                    dstOffset = IntOffset(dstX, dstY),
                    dstSize = IntSize(signW, signH),
                    filterQuality = FilterQuality.None
                )
            }

            // 3. Water splashdown ripples & wake trail
            val leapScale = 42f * density
            for (r in engine.ripples) {
                if (!r.active) continue
                val rx = r.radiusFraction * 38f * density
                val ry = rx * 0.34f
                val cx = tabToPx(r.xTab)
                val cy = surfaceY + 5f * density
                drawOval(
                    color = Color.White.copy(alpha = r.alpha.coerceIn(0f, 1f)),
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 1.6f * density)
                )
            }
            for (tr in engine.trail) {
                if (!tr.active) continue
                val a = (1f - tr.life / 0.28f).coerceIn(0f, 1f)
                val tx = tabToPx(tr.xTab)
                val ty = surfaceY + tr.yUnits * leapScale
                drawRect(
                    color = COL_WATER_FOAM.copy(alpha = a),
                    topLeft = Offset(tx, ty),
                    size = Size(2.4f * density, 2.4f * density)
                )
            }

            // 4. Flexible-spine Model C1 Orca (columns deform by wave + parabolic leap arch + 3D roll turn)
            val sp = (1.55f * density).roundToInt().coerceAtLeast(2).toFloat()
            val orcaPxX = tabToPx(engine.orcaXTab)
            val orcaPxY = surfaceY + engine.orcaYUnits * leapScale
            drawFlexibleModelC1Orca(
                engine = engine,
                centerX = orcaPxX,
                centerY = orcaPxY,
                sp = sp,
                colDyBuffer = colDyBuffer
            )

            // 5. Crisp pixel splash droplets
            for (d in engine.droplets) {
                if (!d.active) continue
                val dx = tabToPx(d.xTab)
                val dy = surfaceY + d.ySurfaceOffsetUnits * leapScale
                val sz = if (d.large) 2.6f * density else 1.8f * density
                drawRect(
                    color = DROPLET_COLORS[d.colorIndex and 3],
                    topLeft = Offset(dx, dy),
                    size = Size(sz, sz)
                )
            }
        }

        // Preserve full accessibility semantics & focus order for TalkBack without visual clutter
        Row(modifier = Modifier.fillMaxSize()) {
            for (index in 0..2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.Tab
                            selected = (selectedTabIndex == index)
                            onClick {
                                currentOnTabSelected(index)
                                true
                            }
                        }
                )
            }
        }
    }
}

private fun DrawScope.drawFlexibleModelC1Orca(
    engine: PixelNatureDockEngine,
    centerX: Float,
    centerY: Float,
    sp: Float,
    colDyBuffer: FloatArray
) {
    val ox = -(ORCA_GRID_W * sp) * 0.5f
    val oy = -(ORCA_GRID_H * sp) * 0.54f
    val isSwim = engine.orcaState == OrcaSwimState.SWIMMING || engine.orcaState == OrcaSwimState.FAST_SWIM
    val waveAmp = when (engine.orcaState) {
        OrcaSwimState.FAST_SWIM -> 4.0f
        OrcaSwimState.SWIMMING -> 2.0f
        OrcaSwimState.LEAPING -> 0.6f
    }
    val bankX = if (abs(engine.orcaBankScale) < 0.24f) {
        if (engine.orcaBankScale >= 0f) 0.24f else -0.24f
    } else {
        engine.orcaBankScale
    }
    val angleDeg = (engine.orcaAngleRad * (180f / PI.toFloat()))
    val densityScale = sp * 0.5f
    val swimPhase = engine.orcaSwimPhase
    val archCurv = engine.orcaArchCurvature
    for (rx in 0 until ORCA_GRID_W) {
        val waveDy = sin(swimPhase - rx * 0.24f) * ORCA_TAIL_FACTORS[rx] * waveAmp
        val archDy = archCurv * ORCA_ARCH_FACTORS[rx]
        colDyBuffer[rx] = (waveDy + archDy) * densityScale
    }
    val runs = if (isSwim) ORCA_SWIM_RUNS else ORCA_FULL_RUNS

    withTransform({
        translate(left = centerX, top = centerY)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
        scale(scaleX = bankX, scaleY = 1f, pivot = Offset.Zero)
    }) {
        val rectWidth = sp + 0.35f
        for (run in runs) {
            drawRect(
                color = run.color,
                topLeft = Offset(ox + run.rx * sp, oy + run.ryStart * sp + colDyBuffer[run.rx]),
                size = Size(rectWidth, run.count * sp + 0.35f)
            )
        }
    }
}

package com.csorca.orcaaitu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    val animTick = remember { mutableFloatStateOf(0f) }

    // Pre-allocated buffers for zero-GC pond rasterization inside Canvas onDraw
    val pondActive = remember { BooleanArray(3) }
    val pondCx = remember { FloatArray(3) }
    val pondRx = remember { FloatArray(3) }
    val pondRy = remember { FloatArray(3) }
    val pondPhase = remember { FloatArray(3) }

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
                    animTick.floatValue = frameNs.toFloat()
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
            val frame = animTick.floatValue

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
                    pondRx[i] = rx
                    pondRy[i] = ry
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
            val startX = (floor(max(0f, scanMinX) / pixP) * pixP)
            val endX = (ceil(min(w - pixP, scanMaxX) / pixP) * pixP)
            val startY = (floor(topScanY / pixP) * pixP)
            val endY = (ceil(botScanY / pixP) * pixP)

            val pondMidY = surfaceY + 4f * density
            var py = startY
            while (py <= endY) {
                var px = startX
                while (px <= endX) {
                    var field = 0f
                    for (i in 0..2) {
                        if (!pondActive[i]) continue
                        val dx = (px - pondCx[i]) / pondRx[i]
                        val dy = (py - pondMidY) / pondRy[i]
                        val org = sin(px * (0.12f / density) + engine.timeSec * 2.8f + pondPhase[i]) * 0.09f +
                            cos(py * (0.22f / density) - engine.timeSec * 2.2f) * 0.07f
                        val d2 = dx * dx + dy * dy + org
                        if (d2 < 1.38f) {
                            field += 1f / max(0.28f, d2)
                        }
                    }
                    if (streamLen > 4f) {
                        val cx = px.coerceIn(minSX, maxSX)
                        val u = (cx - minSX) / streamLen
                        val waist = 1f - 0.30f * sin(u * PI.toFloat())
                        val dx = (px - cx) / (20f * density)
                        val dy = (py - pondMidY) / (12.5f * density * waist)
                        val d2 = dx * dx + dy * dy + sin(px * (0.18f / density) + engine.timeSec * 9f) * 0.08f
                        if (d2 < 1.25f) {
                            field += 1.05f / max(0.32f, d2)
                        }
                    }
                    if (field >= 1.02f) {
                        val col = when {
                            field < 1.24f -> {
                                val checker = (((px / pixP).roundToInt() + (py / pixP).roundToInt()) and 1) == 0
                                if (checker) COL_WATER_FOAM else COL_WATER_RIM
                            }
                            field < 1.95f -> COL_WATER_BODY
                            else -> COL_WATER_DEEP
                        }
                        drawRect(col, Offset(px, py), Size(pixP + 0.3f, pixP + 0.3f))
                    }
                    px += pixP
                }
                py += pixP
            }

            // 2. Three wooden pixel signposts with icons planted safely ABOVE the waterline
            val signPx = (1.65f * density)
            val signBaseY = surfaceY + 4f * density
            for (i in 0..2) {
                val inWater = engine.pondFill[i] > 0.38f || abs(engine.waterHead - i) < 0.28f
                val liftY = if (inWater) -1.2f * density else 0f
                drawWoodenPixelSignpost(
                    cx = slotCenterPx(i),
                    baseY = signBaseY + liftY,
                    p = signPx,
                    kind = i,
                    inWater = inWater,
                    showRedDot = (i == 2 && showSettingsBadge)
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
                sp = sp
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

private fun DrawScope.drawWoodenPixelSignpost(
    cx: Float,
    baseY: Float,
    p: Float,
    kind: Int,
    inWater: Boolean,
    showRedDot: Boolean
) {
    fun px(x: Int, y: Int, col: Color, wCells: Int = 1, hCells: Int = 1) {
        drawRect(
            color = col,
            topLeft = Offset(cx + (x - 11f) * p, baseY + (y - 22f) * p),
            size = Size(wCells * p + 0.35f, hCells * p + 0.35f)
        )
    }

    val rim = if (inWater) COL_SIGN_RIM_WET else COL_SIGN_RIM_DRY
    val iconCol = if (inWater) COL_SIGN_ICON_WET else COL_SIGN_ICON_DRY

    // Wooden stake planted into grass / pond
    px(9, 13, COL_WOOD_DARK, 4, 10)
    px(10, 13, COL_WOOD_MID, 2, 10)

    // Beveled signboard floating cleanly above waterline
    px(1, 0, rim, 20, 13)
    px(2, 1, COL_WOOD_MID, 18, 11)
    px(2, 1, COL_WOOD_LIGHT, 18, 2)
    px(2, 10, COL_WOOD_DARK, 18, 2)
    px(3, 2, COL_SIGN_NAIL, 1, 1)
    px(18, 2, COL_SIGN_NAIL, 1, 1)

    when (kind) {
        0 -> {
            // History clock pixel emblem
            px(8, 3, iconCol, 6, 1)
            px(7, 4, iconCol, 1, 5)
            px(14, 4, iconCol, 1, 5)
            px(8, 9, iconCol, 6, 1)
            px(10, 5, iconCol, 1, 2)
            px(10, 6, iconCol, 3, 1)
        }
        1 -> {
            // Notes scroll pixel emblem
            px(7, 3, iconCol, 8, 7)
            px(8, 4, COL_WOOD_DARK, 6, 1)
            px(8, 6, COL_WOOD_DARK, 6, 1)
            px(8, 8, COL_WOOD_DARK, 4, 1)
        }
        else -> {
            // Settings dual sliders pixel emblem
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
}

private fun DrawScope.drawFlexibleModelC1Orca(
    engine: PixelNatureDockEngine,
    centerX: Float,
    centerY: Float,
    sp: Float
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

    withTransform({
        translate(left = centerX, top = centerY)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
        scale(scaleX = bankX, scaleY = 1f, pivot = Offset.Zero)
    }) {
        val densityScale = sp * 0.5f
        for (rx in 0 until ORCA_GRID_W) {
            val tailFactor = max(0f, 1f - rx / 29f).pow(1.45f)
            val waveDy = sin(engine.orcaSwimPhase - rx * 0.24f) * tailFactor * waveAmp
            val u = (rx - 17f) / 17f
            val archDy = -engine.orcaArchCurvature * (1f - u * u) + engine.orcaArchCurvature * 0.45f
            val colDy = ((waveDy + archDy) * densityScale)
            val cellLeft = ox + rx * sp
            for (ry in 0 until ORCA_GRID_H) {
                if (isSwim && ry > 11) continue
                val col = when (ORCA_C1_CELLS[ry * ORCA_GRID_W + rx].toInt()) {
                    1 -> COL_ORCA_K
                    2 -> COL_ORCA_D
                    3 -> COL_ORCA_W
                    4 -> COL_ORCA_P
                    else -> continue
                }
                drawRect(
                    color = col,
                    topLeft = Offset(cellLeft, oy + ry * sp + colDy),
                    size = Size(sp + 0.35f, sp + 0.35f)
                )
            }
        }
    }
}

package com.csorca.orcaaitu.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import java.util.Random
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class SmokePuffSpec(
    val nx: Float,
    val ny: Float,
    val variant: Int,
    val delaySec: Float,
    val startSizeDp: Float,
    val targetSizeDp: Float,
    val vxDpPerSec: Float,
    val vyDpPerSec: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val isWisp: Boolean
)

internal data class BurnPocketSpec(
    val nx: Float,
    val ny: Float,
    val delaySec: Float,
    val xStretch: Float,
    val yStretch: Float
)

internal data class BurnAshFlakeSpec(
    val nx: Float,
    val ny: Float,
    val delaySec: Float,
    val vxDpPerSec: Float,
    val vyDpPerSec: Float,
    val gravityDpPerSec2: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val wUnits: Int,
    val hUnits: Int,
    val isEmber: Boolean
)

internal data class BurnSparkSpec(
    val nx: Float,
    val ny: Float,
    val delaySec: Float,
    val vxDpPerSec: Float,
    val vyDpPerSec: Float,
    val swayAmpDp: Float,
    val phase: Float,
    val maxLifeSec: Float,
    val isHotEmber: Boolean
)

@Immutable
internal data class PixelVfxBurstPlan(
    val kind: TaskDissolveKind,
    val seed: Int,
    val smokePuffs: List<SmokePuffSpec> = emptyList(),
    val burnPockets: List<BurnPocketSpec> = emptyList(),
    val burnAshFlakes: List<BurnAshFlakeSpec> = emptyList(),
    val burnSparks: List<BurnSparkSpec> = emptyList()
)

internal class ActivePixelVfxBurst(
    val cardRectPx: Rect,
    val plan: PixelVfxBurstPlan
) {
    var elapsedSec: Float = 0f

    fun isFinished(screenHeightPx: Float, density: Float): Boolean {
        if (plan.kind == TaskDissolveKind.PIXEL_SMOKE) {
            if (elapsedSec >= 3.8f) return true
            if (elapsedSec < 0.35f) return false
            for (p in plan.smokePuffs) {
                val lt = elapsedSec - p.delaySec
                if (lt <= 0f) return false
                val growth = min(1f, lt / 0.42f)
                val sizeDp = p.startSizeDp + (p.targetSizeDp - p.startSizeDp) * growth
                val radiusPx = sizeDp * density * 0.55f
                val cy = cardRectPx.top + p.ny * cardRectPx.height + p.vyDpPerSec * density * lt
                if (cy + radiusPx >= -16f) return false
            }
            return true
        } else {
            if (elapsedSec >= 4.2f) return true
            if (elapsedSec < 0.55f) return false
            val limitY = screenHeightPx + 28f
            for (f in plan.burnAshFlakes) {
                val lt = elapsedSec - f.delaySec
                if (lt <= 0f) return false
                val cy = cardRectPx.top + f.ny * cardRectPx.height +
                    f.vyDpPerSec * density * lt +
                    0.5f * f.gravityDpPerSec2 * density * lt * lt
                if (cy <= limitY) return false
            }
            for (sp in plan.burnSparks) {
                val lt = elapsedSec - sp.delaySec
                if (lt < sp.maxLifeSec) return false
            }
            return true
        }
    }
}

object PixelVfxParticleEngine {

    /** Mixes card seed with timestamp entropy so every dismissal looks genuinely distinct. */
    fun uniqueRuntimeSeed(baseSeed: Int, nanoTime: Long): Int {
        val mixed = (nanoTime xor (nanoTime ushr 32)).toInt()
        return baseSeed xor (mixed * 1103515245 + 12345)
    }

    internal fun generateBurstPlan(kind: TaskDissolveKind, seed: Int): PixelVfxBurstPlan {
        val rng = Random(seed.toLong() xor (kind.ordinal.toLong() shl 32))
        return if (kind == TaskDissolveKind.PIXEL_SMOKE) {
            val mainCount = 9 + rng.nextInt(4) // 9..12 billowing cumulus puffs
            val wispCount = 12 + rng.nextInt(6) // 12..17 trailing wispy puffs
            val windSign = if (rng.nextBoolean()) 1f else -1f
            val puffs = ArrayList<SmokePuffSpec>(mainCount + wispCount)
            for (i in 0 until mainCount) {
                val baseNx = if (mainCount <= 1) 0.5f else i.toFloat() / (mainCount - 1)
                puffs.add(
                    SmokePuffSpec(
                        nx = (baseNx * 0.94f + 0.03f + (rng.nextFloat() - 0.5f) * 0.14f).coerceIn(-0.04f, 1.04f),
                        ny = (0.28f + rng.nextFloat() * 0.48f),
                        variant = rng.nextInt(4),
                        delaySec = rng.nextFloat() * 0.11f,
                        startSizeDp = 32f + rng.nextFloat() * 14f,
                        targetSizeDp = 64f + rng.nextFloat() * 34f,
                        vxDpPerSec = windSign * (8f + rng.nextFloat() * 24f) + (rng.nextFloat() - 0.5f) * 28f,
                        vyDpPerSec = -(385f + rng.nextFloat() * 185f),
                        swayAmpDp = 8f + rng.nextFloat() * 16f,
                        swayFreq = 2.0f + rng.nextFloat() * 2.2f,
                        phase = rng.nextFloat() * 6.28f,
                        isWisp = false
                    )
                )
            }
            for (i in 0 until wispCount) {
                puffs.add(
                    SmokePuffSpec(
                        nx = rng.nextFloat(),
                        ny = 0.25f + rng.nextFloat() * 0.65f,
                        variant = rng.nextInt(4),
                        delaySec = 0.04f + rng.nextFloat() * 0.18f,
                        startSizeDp = 18f + rng.nextFloat() * 10f,
                        targetSizeDp = 34f + rng.nextFloat() * 22f,
                        vxDpPerSec = (rng.nextFloat() - 0.5f) * 44f,
                        vyDpPerSec = -(340f + rng.nextFloat() * 210f),
                        swayAmpDp = 10f + rng.nextFloat() * 18f,
                        swayFreq = 2.4f + rng.nextFloat() * 2.8f,
                        phase = rng.nextFloat() * 6.28f,
                        isWisp = true
                    )
                )
            }
            PixelVfxBurstPlan(kind = kind, seed = seed, smokePuffs = puffs)
        } else {
            val pocketCount = 4 + rng.nextInt(3) // 4..6 staggered noise-eroded fire pockets
            val pockets = List(pocketCount) { i ->
                val bandCenter = (i + 0.5f) / pocketCount
                BurnPocketSpec(
                    nx = (bandCenter + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.06f, 0.94f),
                    ny = 0.18f + rng.nextFloat() * 0.64f,
                    delaySec = rng.nextFloat() * 0.09f,
                    xStretch = 0.76f + rng.nextFloat() * 0.34f,
                    yStretch = 0.92f + rng.nextFloat() * 0.38f
                )
            }
            val flakeCount = 56 + rng.nextInt(14) // 56..69 varied charred ash flakes & embers
            val flakes = List(flakeCount) {
                val isEmber = rng.nextFloat() < 0.24f
                val shapeIdx = rng.nextInt(4)
                val (wu, hu) = when (shapeIdx) {
                    0 -> 2 to 1
                    1 -> 2 to 2
                    2 -> 3 to 1
                    else -> 1 to 1
                }
                BurnAshFlakeSpec(
                    nx = 0.02f + rng.nextFloat() * 0.96f,
                    ny = 0.08f + rng.nextFloat() * 0.86f,
                    delaySec = rng.nextFloat() * 0.21f,
                    vxDpPerSec = (rng.nextFloat() - 0.5f) * 72f,
                    vyDpPerSec = if (isEmber) 130f + rng.nextFloat() * 130f else 220f + rng.nextFloat() * 190f,
                    gravityDpPerSec2 = 135f + rng.nextFloat() * 110f,
                    swayAmpDp = 9f + rng.nextFloat() * 15f,
                    swayFreq = 4.2f + rng.nextFloat() * 5.0f,
                    phase = rng.nextFloat() * 6.28f,
                    wUnits = wu,
                    hUnits = hu,
                    isEmber = isEmber
                )
            }
            val sparkCount = 16 + rng.nextInt(7) // 16..22 rising sparks & smoke wisps
            val sparks = List(sparkCount) { i ->
                BurnSparkSpec(
                    nx = 0.05f + rng.nextFloat() * 0.90f,
                    ny = 0.10f + rng.nextFloat() * 0.45f,
                    delaySec = rng.nextFloat() * 0.14f,
                    vxDpPerSec = (rng.nextFloat() - 0.5f) * 48f,
                    vyDpPerSec = -(185f + rng.nextFloat() * 140f),
                    swayAmpDp = 6f + rng.nextFloat() * 10f,
                    phase = rng.nextFloat() * 6.28f,
                    maxLifeSec = 0.48f + rng.nextFloat() * 0.34f,
                    isHotEmber = (i % 2 == 0)
                )
            }
            PixelVfxBurstPlan(
                kind = kind,
                seed = seed,
                burnPockets = pockets,
                burnAshFlakes = flakes,
                burnSparks = sparks
            )
        }
    }
}

class PixelVfxController {
    internal val activeBursts = mutableStateListOf<ActivePixelVfxBurst>()

    fun launch(kind: TaskDissolveKind, boundsInRoot: Rect, seedBase: Int) {
        if (boundsInRoot.width <= 0f || boundsInRoot.height <= 0f) return
        val runtimeSeed = PixelVfxParticleEngine.uniqueRuntimeSeed(seedBase, System.nanoTime())
        val plan = PixelVfxParticleEngine.generateBurstPlan(kind = kind, seed = runtimeSeed)
        activeBursts.add(ActivePixelVfxBurst(cardRectPx = boundsInRoot, plan = plan))
        // Cap simultaneous bursts safely to prevent runaway work under spam swipes
        while (activeBursts.size > 10) {
            activeBursts.removeAt(0)
        }
    }
}

val LocalPixelVfxController = staticCompositionLocalOf<PixelVfxController?> { null }

private val SmokePuffVariants: Array<ImageBitmap> by lazy {
    val configs = arrayOf(
        arrayOf(floatArrayOf(-8f, 3f, 8f), floatArrayOf(-1f, -3f, 10f), floatArrayOf(8f, 1f, 8.5f), floatArrayOf(13f, 5f, 6f)),
        arrayOf(floatArrayOf(-11f, 4f, 6.5f), floatArrayOf(-4f, -1f, 9f), floatArrayOf(4f, -3f, 10.5f), floatArrayOf(11f, 3f, 7f)),
        arrayOf(floatArrayOf(-9f, 2f, 7.5f), floatArrayOf(0f, -4f, 9.5f), floatArrayOf(9f, -1f, 9f), floatArrayOf(-2f, 5f, 7.5f)),
        arrayOf(floatArrayOf(-10f, 3f, 7f), floatArrayOf(-2f, -2f, 10f), floatArrayOf(7f, 0f, 8f), floatArrayOf(12f, 4f, 6f))
    )
    Array(configs.size) { v ->
        bakeSmokePuffSprite(configs[v])
    }
}

private fun bakeSmokePuffSprite(puffs: Array<FloatArray>): ImageBitmap {
    var minX = 999f
    var minY = 999f
    var maxX = -999f
    var maxY = -999f
    for (p in puffs) {
        minX = min(minX, p[0] - p[2] * 1.2f)
        minY = min(minY, p[1] - p[2] * 1.2f)
        maxX = max(maxX, p[0] + p[2] * 1.2f)
        maxY = max(maxY, p[1] + p[2] * 1.2f)
    }
    val w = max(16, ceil(maxX - minX).toInt() + 2)
    val h = max(16, ceil(maxY - minY).toInt() + 2)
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
                val dy = (fy - p[1]) / (p[2] * 0.78f)
                val d2 = dx * dx + dy * dy
                if (d2 < 1.85f) f += 1f / max(0.16f, d2)
            }
            if (f >= 1.28f) inside[y * w + x] = true
        }
    }
    val colCrest = 0xFFFFFFFF.toInt()
    val colRim = 0xFF7DD3FC.toInt()
    val colBelly = 0xFFCBD5E1.toInt()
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
    return bmp.asImageBitmap()
}

private val COL_FLAME_BRIGHT = Color(0xFFFEF08A)
private val COL_FLAME_GOLD = Color(0xFFFBBF24)
private val COL_FLAME_ORANGE = Color(0xFFF97316)
private val COL_FLAME_RED = Color(0xFFEF4444)
private val COL_CHAR_DARK = Color(0xFF1C1917)
private val COL_CHAR_BROWN = Color(0xFF57260B)
private val COL_ASH_DARK = Color(0xFF27272A)
private val COL_ASH_EMBER = Color(0xFFFB923C)
private val COL_WISP_GREY = Color(0xFF64748B)

/**
 * Full-screen, touch-transparent unclipped VFX canvas overlay mounted at the root of MainActivity.
 * Smoke billows off the top screen edge; burn embers & ash flakes cascade off the bottom screen edge.
 */
@Composable
fun PixelVfxOverlayHost(
    controller: PixelVfxController,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentDensity = LocalDensity.current.density
    val tick = remember { mutableFloatStateOf(0f) }
    val hostScreenHeightPx = remember { mutableFloatStateOf(1920f) }
    val sprites = remember { SmokePuffVariants }

    LaunchedEffect(lifecycleOwner, controller, currentDensity) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { controller.activeBursts.isNotEmpty() }
                .collectLatest { hasBursts ->
                    if (!hasBursts) return@collectLatest
                    var lastNs = 0L
                    while (isActive && controller.activeBursts.isNotEmpty()) {
                        withFrameNanos { frameNs ->
                            val dt = if (lastNs == 0L) {
                                1f / 60f
                            } else {
                                ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                            }
                            lastNs = frameNs
                            val screenH = hostScreenHeightPx.floatValue
                            for (i in controller.activeBursts.size - 1 downTo 0) {
                                val b = controller.activeBursts[i]
                                b.elapsedSec += dt
                                if (screenH > 0f && b.isFinished(screenH, currentDensity)) {
                                    controller.activeBursts.removeAt(i)
                                }
                            }
                            tick.floatValue = frameNs.toFloat()
                        }
                    }
                }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.height > 0) hostScreenHeightPx.floatValue = sz.height.toFloat()
            }
    ) {
        @Suppress("UNUSED_VARIABLE")
        val frame = tick.floatValue

        val screenW = size.width
        val screenH = size.height
        if (screenW <= 0f || screenH <= 0f || controller.activeBursts.isEmpty()) return@Canvas

        val pixP = (2.4f * density).roundToInt().coerceAtLeast(2).toFloat()

        for (bIdx in 0 until controller.activeBursts.size) {
            val burst = controller.activeBursts[bIdx]
            val rect = burst.cardRectPx
            val t = burst.elapsedSec
            val plan = burst.plan

            if (plan.kind == TaskDissolveKind.PIXEL_SMOKE) {
                for (i in plan.smokePuffs.indices) {
                    val puff = plan.smokePuffs[i]
                    val lt = t - puff.delaySec
                    if (lt <= 0f) continue
                    val growth = min(1f, lt / 0.40f)
                    val curSizePx = (puff.startSizeDp + (puff.targetSizeDp - puff.startSizeDp) * growth) * density
                    val sprite = sprites[puff.variant]
                    val aspect = sprite.height.toFloat() / max(1, sprite.width).toFloat()
                    val drawW = max(8, curSizePx.roundToInt())
                    val drawH = max(8, (curSizePx * aspect).roundToInt())
                    val swayPx = sin(lt * puff.swayFreq + puff.phase) * puff.swayAmpDp * density
                    val cx = rect.left + puff.nx * rect.width + puff.vxDpPerSec * density * lt + swayPx
                    val cy = rect.top + puff.ny * rect.height + puff.vyDpPerSec * density * lt
                    val x = (cx - drawW * 0.5f).roundToInt()
                    val y = (cy - drawH * 0.5f).roundToInt()

                    // Stay opaque all the way up until the cloud leaves top screen edge (y < 0)!
                    val fadeIn = min(1f, lt / 0.08f)
                    val edgeAlpha = if (y + drawH < 0) 0f else if (puff.isWisp) 0.78f else 0.96f
                    val alpha = (fadeIn * edgeAlpha).coerceIn(0f, 1f)
                    if (alpha <= 0.01f) continue

                    drawImage(
                        image = sprite,
                        dstOffset = IntOffset(x, y),
                        dstSize = IntSize(drawW, drawH),
                        alpha = alpha,
                        filterQuality = FilterQuality.None
                    )
                }
            } else {
                // Phase 1 (~0..0.44s): Jagged noise-eroded flame pockets consuming card footprint
                if (t < 0.44f) {
                    val normT = (t / 0.42f).coerceIn(0f, 1.1f)
                    val maxSpanPx = max(rect.width * 0.44f, rect.height * 0.85f)
                    val step = (2.6f * density).roundToInt().coerceAtLeast(3).toFloat()
                    var py = floor(rect.top / step) * step
                    val botLimit = ceil(rect.bottom / step) * step
                    val rightLimit = ceil(rect.right / step) * step
                    while (py <= botLimit) {
                        var px = floor(rect.left / step) * step
                        while (px <= rightLimit) {
                            var maxVal = -999f
                            for (k in plan.burnPockets.indices) {
                                val pk = plan.burnPockets[k]
                                val lp = max(0f, normT - pk.delaySec * 2.2f)
                                val dist = hypot(
                                    (px - (rect.left + pk.nx * rect.width)) * pk.xStretch,
                                    (py - (rect.top + pk.ny * rect.height)) * pk.yStretch
                                )
                                val noise = (
                                    sin(px * (0.14f / density) + py * (0.09f / density) + plan.seed * 0.01f) * 0.45f +
                                        cos(px * (0.31f / density) - py * (0.21f / density)) * 0.30f +
                                        sin((px + py) * (0.51f / density)) * 0.25f
                                    ) * 9.5f * density
                                val v = (lp * maxSpanPx - dist + noise) / density
                                if (v > maxVal) maxVal = v
                            }
                            val checker = (((px / step).roundToInt() + (py / step).roundToInt()) and 1) == 0
                            when {
                                maxVal in 2.0f..5.6f -> {
                                    drawRect(if (checker) COL_FLAME_BRIGHT else COL_FLAME_GOLD, Offset(px, py), Size(step, step))
                                }
                                maxVal in -1.6f..2.0f -> {
                                    drawRect(if (checker) COL_FLAME_RED else COL_FLAME_ORANGE, Offset(px, py), Size(step, step))
                                }
                                maxVal in -6.2f..-1.6f -> {
                                    drawRect(if (checker) COL_CHAR_DARK else COL_CHAR_BROWN, Offset(px, py), Size(step, step))
                                }
                            }
                            px += step
                        }
                        py += step
                    }
                }

                // Phase 2: 56+ varied papery ash flakes & embers fluttering ALL THE WAY DOWN OFF SCREEN
                for (i in plan.burnAshFlakes.indices) {
                    val f = plan.burnAshFlakes[i]
                    val lt = t - f.delaySec
                    if (lt <= 0f) continue
                    val flutter = sin(lt * f.swayFreq + f.phase) * f.swayAmpDp * density
                    val rawX = rect.left + f.nx * rect.width + f.vxDpPerSec * density * lt + flutter
                    val rawY = rect.top + f.ny * rect.height +
                        f.vyDpPerSec * density * lt +
                        0.5f * f.gravityDpPerSec2 * density * lt * lt
                    if (rawY > screenH + 24f) continue
                    val qx = floor(rawX / pixP) * pixP
                    val qy = floor(rawY / pixP) * pixP
                    val baseAlpha = min(1f, lt / 0.06f)
                    val color = if (f.isEmber) COL_ASH_EMBER else COL_ASH_DARK
                    drawRect(
                        color = color.copy(alpha = baseAlpha * 0.94f),
                        topLeft = Offset(qx, qy),
                        size = Size(f.wUnits * pixP, f.hUnits * pixP)
                    )
                }

                // Rising hot sparks & thin wisps
                for (i in plan.burnSparks.indices) {
                    val sp = plan.burnSparks[i]
                    val lt = t - sp.delaySec
                    if (lt <= 0f || lt >= sp.maxLifeSec) continue
                    val lifeFrac = (lt / sp.maxLifeSec).coerceIn(0f, 1f)
                    val sway = sin(lt * 7.5f + sp.phase) * sp.swayAmpDp * density
                    val rawX = rect.left + sp.nx * rect.width + sp.vxDpPerSec * density * lt + sway
                    val rawY = rect.top + sp.ny * rect.height + sp.vyDpPerSec * density * lt
                    val qx = floor(rawX / pixP) * pixP
                    val qy = floor(rawY / pixP) * pixP
                    val alpha = (1f - lifeFrac).coerceIn(0f, 1f) * 0.86f
                    val col = if (sp.isHotEmber) COL_FLAME_ORANGE else COL_WISP_GREY
                    drawRect(
                        color = col.copy(alpha = alpha),
                        topLeft = Offset(qx, qy),
                        size = Size(pixP * 1.4f, pixP * 1.4f)
                    )
                }
            }
        }
    }
}

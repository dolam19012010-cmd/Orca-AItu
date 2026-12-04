package com.csorca.orcaaitu.ui.components

import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class TaskDissolveKind {
    DUST_COMPLETE,
    DUST_CANCEL,
    PIXEL_SMOKE,
    PIXEL_BURN;

    val isCompleteKind: Boolean
        get() = this == DUST_COMPLETE || this == PIXEL_SMOKE
}

@Immutable
data class DissolveParticle(
    val nx: Float,
    val ny: Float,
    val sizeDp: Float,
    val delay: Float,
    val vxNorm: Float,
    val vyNorm: Float,
    val driftAmp: Float,
    val driftFreq: Float,
    val accentWeight: Float
)

data class SampledParticle(
    val xNorm: Float,
    val yNorm: Float,
    val alpha: Float,
    val scale: Float
)

object TaskDissolveEngine {
    const val DEFAULT_DURATION_MS = 420L

    fun generateDustParticles(
        seed: Int,
        count: Int = 56,
        kind: TaskDissolveKind
    ): List<DissolveParticle> {
        val isComplete = kind.isCompleteKind
        val rng = Random(seed.toLong() xor kind.ordinal.toLong().shl(32))
        return List(count) {
            val nx = 0.03f + rng.nextFloat() * 0.94f
            val ny = 0.08f + rng.nextFloat() * 0.84f
            val baseWave = if (isComplete) nx else (1f - nx)
            val delay = (baseWave * 0.34f + rng.nextFloat() * 0.14f).coerceIn(0f, 0.48f)
            val vx = if (isComplete) {
                0.08f + rng.nextFloat() * 0.22f
            } else {
                -0.24f + rng.nextFloat() * 0.30f
            }
            val vy = if (isComplete) {
                -(0.32f + rng.nextFloat() * 0.55f)
            } else {
                0.18f + rng.nextFloat() * 0.48f
            }
            DissolveParticle(
                nx = nx,
                ny = ny,
                sizeDp = 1.8f + rng.nextFloat() * 2.2f,
                delay = delay,
                vxNorm = vx,
                vyNorm = vy,
                driftAmp = 0.012f + rng.nextFloat() * 0.022f,
                driftFreq = (PI.toFloat() * (1.2f + rng.nextFloat() * 1.8f)),
                accentWeight = 0.20f + rng.nextFloat() * 0.70f
            )
        }
    }

    fun sampleCardContentAlpha(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return ((0.50f - p) / 0.50f).coerceIn(0f, 1f)
    }

    fun sampleParticle(p: DissolveParticle, progress: Float): SampledParticle {
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped <= p.delay) {
            return SampledParticle(xNorm = p.nx, yNorm = p.ny, alpha = 0f, scale = 1f)
        }
        val span = (1f - p.delay).coerceAtLeast(0.15f)
        val localT = ((clamped - p.delay) / span).coerceIn(0f, 1f)
        val alpha = if (localT < 0.14f) {
            (localT / 0.14f).coerceIn(0f, 1f)
        } else {
            val outT = ((localT - 0.14f) / 0.86f).coerceIn(0f, 1f)
            (1f - outT).pow(1.6f)
        }
        val easeOut = 1f - (1f - localT) * (1f - localT)
        val wave = sin(localT * p.driftFreq) * p.driftAmp
        return SampledParticle(
            xNorm = p.nx + p.vxNorm * easeOut + wave,
            yNorm = p.ny + p.vyNorm * easeOut,
            alpha = alpha,
            scale = (1f - 0.72f * localT).coerceIn(0.25f, 1f)
        )
    }
}

@Composable
fun TaskDissolveContainer(
    dissolveKind: TaskDissolveKind?,
    seedKey: String,
    baseColor: Color,
    accentColor: Color,
    onDissolveFinished: () -> Unit,
    modifier: Modifier = Modifier,
    useExternalHost: Boolean = false,
    content: @Composable () -> Unit
) {
    val activeKind = dissolveKind
    val particles = remember(activeKind, seedKey, useExternalHost) {
        if (activeKind == null || useExternalHost) emptyList()
        else TaskDissolveEngine.generateDustParticles(seed = seedKey.hashCode(), kind = activeKind)
    }
    val durationMs = when {
        activeKind != null && useExternalHost && activeKind == TaskDissolveKind.PIXEL_SMOKE -> 250
        activeKind != null && useExternalHost && activeKind == TaskDissolveKind.PIXEL_BURN -> 330
        else -> TaskDissolveEngine.DEFAULT_DURATION_MS.toInt()
    }
    val progress = remember(activeKind, seedKey) { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onDissolveFinished)

    LaunchedEffect(activeKind, seedKey) {
        if (activeKind == null) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = durationMs,
                easing = LinearEasing
            )
        )
        latestOnFinished()
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier.graphicsLayer {
                if (activeKind != null) {
                    val p = progress.value
                    alpha = if (useExternalHost && activeKind == TaskDissolveKind.PIXEL_BURN) {
                        if (p < 0.26f) 1f else (1f - (p - 0.26f) / 0.56f).coerceIn(0f, 1f)
                    } else {
                        TaskDissolveEngine.sampleCardContentAlpha(p)
                    }
                    val shrink = 1f - 0.04f * p
                    scaleX = shrink
                    scaleY = shrink
                } else {
                    alpha = 1f
                    scaleX = 1f
                    scaleY = 1f
                }
            }
        ) {
            content()
        }

        if (activeKind != null && !useExternalHost) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val p = progress.value
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                for (i in particles.indices) {
                    val particle = particles[i]
                    val sampled = TaskDissolveEngine.sampleParticle(particle, p)
                    if (sampled.alpha <= 0.01f) continue

                    val pxSize = particle.sizeDp.dp.toPx() * sampled.scale
                    val cx = sampled.xNorm * w
                    val cy = sampled.yNorm * h
                    val moteColor = lerp(baseColor, accentColor, particle.accentWeight)
                        .copy(alpha = sampled.alpha)
                    val radius = pxSize * 0.35f
                    drawRoundRect(
                        color = moteColor,
                        topLeft = Offset(cx - pxSize * 0.5f, cy - pxSize * 0.5f),
                        size = Size(pxSize, pxSize),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
        }
    }
}

/**
 * Hardware-accelerated View overlay drawing deterministic dust motes or 16-bit smoke/burn VFX
 * for floating bubble task rows with zero per-frame allocations inside [onDraw].
 */
class TaskDissolveOverlayView(context: Context) : View(context) {
    init {
        isClickable = false
        isFocusable = false
    }

    private val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    private val pixelPaint = AndroidPaint().apply {
        style = AndroidPaint.Style.FILL
        isAntiAlias = false
    }
    private val drawRect = AndroidRectF()
    private val density = context.resources.displayMetrics.density
    private var originRect: AndroidRectF? = null

    private var activeKind: TaskDissolveKind = TaskDissolveKind.DUST_COMPLETE
    private var activeSeed: Int = 0
    private var particles: List<DissolveParticle> = emptyList()
    private var resolvedColors: IntArray = IntArray(0)

    // Pre-allocated randomized Pixel Burn & Pixel Smoke parameters
    private val pocketCount = 5
    private val pocketNx = FloatArray(pocketCount)
    private val pocketNy = FloatArray(pocketCount)
    private val pocketDelay = FloatArray(pocketCount)

    private val ashCount = 34
    private val ashNx = FloatArray(ashCount)
    private val ashNy = FloatArray(ashCount)
    private val ashVx = FloatArray(ashCount)
    private val ashVy = FloatArray(ashCount)
    private val ashDelay = FloatArray(ashCount)
    private val ashEmber = BooleanArray(ashCount)

    private val smokePuffCount = 9
    private val puffNx = FloatArray(smokePuffCount)
    private val puffRxScale = FloatArray(smokePuffCount)
    private val puffSpeed = FloatArray(smokePuffCount)
    private val puffDrift = FloatArray(smokePuffCount)
    private val puffDelay = FloatArray(smokePuffCount)

    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    fun configure(
        seed: Int,
        kind: TaskDissolveKind,
        baseColor: Int,
        accentColor: Int,
        originRect: AndroidRectF? = null
    ) {
        this.originRect = originRect
        activeKind = kind
        activeSeed = seed
        if (kind == TaskDissolveKind.DUST_COMPLETE || kind == TaskDissolveKind.DUST_CANCEL) {
            val list = TaskDissolveEngine.generateDustParticles(seed = seed, kind = kind)
            particles = list
            val br = android.graphics.Color.red(baseColor)
            val bg = android.graphics.Color.green(baseColor)
            val bb = android.graphics.Color.blue(baseColor)
            val ar = android.graphics.Color.red(accentColor)
            val ag = android.graphics.Color.green(accentColor)
            val ab = android.graphics.Color.blue(accentColor)

            resolvedColors = IntArray(list.size) { idx ->
                val t = list[idx].accentWeight
                val r = (br + (ar - br) * t).toInt().coerceIn(0, 255)
                val g = (bg + (ag - bg) * t).toInt().coerceIn(0, 255)
                val b = (bb + (ab - bb) * t).toInt().coerceIn(0, 255)
                android.graphics.Color.rgb(r, g, b)
            }
        } else {
            particles = emptyList()
            val rng = Random(seed.toLong() xor kind.ordinal.toLong().shl(32))
            if (kind == TaskDissolveKind.PIXEL_BURN) {
                for (i in 0 until pocketCount) {
                    val base = (i + 0.5f) / pocketCount
                    pocketNx[i] = (base + (rng.nextFloat() - 0.5f) * 0.14f).coerceIn(0.08f, 0.92f)
                    pocketNy[i] = 0.22f + rng.nextFloat() * 0.56f
                    pocketDelay[i] = rng.nextFloat() * 0.12f
                }
                for (i in 0 until ashCount) {
                    ashNx[i] = 0.04f + rng.nextFloat() * 0.92f
                    ashNy[i] = 0.12f + rng.nextFloat() * 0.78f
                    ashVx[i] = (rng.nextFloat() - 0.5f) * 70f * density
                    ashVy[i] = (140f + rng.nextFloat() * 160f) * density
                    ashDelay[i] = rng.nextFloat() * 0.22f
                    ashEmber[i] = rng.nextFloat() < 0.24f
                }
            } else {
                for (i in 0 until smokePuffCount) {
                    puffNx[i] = 0.08f + (i / max(1, smokePuffCount - 1).toFloat()) * 0.84f + (rng.nextFloat() - 0.5f) * 0.10f
                    puffRxScale[i] = 0.75f + rng.nextFloat() * 0.52f
                    puffSpeed[i] = (140f + rng.nextFloat() * 110f) * density
                    puffDrift[i] = (rng.nextFloat() - 0.5f) * 56f * density
                    puffDelay[i] = rng.nextFloat() * 0.12f
                }
            }
        }
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        val viewW = width.toFloat()
        val viewH = height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        val ox = originRect?.left ?: 0f
        val oy = originRect?.top ?: 0f
        val w = originRect?.width() ?: viewW
        val h = originRect?.height() ?: viewH
        if (w <= 0f || h <= 0f) return

        when (activeKind) {
            TaskDissolveKind.DUST_COMPLETE, TaskDissolveKind.DUST_CANCEL -> {
                val list = particles
                if (list.isEmpty()) return
                val p = progress
                for (i in list.indices) {
                    val particle = list[i]
                    val sampled = TaskDissolveEngine.sampleParticle(particle, p)
                    if (sampled.alpha <= 0.01f) continue

                    val pxSize = particle.sizeDp * density * sampled.scale
                    val half = pxSize * 0.5f
                    val cx = ox + sampled.xNorm * w
                    val cy = oy + sampled.yNorm * h
                    drawRect.set(cx - half, cy - half, cx + half, cy + half)
                    paint.color = resolvedColors[i]
                    paint.alpha = (sampled.alpha * 255f).toInt().coerceIn(0, 255)
                    val radius = pxSize * 0.35f
                    canvas.drawRoundRect(drawRect, radius, radius, paint)
                }
            }

            TaskDissolveKind.PIXEL_SMOKE -> {
                val t = progress
                val step = max(2f, (2.6f * density).roundToInt().toFloat())
                val fadeAlpha = if (t > 0.74f) ((1f - t) / 0.26f).coerceIn(0f, 1f) else 1f
                if (fadeAlpha <= 0.02f) return
                val aInt = (fadeAlpha * 238f).toInt().coerceIn(0, 255)
                for (i in 0 until smokePuffCount) {
                    val lt = ((t - puffDelay[i]) / max(0.2f, 1f - puffDelay[i])).coerceIn(0f, 1f)
                    if (lt <= 0f) continue
                    val cx = ox + puffNx[i] * w + puffDrift[i] * lt
                    val cy = oy + h * 0.52f - puffSpeed[i] * lt
                    val rad = (13f + lt * 16f) * density * puffRxScale[i]
                    drawSteppedBubblePuff(canvas, cx, cy, rad, step, aInt)
                }
            }

            TaskDissolveKind.PIXEL_BURN -> {
                val t = progress
                val step = max(2f, (2.4f * density).roundToInt().toFloat())
                val maxDist = max(w * 0.44f, h * 0.85f)
                var py = 0f
                while (py < h) {
                    var px = 0f
                    while (px < w) {
                        var maxB = -999f
                        for (i in 0 until pocketCount) {
                            val lp = max(0f, t - pocketDelay[i])
                            val dist = hypot((px - pocketNx[i] * w) * 0.86f, (py - pocketNy[i] * h) * 1.12f)
                            val n = (sin(px * 0.14f + py * 0.09f + activeSeed * 0.01f) * 0.45f + cos(px * 0.31f - py * 0.21f) * 0.30f) * 9f * density
                            val v = lp * maxDist - dist + n
                            if (v > maxB) maxB = v
                        }
                        val band = maxB / density
                        when {
                            band in 2f..5.5f -> {
                                pixelPaint.color = 0xFFFEF08A.toInt()
                                pixelPaint.alpha = 255
                                canvas.drawRect(ox + px, oy + py, ox + px + step, oy + py + step, pixelPaint)
                            }
                            band in -1.5f..2f -> {
                                pixelPaint.color = 0xFFF97316.toInt()
                                pixelPaint.alpha = 255
                                canvas.drawRect(ox + px, oy + py, ox + px + step, oy + py + step, pixelPaint)
                            }
                            band in -5.5f..-1.5f -> {
                                pixelPaint.color = 0xFF292524.toInt()
                                pixelPaint.alpha = 230
                                canvas.drawRect(ox + px, oy + py, ox + px + step, oy + py + step, pixelPaint)
                            }
                        }
                        px += step
                    }
                    py += step
                }
                for (i in 0 until ashCount) {
                    val lt = ((t - ashDelay[i]) / max(0.2f, 1f - ashDelay[i])).coerceIn(0f, 1f)
                    if (lt <= 0f) continue
                    val fx = floor((ox + ashNx[i] * w + ashVx[i] * lt + sin(lt * 10f + i) * 7f * density) / step) * step
                    val fy = floor((oy + ashNy[i] * h + ashVy[i] * lt) / step) * step
                    val aInt = ((1f - lt * 0.65f) * 245f).toInt().coerceIn(0, 255)
                    pixelPaint.color = if (ashEmber[i]) 0xFFFB923C.toInt() else 0xFF27272A.toInt()
                    pixelPaint.alpha = aInt
                    canvas.drawRect(fx, fy, fx + step * 1.4f, fy + step, pixelPaint)
                }
            }
        }
    }

    private fun drawSteppedBubblePuff(
        canvas: AndroidCanvas,
        cx: Float,
        cy: Float,
        r: Float,
        step: Float,
        alphaInt: Int
    ) {
        val rx = r
        val ry = r * 0.78f
        val left = floor((cx - rx) / step) * step
        val right = floor((cx + rx) / step) * step
        val top = floor((cy - ry) / step) * step
        val bot = floor((cy + ry) / step) * step
        var y = top
        while (y <= bot) {
            val dy = (y - cy) / ry
            var x = left
            while (x <= right) {
                val dx = (x - cx) / rx
                val d2 = dx * dx + dy * dy
                if (d2 <= 1f) {
                    pixelPaint.color = when {
                        d2 > 0.72f -> if (dy > 0.25f) 0xFFCBD5E1.toInt() else 0xFFE0F2FE.toInt()
                        dy > 0.35f -> 0xFFCBD5E1.toInt()
                        else -> 0xFFFFFFFF.toInt()
                    }
                    pixelPaint.alpha = alphaInt
                    canvas.drawRect(x, y, x + step, y + step, pixelPaint)
                }
                x += step
            }
            y += step
        }
    }
}

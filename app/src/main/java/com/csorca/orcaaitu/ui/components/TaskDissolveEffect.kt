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
import kotlin.math.pow
import kotlin.math.sin

enum class TaskDissolveKind {
    DUST_COMPLETE,
    DUST_CANCEL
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
        val rng = Random(seed.toLong() xor kind.ordinal.toLong().shl(32))
        return List(count) {
            val nx = 0.03f + rng.nextFloat() * 0.94f
            val ny = 0.08f + rng.nextFloat() * 0.84f
            val baseWave = if (kind == TaskDissolveKind.DUST_COMPLETE) nx else (1f - nx)
            val delay = (baseWave * 0.34f + rng.nextFloat() * 0.14f).coerceIn(0f, 0.48f)
            val vx = if (kind == TaskDissolveKind.DUST_COMPLETE) {
                0.08f + rng.nextFloat() * 0.22f
            } else {
                -0.24f + rng.nextFloat() * 0.30f
            }
            val vy = if (kind == TaskDissolveKind.DUST_COMPLETE) {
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
    content: @Composable () -> Unit
) {
    if (dissolveKind == null) {
        Box(modifier = modifier) {
            content()
        }
        return
    }

    val particles = remember(dissolveKind, seedKey) {
        TaskDissolveEngine.generateDustParticles(seed = seedKey.hashCode(), kind = dissolveKind)
    }
    val progress = remember(dissolveKind, seedKey) { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onDissolveFinished)

    LaunchedEffect(dissolveKind, seedKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = TaskDissolveEngine.DEFAULT_DURATION_MS.toInt(),
                easing = LinearEasing
            )
        )
        latestOnFinished()
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value
                alpha = TaskDissolveEngine.sampleCardContentAlpha(p)
                val shrink = 1f - 0.04f * p
                scaleX = shrink
                scaleY = shrink
            }
        ) {
            content()
        }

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

/**
 * Hardware-accelerated View overlay drawing deterministic dust motes for floating bubble task rows
 * with zero per-frame allocations inside [onDraw].
 */
class TaskDissolveOverlayView(context: Context) : View(context) {
    private val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    private val drawRect = AndroidRectF()
    private val density = context.resources.displayMetrics.density

    private var particles: List<DissolveParticle> = emptyList()
    private var resolvedColors: IntArray = IntArray(0)

    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    fun configure(seed: Int, kind: TaskDissolveKind, baseColor: Int, accentColor: Int) {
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
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        val list = particles
        if (list.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val p = progress
        for (i in list.indices) {
            val particle = list[i]
            val sampled = TaskDissolveEngine.sampleParticle(particle, p)
            if (sampled.alpha <= 0.01f) continue

            val pxSize = particle.sizeDp * density * sampled.scale
            val half = pxSize * 0.5f
            val cx = sampled.xNorm * w
            val cy = sampled.yNorm * h
            drawRect.set(cx - half, cy - half, cx + half, cy + half)
            paint.color = resolvedColors[i]
            paint.alpha = (sampled.alpha * 255f).toInt().coerceIn(0, 255)
            val radius = pxSize * 0.35f
            canvas.drawRoundRect(drawRect, radius, radius, paint)
        }
    }
}

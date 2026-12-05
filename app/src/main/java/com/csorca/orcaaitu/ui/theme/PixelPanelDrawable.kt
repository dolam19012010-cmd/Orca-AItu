package com.csorca.orcaaitu.ui.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.csorca.orcaaitu.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object BubblePixelStyleHelper {
    @Volatile
    private var cachedRegular: Typeface? = null
    @Volatile
    private var cachedBold: Typeface? = null

    fun computeStepPx(context: Context): Float {
        val density = context.resources.displayMetrics.density
        return max(2f, (1.8f * max(1f, density)).roundToInt().toFloat())
    }

    fun dpToPx(context: Context, dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    fun getVt323Typeface(context: Context, bold: Boolean): Typeface? {
        var reg = cachedRegular
        if (reg == null) {
            synchronized(this) {
                reg = cachedRegular
                if (reg == null) {
                    reg = try {
                        ResourcesCompat.getFont(context.applicationContext, R.font.vt323_regular)
                    } catch (_: Throwable) {
                        null
                    }
                    if (reg != null) {
                        cachedRegular = reg
                        cachedBold = Typeface.create(reg, Typeface.BOLD)
                    }
                }
            }
        }
        return if (bold) (cachedBold ?: reg) else reg
    }

    fun applyBubbleTypography(view: View?, context: Context, isPixelNature: Boolean) {
        if (view == null) return
        if (view is TextView) {
            val isBold = view.typeface?.isBold == true
            val target = if (isPixelNature) {
                getVt323Typeface(context, bold = isBold) ?: if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            } else {
                if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            if (view.typeface !== target) {
                view.typeface = target
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyBubbleTypography(view.getChildAt(i), context, isPixelNature)
            }
        }
    }

    /**
     * Populates [outPath] with a 16-bit stepped staircase pixel bevel rectangle inside [l..r, t..b].
     */
    fun buildSteppedPixelPath(
        outPath: Path,
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        stepPx: Float,
        cornerSteps: Int
    ) {
        outPath.reset()
        val w = r - l
        val h = b - t
        if (w <= 0f || h <= 0f) return

        val s = max(1f, stepPx)
        val steps = if (cornerSteps >= 2 && w >= s * 6f && h >= s * 6f) {
            2
        } else if (cornerSteps >= 1 && w >= s * 3f && h >= s * 3f) {
            1
        } else {
            0
        }

        if (steps == 0) {
            outPath.addRect(l, t, r, b, Path.Direction.CW)
            return
        }

        if (steps == 1) {
            outPath.moveTo(l + s, t)
            outPath.lineTo(r - s, t)
            outPath.lineTo(r - s, t + s)
            outPath.lineTo(r, t + s)
            outPath.lineTo(r, b - s)
            outPath.lineTo(r - s, b - s)
            outPath.lineTo(r - s, b)
            outPath.lineTo(l + s, b)
            outPath.lineTo(l + s, b - s)
            outPath.lineTo(l, b - s)
            outPath.lineTo(l, t + s)
            outPath.lineTo(l + s, t + s)
            outPath.close()
        } else {
            val s2 = s * 2f
            outPath.moveTo(l + s2, t)
            outPath.lineTo(r - s2, t)
            outPath.lineTo(r - s2, t + s)
            outPath.lineTo(r - s, t + s)
            outPath.lineTo(r - s, t + s2)
            outPath.lineTo(r, t + s2)
            outPath.lineTo(r, b - s2)
            outPath.lineTo(r - s, b - s2)
            outPath.lineTo(r - s, b - s)
            outPath.lineTo(r - s2, b - s)
            outPath.lineTo(r - s2, b)
            outPath.lineTo(l + s2, b)
            outPath.lineTo(l + s2, b - s)
            outPath.lineTo(l + s, b - s)
            outPath.lineTo(l + s, b - s2)
            outPath.lineTo(l, b - s2)
            outPath.lineTo(l, t + s2)
            outPath.lineTo(l + s, t + s2)
            outPath.lineTo(l + s, t + s)
            outPath.lineTo(l + s2, t + s)
            outPath.close()
        }
    }

    fun createThemedBackground(
        context: Context,
        theme: BubbleThemeColors,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Int,
        strokeDp: Int = 1,
        subtle: Boolean = false
    ): Drawable {
        if (theme.isPixelNature) {
            val stepPx = computeStepPx(context)
            val cornerSteps = if (cornerDp >= 12) 2 else 1
            val strokePx = if (strokeDp > 0) dpToPx(context, strokeDp).coerceAtLeast(1).toFloat() else 0f
            return PixelPanelDrawable(
                fillColor = fillColor,
                strokeColor = strokeColor,
                stepPx = stepPx,
                cornerSteps = cornerSteps,
                strokeWidthPx = strokePx,
                subtle = subtle
            )
        }
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dpToPx(context, cornerDp).toFloat()
            if (strokeDp > 0) {
                setStroke(dpToPx(context, strokeDp).coerceAtLeast(1), strokeColor)
            }
        }
    }

    fun setThemedFillAndStroke(drawable: Drawable?, fillColor: Int, strokeWidthPx: Int, strokeColor: Int) {
        when (drawable) {
            is PixelPanelDrawable -> drawable.setFillAndStroke(fillColor, strokeColor, strokeWidthPx.toFloat())
            is GradientDrawable -> {
                drawable.setColor(fillColor)
                drawable.setStroke(strokeWidthPx, strokeColor)
            }
        }
    }
}

/**
 * Zero-allocation 16-bit stepped staircase pixel panel drawable for floating bubble surfaces.
 */
internal class PixelPanelDrawable(
    fillColor: Int,
    strokeColor: Int,
    private val stepPx: Float,
    private val cornerSteps: Int = 2,
    private var strokeWidthPx: Float = 2f,
    private val subtle: Boolean = false
) : Drawable() {
    private val fillPaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        color = strokeColor
    }
    private val highlightPaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
        color = if (subtle) 0x70FFFFFF else 0xB8FFFFFF.toInt()
    }
    private val fillPath = Path()
    private val strokePath = Path()
    private var hlLeft = 0f
    private var hlTop = 0f
    private var hlRight = 0f
    private var hlBottom = 0f
    private var hasHighlight = false

    fun setFillAndStroke(fillColor: Int, strokeColor: Int, strokePx: Float = strokeWidthPx) {
        fillPaint.color = fillColor
        strokePaint.color = strokeColor
        strokeWidthPx = strokePx
        strokePaint.strokeWidth = strokePx
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        BubblePixelStyleHelper.buildSteppedPixelPath(fillPath, l, t, r, b, stepPx, cornerSteps)
        val half = strokeWidthPx * 0.5f
        BubblePixelStyleHelper.buildSteppedPixelPath(
            strokePath,
            l + half,
            t + half,
            r - half,
            b - half,
            stepPx,
            cornerSteps
        )
        val insetX = stepPx * (if (cornerSteps >= 2) 2.5f else 1.5f)
        hlLeft = l + insetX
        hlRight = r - insetX
        hlTop = t + max(1f, strokeWidthPx)
        hlBottom = min(b, hlTop + max(1f, stepPx * 0.5f))
        hasHighlight = (hlRight - hlLeft) > stepPx * 2f && (b - t) > stepPx * 4f
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(fillPath, fillPaint)
        if (hasHighlight) {
            canvas.drawRect(hlLeft, hlTop, hlRight, hlBottom, highlightPaint)
        }
        if (strokeWidthPx > 0f) {
            canvas.drawPath(strokePath, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

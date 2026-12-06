package com.csorca.orcaaitu.ui.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.ui.components.PixelTaskVisualState
import com.csorca.orcaaitu.ui.components.computePixelPanelStepPx
import com.csorca.orcaaitu.ui.components.resolvePixelPanelCornerArcDists
import com.csorca.orcaaitu.ui.components.roundedRectBorderPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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
            val density = context.resources.displayMetrics.density
            val effectiveCornerDp = when {
                cornerDp >= 20 -> 14
                cornerDp >= 10 -> 6
                cornerDp > 0 -> 4
                else -> 0
            }
            if (effectiveCornerDp >= 4 && strokeDp > 0) {
                return PixelPanelRimDrawable(
                    fillColor = fillColor,
                    accentColor = strokeColor,
                    cornerRadiusPx = dpToPx(context, effectiveCornerDp).toFloat(),
                    density = density,
                    subtle = subtle
                )
            }
            val stepPx = computeStepPx(context)
            val cornerSteps = if (effectiveCornerDp >= 12) 2 else 1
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

    fun makePixelIconLabel(
        context: Context,
        kind: com.csorca.orcaaitu.ui.components.AituIconKind,
        tintArgb: Int,
        label: String = "",
        sizeDp: Int = 12,
        active: Boolean = true
    ): CharSequence {
        val drawable = com.csorca.orcaaitu.ui.components.createPixelArtIconDrawable(
            context = context,
            kind = kind,
            tintArgb = tintArgb,
            sizeDp = sizeDp,
            active = active
        )
        val prefix = if (label.isEmpty()) "\uFFFC" else "\uFFFC "
        return android.text.SpannableString(prefix + label).apply {
            setSpan(
                CenteredPixelDrawableSpan(drawable),
                0,
                1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    fun createTaskCardBackground(
        context: Context,
        theme: BubbleThemeColors,
        visualState: PixelTaskVisualState,
        seed: Int,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Int = 10,
        strokeDp: Int = 1
    ): Drawable {
        if (theme.isPixelNature) {
            val density = context.resources.displayMetrics.density
            return PixelTaskFrameDrawable(
                visualState = visualState,
                seed = seed,
                fillColor = fillColor,
                cornerRadiusPx = dpToPx(context, cornerDp).toFloat(),
                density = density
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

    fun setTaskCardStateAndFill(
        drawable: Drawable?,
        visualState: PixelTaskVisualState,
        fillColor: Int,
        strokeWidthPx: Int,
        strokeColor: Int
    ) {
        when (drawable) {
            is PixelTaskFrameDrawable -> drawable.setStateAndFill(visualState, fillColor)
            is PixelPanelRimDrawable -> drawable.setFillAndAccent(fillColor, strokeColor)
            is PixelPanelDrawable -> drawable.setFillAndStroke(fillColor, strokeColor, strokeWidthPx.toFloat())
            is GradientDrawable -> {
                drawable.setColor(fillColor)
                drawable.setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    fun setThemedFillAndStroke(drawable: Drawable?, fillColor: Int, strokeWidthPx: Int, strokeColor: Int) {
        when (drawable) {
            is PixelPanelRimDrawable -> drawable.setFillAndAccent(fillColor, strokeColor)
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

private class CenteredPixelDrawableSpan(
    private val drawable: Drawable
) : android.text.style.ReplacementSpan() {
    private val cachedFm = Paint.FontMetricsInt()

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val dBounds = drawable.bounds
        val dw = if (dBounds.width() > 0) dBounds.width() else drawable.intrinsicWidth.coerceAtLeast(1)
        val dh = if (dBounds.height() > 0) dBounds.height() else drawable.intrinsicHeight.coerceAtLeast(1)
        if (fm != null) {
            paint.getFontMetricsInt(cachedFm)
            val center = (cachedFm.ascent + cachedFm.descent) / 2
            val half = dh / 2
            val newTop = min(cachedFm.top, center - half)
            val newBottom = max(cachedFm.bottom, center + half)
            fm.ascent = min(cachedFm.ascent, center - half)
            fm.descent = max(cachedFm.descent, center + half)
            fm.top = newTop
            fm.bottom = newBottom
        }
        return dw
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val dBounds = drawable.bounds
        val dw = if (dBounds.width() > 0) dBounds.width() else drawable.intrinsicWidth.coerceAtLeast(1)
        val dh = if (dBounds.height() > 0) dBounds.height() else drawable.intrinsicHeight.coerceAtLeast(1)
        paint.getFontMetricsInt(cachedFm)
        val lineCenterY = y + (cachedFm.ascent + cachedFm.descent) * 0.5f
        val transY = lineCenterY - dh * 0.5f
        canvas.save()
        canvas.translate(x, transY)
        drawable.setBounds(0, 0, dw, dh)
        drawable.draw(canvas)
        canvas.restore()
    }
}

internal class PixelRectBatch {
    private var coords = FloatArray(128)
    private var colors = IntArray(32)
    var count = 0
        private set

    fun clear() {
        count = 0
    }

    fun addQuantized(x: Float, y: Float, wPx: Float, hPx: Float, step: Float, color: Int) {
        val qx = floor(x / step) * step
        val qy = floor(y / step) * step
        if (count >= colors.size) {
            colors = colors.copyOf(colors.size * 2)
            coords = coords.copyOf(coords.size * 2)
        }
        val ci = count * 4
        coords[ci] = qx
        coords[ci + 1] = qy
        coords[ci + 2] = qx + wPx
        coords[ci + 3] = qy + hPx
        colors[count] = color
        count++
    }

    fun drawAll(canvas: Canvas, paint: Paint) {
        for (i in 0 until count) {
            val ci = i * 4
            paint.color = colors[i]
            canvas.drawRect(coords[ci], coords[ci + 1], coords[ci + 2], coords[ci + 3], paint)
        }
    }
}

/**
 * Native Android [Drawable] mirror of Compose `pixelPanelFrame`:
 * sunlit sage rim, top highlight strip, bottom shadow strip, and corner pixel studs.
 * Precomputes geometry in [onBoundsChange] for zero-allocation [draw].
 */
internal class PixelPanelRimDrawable(
    fillColor: Int,
    private var accentColor: Int,
    private val cornerRadiusPx: Float,
    density: Float,
    private val subtle: Boolean
) : Drawable() {
    private val step = computePixelPanelStepPx(density)
    private val rimWidth = (if (subtle) 1.15f else 1.4f) * density
    private val rimColor = if (subtle) 0x9A558B65.toInt() else 0xCC3E734E.toInt()
    private val topHlColor = if (subtle) 0x96FFFFFF.toInt() else 0xD0FFFFFF.toInt()
    private val botShColor = if (subtle) 0x282D5A36 else 0x402D5A36
    private val studDark = if (subtle) 0xA64A7C59.toInt() else 0xFF2D5A36.toInt()
    private val studLight = if (subtle) 0xB8BAE6FD.toInt() else 0xFFBAE6FD.toInt()
    private val leafLight = 0xFF86C465.toInt()
    private val leafMid = 0xCC4A8B4B.toInt()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = rimWidth
        color = rimColor
    }
    private val rectPaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val bodyRect = RectF()
    private var effCorner = cornerRadiusPx
    private val batch = PixelRectBatch()
    private var hasStrips = false
    private val topStrip = RectF()
    private val botStrip = RectF()

    fun setFillAndAccent(fillColor: Int, newAccentColor: Int) {
        fillPaint.color = fillColor
        if (accentColor != newAccentColor) {
            accentColor = newAccentColor
            rebuildDecorations()
        }
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildDecorations()
    }

    private fun rebuildDecorations() {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        batch.clear()
        if (w <= 0f || h <= 0f) {
            hasStrips = false
            return
        }
        val ox = b.left.toFloat()
        val oy = b.top.toFloat()
        bodyRect.set(ox, oy, ox + w, oy + h)
        effCorner = cornerRadiusPx.coerceIn(0f, min(w * 0.45f, h * 0.45f))

        val insetX = max(effCorner + step, step * 4f)
        val stripW = w - insetX * 2f
        hasStrips = stripW > step * 2f
        if (hasStrips) {
            topStrip.set(ox + insetX, oy + step * 0.45f, ox + insetX + stripW, oy + step)
            botStrip.set(ox + insetX, oy + h - step, ox + insetX + stripW, oy + h - step * 0.45f)
        }

        val d = resolvePixelPanelCornerArcDists(w, h, effCorner)
        val c0 = roundedRectBorderPoint(w, h, effCorner, d[0])
        val c1 = roundedRectBorderPoint(w, h, effCorner, d[1])
        val c2 = roundedRectBorderPoint(w, h, effCorner, d[2])
        val c3 = roundedRectBorderPoint(w, h, effCorner, d[3])

        batch.addQuantized(ox + c0.x - step * 0.5f, oy + c0.y - step * 0.5f, step, step, step, studDark)
        batch.addQuantized(ox + c0.x - c0.nx * step - step * 0.5f, oy + c0.y - c0.ny * step - step * 0.5f, step, step, step, studLight)
        batch.addQuantized(ox + c1.x - step * 0.5f, oy + c1.y - step * 0.5f, step, step, step, studDark)
        batch.addQuantized(ox + c1.x - c1.nx * step - step * 0.5f, oy + c1.y - c1.ny * step - step * 0.5f, step, step, step, studLight)
        batch.addQuantized(ox + c2.x - step * 0.5f, oy + c2.y - step * 0.5f, step, step, step, studDark)
        batch.addQuantized(ox + c3.x - step * 0.5f, oy + c3.y - step * 0.5f, step, step, step, studDark)

        if (!subtle) {
            val trAccent = (0xC7 shl 24) or (accentColor and 0x00FFFFFF)
            batch.addQuantized(ox + c1.x - step * 2f, oy + c1.y - step * 1.4f, step, step, step, trAccent)
            batch.addQuantized(ox + c1.x - step, oy + c1.y - step * 1.4f, step, step, step, leafLight)
            batch.addQuantized(ox + c3.x + step, oy + c3.y + step * 0.4f, step, step, step, leafMid)
        }
    }

    override fun draw(canvas: Canvas) {
        if (bodyRect.isEmpty) return
        canvas.drawRoundRect(bodyRect, effCorner, effCorner, fillPaint)
        canvas.drawRoundRect(bodyRect, effCorner, effCorner, rimPaint)
        if (hasStrips) {
            rectPaint.color = topHlColor
            canvas.drawRect(topStrip, rectPaint)
            rectPaint.color = botShColor
            canvas.drawRect(botStrip, rectPaint)
        }
        batch.drawAll(canvas, rectPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        rimPaint.alpha = alpha
        rectPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        rectPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Native Android [Drawable] mirror of Compose `pixelTaskCardFrame`:
 * renders the exact 4 Pixel Nature organic border states (`UPCOMING` sprouts,
 * `IMMINENT` woody vine + leaves + wildflowers, `COMPLETED` moss + mushrooms,
 * `CANCELLED` cracked stone notches + chips) with zero per-draw allocations.
 */
internal class PixelTaskFrameDrawable(
    private var visualState: PixelTaskVisualState,
    private val seed: Int,
    fillColor: Int,
    private val cornerRadiusPx: Float,
    private val density: Float
) : Drawable() {
    companion object {
        private val LEAF_YOUNG_R = arrayOf("..LL.", ".LMM.", "DMM..", ".D...")
        private val LEAF_YOUNG_L = arrayOf(".LL..", ".MML.", "..MMD", "...D.")
        private val LEAF_MATURE_UR = arrayOf("...LLL.", ".LLMMMD", "DDMMM..", "DD.....")
        private val LEAF_MATURE_DL = arrayOf(".....DD", "..MMMDD", "DMMMLL.", ".LLL...")
        private val LEAF_MATURE_DIAG = arrayOf("..LL..", ".LMMD.", "DMMMD.", ".DDD..")

        private const val COL_YOUNG_D = 0xFF3D9956.toInt()
        private const val COL_YOUNG_M = 0xFF68C97E.toInt()
        private const val COL_YOUNG_L = 0xFFBCEF92.toInt()
        private const val COL_TENDRIL = 0xFF92E39B.toInt()

        private const val COL_LEAF_D = 0xFF2D5A36.toInt()
        private const val COL_LEAF_M = 0xFF4A8B4B.toInt()
        private const val COL_LEAF_L = 0xFF86C465.toInt()

        private const val COL_BARK_DARK = 0xFF4A3222.toInt()
        private const val COL_BARK_MID = 0xFF6E4B32.toInt()
        private const val COL_BARK_LIGHT = 0xFF966A47.toInt()
        private const val COL_BARK_ALT = 0xFF5C3D28.toInt()

        private const val COL_MOSS_3 = 0xFFA3C48A.toInt()
        private const val COL_MOSS_2 = 0xFF6B9464.toInt()
        private const val COL_MOSS_1 = 0xFF48704F.toInt()
        private const val COL_MOSS_0 = 0xFF2F523A.toInt()
        private const val COL_MOSS_RIM_B = 0xFF9BB87E.toInt()
        private const val COL_MOSS_DK_B = 0xFF3E6548.toInt()

        private const val COL_STONE_DARK = 0xFF1E293B.toInt()
        private const val COL_STONE_MID = 0xFF475569.toInt()
        private const val COL_STONE_EDGE = 0xFF334155.toInt()
        private const val COL_STONE_LIGHT = 0xFFCBD5E1.toInt()
        private const val COL_STONE_TOP = 0xFFE2E8F0.toInt()
        private const val COL_STONE_ALT = 0xFF94A3B8.toInt()
        private const val COL_CRACK_DARK = 0x471E293B
        private const val COL_CRACK_LIGHT = 0x6BFFFFFF

        private const val COL_DEW_SKY = 0xFFBAE6FD.toInt()
        private const val COL_MUSH_STEM = 0xFFE7E5E4.toInt()
    }

    private val p = computePixelPanelStepPx(density)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val rectPaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val bodyRect = RectF()
    private val batch = PixelRectBatch()

    fun setStateAndFill(state: PixelTaskVisualState, fillColor: Int) {
        fillPaint.color = fillColor
        if (visualState != state) {
            visualState = state
            rebuildFrame()
        }
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildFrame()
    }

    private fun rebuildFrame() {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        batch.clear()
        if (w <= 0f || h <= 0f) return
        val ox = b.left.toFloat()
        val oy = b.top.toFloat()
        bodyRect.set(ox, oy, ox + w, oy + h)

        val r = cornerRadiusPx
        when (visualState) {
            PixelTaskVisualState.UPCOMING -> {
                strokePaint.color = 0xD886EFAC.toInt()
                strokePaint.strokeWidth = 1.2f * density
                buildUpcomingSprouts(ox, oy, w, h, r)
            }
            PixelTaskVisualState.IMMINENT -> {
                strokePaint.color = 0xD64A8B4B.toInt()
                strokePaint.strokeWidth = 1.3f * density
                buildImminentWoodyVine(ox, oy, w, h, r)
            }
            PixelTaskVisualState.COMPLETED -> {
                strokePaint.color = 0xD86B9464.toInt()
                strokePaint.strokeWidth = 1.25f * density
                buildCompletedMoss(ox, oy, w, h, r)
            }
            PixelTaskVisualState.CANCELLED -> {
                strokePaint.color = 0xDA475569.toInt()
                strokePaint.strokeWidth = 1.6f * density
                buildCancelledInnerCracks(ox, oy, w, h)
                buildCancelledStoneNotches(ox, oy, w, h, r)
            }
        }
    }

    private fun stampLeaf(grid: Array<String>, ox: Float, oy: Float, colD: Int, colM: Int, colL: Int) {
        for (ry in grid.indices) {
            val row = grid[ry]
            for (rx in row.indices) {
                val col = when (row[rx]) {
                    'D' -> colD
                    'M' -> colM
                    'L' -> colL
                    else -> continue
                }
                batch.addQuantized(ox + rx * p, oy + ry * p, p, p, p, col)
            }
        }
    }

    private fun buildUpcomingSprouts(ox: Float, oy: Float, w: Float, h: Float, r: Float) {
        val cr = min(r, min(w * 0.5f, h * 0.5f))
        val straightTop = max(0f, w - 2f * cr)
        val arcLen = (PI.toFloat() * 0.5f) * cr
        val straightSide = max(0f, h - 2f * cr)
        val total = 2f * straightTop + 2f * straightSide + 4f * arcLen
        val halfFlip = if ((seed and 1) == 0) 0f else total * 0.5f
        val jitter = (((seed ushr 2) and 3) - 1.5f) * (p * 3f)
        val startD = halfFlip + straightTop * 0.66f + jitter
        val span = straightTop * 0.34f + arcLen + straightSide * 0.50f

        var d = 0f
        var idx = 0
        while (d <= span) {
            val pt = roundedRectBorderPoint(w, h, r, startD + d)
            val wave = sin(d * 0.14f) * (p * 0.6f)
            val px = ox + pt.x + pt.nx * (p * 0.3f + wave)
            val py = oy + pt.y + pt.ny * (p * 0.3f + wave)
            batch.addQuantized(px - p * 0.5f, py - p * 0.5f, p, p, p, if (idx % 3 == 0) COL_YOUNG_D else COL_YOUNG_M)
            d += p
            idx++
        }

        val pCurl = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.18f)
        val sign = if (halfFlip == 0f) 1f else -1f
        batch.addQuantized(ox + pCurl.x, oy + pCurl.y - sign * p, p, p, p, COL_TENDRIL)
        batch.addQuantized(ox + pCurl.x - p * sign, oy + pCurl.y - sign * 2f * p, p, p, p, COL_TENDRIL)
        batch.addQuantized(ox + pCurl.x - p * 2f * sign, oy + pCurl.y - sign * 2f * p, p, p, p, COL_TENDRIL)
        batch.addQuantized(ox + pCurl.x - p * 2f * sign, oy + pCurl.y - sign * p, p, p, p, COL_TENDRIL)

        val pLeaf1 = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.34f + arcLen * 0.35f)
        stampLeaf(LEAF_YOUNG_R, ox + pLeaf1.x - p, oy + pLeaf1.y - p * 3.5f, COL_YOUNG_D, COL_YOUNG_M, COL_YOUNG_L)
        val pLeaf2 = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.34f + arcLen + straightSide * 0.25f)
        stampLeaf(LEAF_YOUNG_L, ox + pLeaf2.x - p, oy + pLeaf2.y - p, COL_YOUNG_D, COL_YOUNG_M, COL_YOUNG_L)

        batch.addQuantized(ox + pLeaf1.x + p * 3f, oy + pLeaf1.y - p * 4.5f, p, p, p, COL_DEW_SKY)
        batch.addQuantized(ox + pLeaf1.x + p * 4f, oy + pLeaf1.y - p * 4.5f, p, p, p, 0xFFFFFFFF.toInt())
    }

    private fun buildImminentWoodyVine(ox: Float, oy: Float, w: Float, h: Float, r: Float) {
        val cr = min(r, min(w * 0.5f, h * 0.5f))
        val straightTop = max(0f, w - 2f * cr)
        val arcLen = (PI.toFloat() * 0.5f) * cr
        val straightSide = max(0f, h - 2f * cr)
        val total = 2f * straightTop + 2f * straightSide + 4f * arcLen

        val cornerBase = if ((seed and 1) == 0) 0f else total * 0.5f
        val shift = (((seed ushr 2) and 3) - 1) * (p * 3f)
        val startLeft = cornerBase + total - straightSide * 0.72f + shift
        val spanPrimary = straightSide * 0.72f + arcLen + straightTop * 0.44f

        var t = 0f
        var tick = 0
        while (t <= spanPrimary) {
            val pt = roundedRectBorderPoint(w, h, r, startLeft + t)
            val taper = 1f - (t / max(1f, spanPrimary)) * 0.45f
            val wiggle = sin(t * 0.13f) * (p * 0.55f)
            val bx = ox + pt.x + pt.nx * (p * 0.25f + wiggle) - p
            val by = oy + pt.y + pt.ny * (p * 0.25f + wiggle) - p
            val trunkSz = if (taper > 0.7f) p * 2f else p
            batch.addQuantized(bx, by, trunkSz, trunkSz, p, COL_BARK_DARK)
            batch.addQuantized(
                bx + if (pt.nx >= 0f) 0f else p,
                by,
                p,
                p,
                p,
                if (tick % 3 == 0) COL_BARK_LIGHT else COL_BARK_MID
            )
            t += p
            tick++
        }

        val startBR = cornerBase + straightTop + arcLen + straightSide * 0.45f - shift * 0.5f
        val spanBR = straightSide * 0.55f + arcLen + straightTop * 0.24f
        t = 0f
        tick = 0
        while (t <= spanBR) {
            val pt = roundedRectBorderPoint(w, h, r, startBR + t)
            val wiggle = cos(t * 0.14f) * (p * 0.45f)
            val bx = ox + pt.x + pt.nx * (p * 0.25f + wiggle) - p * 0.5f
            val by = oy + pt.y + pt.ny * (p * 0.25f + wiggle) - p * 0.5f
            batch.addQuantized(bx, by, p * 1.4f, p * 1.4f, p, if (tick % 3 == 0) COL_BARK_LIGHT else COL_BARK_ALT)
            t += p
            tick++
        }

        val leafStops = arrayOf(
            Triple(startLeft + straightSide * 0.20f, LEAF_MATURE_DIAG, floatArrayOf(-5f * p, -2f * p)),
            Triple(startLeft + straightSide * 0.55f, LEAF_MATURE_UR, floatArrayOf(-5.5f * p, -3f * p)),
            Triple(cornerBase + total - arcLen * 0.35f, LEAF_MATURE_UR, floatArrayOf(-2f * p, -4f * p)),
            Triple(cornerBase + straightTop * 0.12f, LEAF_MATURE_UR, floatArrayOf(-p, -3.5f * p)),
            Triple(cornerBase + straightTop * 0.28f, LEAF_MATURE_DL, floatArrayOf(-p, -0.5f * p)),
            Triple(cornerBase + straightTop * 0.40f, LEAF_YOUNG_R, floatArrayOf(-p, -3f * p)),
            Triple(startBR + straightSide * 0.32f, LEAF_MATURE_DIAG, floatArrayOf(-0.5f * p, -2f * p)),
            Triple(startBR + straightSide * 0.55f + arcLen * 0.55f, LEAF_MATURE_DL, floatArrayOf(-2f * p, -p))
        )
        for (i in leafStops.indices) {
            val (dist, sprite, off) = leafStops[i]
            val pt = roundedRectBorderPoint(w, h, r, dist)
            val isYoungAccent = (i == 5)
            stampLeaf(
                grid = sprite,
                ox = ox + pt.x + off[0],
                oy = oy + pt.y + off[1],
                colD = if (isYoungAccent) COL_YOUNG_D else COL_LEAF_D,
                colM = if (isYoungAccent) COL_YOUNG_M else COL_LEAF_M,
                colL = if (isYoungAccent) COL_YOUNG_L else COL_LEAF_L
            )
        }

        val flowerPalIdx = (seed ushr 1) and 3
        val petal1 = when (flowerPalIdx) {
            0 -> 0xFFFEF08A.toInt()
            1 -> 0xFFFBCFE8.toInt()
            2 -> 0xFFBAE6FD.toInt()
            else -> 0xFFFFFFFF.toInt()
        }
        val center1 = if (flowerPalIdx == 1) 0xFFDB2777.toInt() else 0xFFD97706.toInt()
        val flStops = arrayOf(
            Pair(roundedRectBorderPoint(w, h, r, cornerBase + total - arcLen * 0.15f), floatArrayOf(-p, -4f * p)),
            Pair(roundedRectBorderPoint(w, h, r, cornerBase + straightTop * 0.21f), floatArrayOf(0f, -3f * p)),
            Pair(roundedRectBorderPoint(w, h, r, startBR + straightSide * 0.55f + arcLen * 0.35f), floatArrayOf(0f, 0f))
        )
        flStops.forEachIndexed { idx, (pt, off) ->
            val fx = ox + pt.x + off[0]
            val fy = oy + pt.y + off[1]
            val pet = if (idx == 0) petal1 else if (idx == 1) 0xFFFBCFE8.toInt() else 0xFFFFFFFF.toInt()
            val cen = if (idx == 0) center1 else if (idx == 1) 0xFFDB2777.toInt() else 0xFFFACC15.toInt()
            batch.addQuantized(fx - p, fy, p, p, p, pet)
            batch.addQuantized(fx + p, fy, p, p, p, pet)
            batch.addQuantized(fx, fy - p, p, p, p, pet)
            batch.addQuantized(fx, fy + p, p, p, p, pet)
            batch.addQuantized(fx, fy, p, p, p, cen)
        }
    }

    private fun buildCompletedMoss(ox: Float, oy: Float, w: Float, h: Float, r: Float) {
        val cr = min(r, min(w * 0.5f, h * 0.5f))
        val straightTop = max(0f, w - 2f * cr)
        val arcLen = (PI.toFloat() * 0.5f) * cr
        val straightSide = max(0f, h - 2f * cr)
        val total = 2f * straightTop + 2f * straightSide + 4f * arcLen

        val baseRot = if ((seed and 1) == 0) 0f else straightTop * 0.58f
        val mossStart = total - arcLen * 0.9f + baseRot
        val mossLen = arcLen * 0.9f + straightTop * 0.34f

        var t = 0f
        var stepIdx = 0
        while (t <= mossLen) {
            val pt = roundedRectBorderPoint(w, h, r, mossStart + t)
            val swell = sin((t / max(1f, mossLen)) * PI.toFloat())
            val bump = sin(t * 0.22f + (seed and 7)) * 0.5f + 0.5f
            val thickSteps = 1 + (swell * 2f + bump).roundToInt()
            val lo = -max(1, thickSteps / 2)
            val hi = max(1, (thickSteps + 1) / 2)
            for (offStep in lo..hi) {
                val col = when {
                    offStep < 0 -> COL_MOSS_3
                    offStep < 1 -> COL_MOSS_2
                    offStep < 2 -> COL_MOSS_1
                    else -> COL_MOSS_0
                }
                batch.addQuantized(ox + pt.x + pt.nx * (offStep * p) - p * 0.5f, oy + pt.y + pt.ny * (offStep * p) - p * 0.5f, p, p, p, col)
            }
            if (t > arcLen && stepIdx % 7 == 0) {
                val hangCount = 1 + ((stepIdx + seed) and 1)
                for (hk in 1..hangCount) {
                    batch.addQuantized(ox + pt.x - p * 0.5f, oy + pt.y + hk * p, p, p, p, if (hk == hangCount) COL_MOSS_0 else COL_MOSS_1)
                }
            }
            t += p
            stepIdx++
        }

        val brStart = straightTop + arcLen + straightSide * 0.72f + (if ((seed and 2) == 0) 0f else p * 4f)
        val brLen = straightSide * 0.28f + arcLen + straightTop * 0.16f
        t = 0f
        while (t <= brLen) {
            val pt = roundedRectBorderPoint(w, h, r, brStart + t)
            val swell = sin((t / max(1f, brLen)) * PI.toFloat())
            val thickSteps = 1 + (swell * 1.8f).roundToInt()
            for (offStep in -1..thickSteps - 1) {
                batch.addQuantized(
                    ox + pt.x + pt.nx * (offStep * p) - p * 0.5f,
                    oy + pt.y + pt.ny * (offStep * p) - p * 0.5f,
                    p,
                    p,
                    p,
                    if (offStep < 0) COL_MOSS_RIM_B else COL_MOSS_DK_B
                )
            }
            t += p
        }

        val mShift = baseRot * 0.9f + (((seed ushr 2) and 3) * p * 2f)
        val mushDists = floatArrayOf(straightTop * 0.08f + mShift, straightTop * 0.14f + mShift)
        for (i in 0..1) {
            val pt = roundedRectBorderPoint(w, h, r, mushDists[i])
            val mx = ox + pt.x
            val my = oy + pt.y - p * 1.5f
            val cap = if ((i + seed) % 2 == 0) 0xFFE11D48.toInt() else 0xFFD97706.toInt()
            val hi = if ((i + seed) % 2 == 0) 0xFFFDA4AF.toInt() else 0xFFFCD34D.toInt()
            val dot = if ((i + seed) % 2 == 0) 0xFFFFF1F2.toInt() else 0xFFFFFBEB.toInt()
            batch.addQuantized(mx, my - p, p, p * 2f, p, COL_MUSH_STEM)
            batch.addQuantized(mx - p, my - p * 3f, p * 3f, p * 2f, p, cap)
            batch.addQuantized(mx, my - p * 4f, p, p, p, hi)
            batch.addQuantized(mx + p, my - p * 3f, p, p, p, dot)
        }
    }

    private fun buildCrackPolyline(ox: Float, oy: Float, pts: FloatArray) {
        val pairs = pts.size / 2
        for (s in 0 until pairs - 1) {
            val x0 = pts[s * 2]
            val y0 = pts[s * 2 + 1]
            val x1 = pts[(s + 1) * 2]
            val y1 = pts[(s + 1) * 2 + 1]
            val steps = max(abs(x1 - x0), abs(y1 - y0))
            var k = 0f
            while (k <= steps) {
                val frac = k / max(1f, steps)
                val x = ox + x0 + (x1 - x0) * frac
                val y = oy + y0 + (y1 - y0) * frac
                batch.addQuantized(x, y + p, p, p, p, COL_CRACK_LIGHT)
                batch.addQuantized(x, y, p, p, p, COL_CRACK_DARK)
                k += p
            }
        }
    }

    private fun buildCancelledInnerCracks(ox: Float, oy: Float, w: Float, h: Float) {
        val variant = (seed and 3)
        val trX = w * (0.64f + variant * 0.05f)
        val blX = w * (0.18f + (3 - variant) * 0.05f)
        buildCrackPolyline(ox, oy, floatArrayOf(trX, 0f, trX - 5f * p, 6f * p, trX - 12f * p, 11f * p, trX - 18f * p, 16f * p))
        buildCrackPolyline(ox, oy, floatArrayOf(trX - 5f * p, 6f * p, trX - p, 12f * p))
        buildCrackPolyline(ox, oy, floatArrayOf(blX, h, blX + 6f * p, h - 6f * p, blX + 13f * p, h - 11f * p))
    }

    private fun buildCancelledStoneNotches(ox: Float, oy: Float, w: Float, h: Float, r: Float) {
        val cr = min(r, min(w * 0.5f, h * 0.5f))
        val straightTop = max(0f, w - 2f * cr)
        val arcLen = (PI.toFloat() * 0.5f) * cr
        val straightSide = max(0f, h - 2f * cr)
        val variant = (seed and 3)
        val trX = w * (0.64f + variant * 0.05f)
        val blX = w * (0.18f + (3 - variant) * 0.05f)

        val pTopCrack = roundedRectBorderPoint(w, h, r, max(p * 4f, trX - cr))
        batch.addQuantized(ox + pTopCrack.x - p * 5f, oy + pTopCrack.y - p, p * 9f, p * 2f, p, COL_STONE_MID)
        batch.addQuantized(ox + pTopCrack.x - p * 2f, oy + pTopCrack.y - p * 0.5f, p * 3f, p * 2f, p, COL_STONE_DARK)
        batch.addQuantized(ox + pTopCrack.x - p * 4f, oy + pTopCrack.y - p * 1.5f, p * 3f, p, p, COL_STONE_TOP)

        val botDist = straightTop + arcLen + straightSide + arcLen + max(p * 4f, w - blX - cr)
        val pBotCrack = roundedRectBorderPoint(w, h, r, botDist)
        batch.addQuantized(ox + pBotCrack.x - p * 4f, oy + pBotCrack.y - p, p * 8f, p * 2f, p, COL_STONE_MID)
        batch.addQuantized(ox + pBotCrack.x - p, oy + pBotCrack.y - p, p * 3f, p * 2f, p, COL_STONE_DARK)
        batch.addQuantized(ox + pBotCrack.x + p, oy + pBotCrack.y + p * 0.5f, p * 3f, p, p, COL_STONE_ALT)

        val chipDist = if ((seed and 4) == 0) straightTop + arcLen * 2f + straightSide else straightTop + arcLen
        val chipPt = roundedRectBorderPoint(w, h, r, chipDist)
        batch.addQuantized(ox + chipPt.x - p * 2.5f, oy + chipPt.y - p * 2.5f, p * 3f, p * 3f, p, COL_STONE_EDGE)
        batch.addQuantized(ox + chipPt.x - p * 1.5f, oy + chipPt.y - p * 1.5f, p * 2f, p, p, COL_STONE_LIGHT)

        val chips = arrayOf(
            floatArrayOf(blX - 3f * p, h + 2f * p, 3f * p, 2f * p),
            floatArrayOf(blX + 3f * p, h + 4f * p, 2f * p, p),
            floatArrayOf(trX + 2f * p, h + 1.5f * p, 3f * p, 2f * p),
            floatArrayOf(trX + 7f * p, h + 3.5f * p, 2f * p, p)
        )
        for (c in chips) {
            batch.addQuantized(ox + c[0], oy + c[1], c[2], c[3], p, COL_STONE_LIGHT)
            batch.addQuantized(ox + c[0], oy + c[1] + c[3] - p, c[2], p, p, COL_STONE_MID)
        }
    }

    override fun draw(canvas: Canvas) {
        if (bodyRect.isEmpty) return
        canvas.drawRoundRect(bodyRect, cornerRadiusPx, cornerRadiusPx, fillPaint)
        canvas.drawRoundRect(bodyRect, cornerRadiusPx, cornerRadiusPx, strokePaint)
        batch.drawAll(canvas, rectPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        rectPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        rectPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

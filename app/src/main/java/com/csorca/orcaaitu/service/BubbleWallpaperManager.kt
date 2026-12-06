package com.csorca.orcaaitu.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.TypedValue
import android.view.View
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.BubblePixelStyleHelper
import com.csorca.orcaaitu.ui.theme.resolveBubbleThemeColors
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import com.csorca.orcaaitu.ui.wallpaper.WallpaperMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Manages loading, caching, and applying custom frosted wallpaper backgrounds
 * to the floating card in [FloatingBubbleService].
 *
 * Preserves zero-allocation draw cycles (commit 89f2938) and eliminates View reference leaks.
 */
class BubbleWallpaperManager(
    context: Context,
    private val serviceScope: CoroutineScope
) {
    companion object {
        private const val TAG = "BubbleWallpaperMgr"
    }

    private val appContext = context.applicationContext

    @Volatile
    private var cachedWallpaperBmp: Bitmap? = null
    private var lastWallpaperPath: String? = null
    private var lastWallpaperModified: Long = 0L
    private val loadGeneration = AtomicLong(0L)

    val cachedBitmap: Bitmap?
        get() = cachedWallpaperBmp

    fun preWarmWallpaper(targetCardProvider: (() -> View?)? = null) {
        val gen = loadGeneration.get()
        serviceScope.launch(Dispatchers.IO) {
            try {
                if (loadGeneration.get() != gen) return@launch
                val dm = appContext.resources.displayMetrics
                val cardWidth = (dm.widthPixels * 0.94f).toInt().coerceAtMost(dpToPx(500))
                val cardHeight = FloatingBubbleImeLayoutHelper.resolveBaseCardHeightPx(
                    dm.heightPixels,
                    dpToPx(FloatingBubbleImeLayoutHelper.EXPANDED_CARD_MAX_HEIGHT_DP)
                )
                val bmp = loadWallpaperBitmapOptimized(cardWidth, cardHeight, expectedGen = gen)
                if (loadGeneration.get() != gen) return@launch
                if (targetCardProvider != null) {
                    withContext(Dispatchers.Main) {
                        if (loadGeneration.get() != gen) return@withContext
                        targetCardProvider()?.let { card ->
                            applyCardBackground(card, bmp)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    fun loadWallpaperBitmapOptimized(
        maxWidth: Int,
        maxHeight: Int,
        expectedGen: Long = loadGeneration.get()
    ): Bitmap? {
        val prefs = UserPreferences.getInstance(appContext)
        val useCustom = prefs.isUsingCustomWallpaper()
        val isPixelNature = !useCustom && prefs.getSelectedTheme() == AppThemePreset.PIXEL_NATURE
        if (!useCustom && !isPixelNature) {
            synchronized(this) {
                if (loadGeneration.get() == expectedGen) {
                    cachedWallpaperBmp = null
                    lastWallpaperPath = null
                    lastWallpaperModified = 0L
                }
            }
            return null
        }

        if (isPixelNature) {
            val presetKey = "preset://pixel_nature"
            synchronized(this) {
                if (cachedWallpaperBmp != null && lastWallpaperPath == presetKey && loadGeneration.get() == expectedGen) {
                    return cachedWallpaperBmp
                }
            }
            return try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(appContext.resources, R.drawable.bg_pixel_nature_meadow, boundsOpts)
                var sample = 1
                if (maxWidth > 0 && maxHeight > 0 && (boundsOpts.outHeight > maxHeight || boundsOpts.outWidth > maxWidth)) {
                    val halfHeight = boundsOpts.outHeight / 2
                    val halfWidth = boundsOpts.outWidth / 2
                    while (halfHeight / sample >= maxHeight && halfWidth / sample >= maxWidth) {
                        sample *= 2
                    }
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeResource(appContext.resources, R.drawable.bg_pixel_nature_meadow, decodeOpts)
                synchronized(this) {
                    if (loadGeneration.get() != expectedGen) {
                        return null
                    }
                    cachedWallpaperBmp = bmp
                    lastWallpaperPath = presetKey
                    lastWallpaperModified = 0L
                }
                bmp
            } catch (t: Throwable) {
                Log.e(TAG, "Lỗi tải nền Pixel Nature: ${t.message}")
                synchronized(this) {
                    if (loadGeneration.get() == expectedGen) {
                        cachedWallpaperBmp = null
                    }
                }
                null
            }
        }

        val path = prefs.getWallpaperPath()
        if (path.isNullOrBlank()) {
            synchronized(this) {
                if (loadGeneration.get() == expectedGen) {
                    cachedWallpaperBmp = null
                    lastWallpaperPath = null
                }
            }
            return null
        }

        val file = File(path)
        if (!file.exists()) {
            synchronized(this) {
                if (loadGeneration.get() == expectedGen) {
                    cachedWallpaperBmp = null
                    lastWallpaperPath = null
                }
            }
            return null
        }

        val modTime = file.lastModified()
        synchronized(this) {
            if (cachedWallpaperBmp != null && path == lastWallpaperPath && modTime == lastWallpaperModified && loadGeneration.get() == expectedGen) {
                return cachedWallpaperBmp
            }
        }

        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            var sample = 1
            if (maxWidth > 0 && maxHeight > 0 && (boundsOpts.outHeight > maxHeight || boundsOpts.outWidth > maxWidth)) {
                val halfHeight = boundsOpts.outHeight / 2
                val halfWidth = boundsOpts.outWidth / 2
                while (halfHeight / sample >= maxHeight && halfWidth / sample >= maxWidth) {
                    sample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            synchronized(this) {
                if (loadGeneration.get() != expectedGen) {
                    return null
                }
                cachedWallpaperBmp = bmp
                lastWallpaperPath = path
                lastWallpaperModified = modTime
            }
            bmp
        } catch (t: Throwable) {
            Log.e(TAG, "Lỗi tải ảnh nền: ${t.message}")
            synchronized(this) {
                if (loadGeneration.get() == expectedGen) {
                    cachedWallpaperBmp = null
                }
            }
            null
        }
    }

    fun applyCardBackground(card: View, wallpaperBmp: Bitmap? = cachedWallpaperBmp) {
        val prefs = UserPreferences.getInstance(appContext)
        val wpMode = prefs.getWallpaperMode()
        val theme = resolveBubbleThemeColors(appContext)
        if (theme.isCustomWallpaper && wallpaperBmp != null) {
            val (topA, botA) = WallpaperColorExtractor.computeAdaptiveScrimAlphas(theme.wallpaperAvgColor, wpMode)
            val scrimAlpha = ((topA + botA) * 0.5f * 255f).toInt().coerceIn(28, 128)
            val scrimColor = Color.argb(scrimAlpha, 9, 9, 11)
            card.background = FrostedWallpaperDrawable(
                bitmap = wallpaperBmp,
                cornerRadius = dpToPx(24).toFloat(),
                scrimColor = scrimColor,
                strokeColor = theme.cardStroke,
                strokeWidth = dpToPx(1).toFloat()
            )
        } else if (theme.isPixelNature && wallpaperBmp != null) {
            card.background = FrostedWallpaperDrawable(
                bitmap = wallpaperBmp,
                cornerRadius = dpToPx(14).toFloat(),
                scrimColor = Color.argb(156, 245, 251, 255),
                strokeColor = theme.cardStroke,
                strokeWidth = dpToPx(1).toFloat(),
                filterBitmap = false,
                pixelStepPx = com.csorca.orcaaitu.ui.components.computePixelPanelStepPx(
                    appContext.resources.displayMetrics.density
                )
            )
        } else {
            card.background = BubblePixelStyleHelper.createThemedBackground(
                context = appContext,
                theme = theme,
                fillColor = theme.cardBg,
                strokeColor = theme.cardStroke,
                cornerDp = 24,
                strokeDp = 1,
                subtle = false
            )
        }
    }

    fun release() {
        synchronized(this) {
            loadGeneration.incrementAndGet()
            cachedWallpaperBmp = null
            lastWallpaperPath = null
            lastWallpaperModified = 0L
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            appContext.resources.displayMetrics
        ).toInt()
    }
}

/**
 * Custom [Drawable] that renders a frosted-glass background using the user's wallpaper.
 *
 * Implements zero-allocation draw cycles (commit 89f2938) by caching [RectF] bounds objects
 * and updating them exclusively in [onBoundsChange].
 */
internal class FrostedWallpaperDrawable(
    private val bitmap: Bitmap,
    private val cornerRadius: Float,
    private val scrimColor: Int,
    private val strokeColor: Int,
    private val strokeWidth: Float,
    filterBitmap: Boolean = true,
    private val pixelStepPx: Float = 0f
) : Drawable() {
    private val usePixelBevel = pixelStepPx > 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = filterBitmap
    }
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = scrimColor }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (usePixelBevel) 0xCC3E734E.toInt() else strokeColor
        style = Paint.Style.STROKE
        this.strokeWidth = if (usePixelBevel) (strokeWidth * 1.4f).coerceAtLeast(strokeWidth) else strokeWidth
    }
    private val stripPaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val matrix = Matrix()
    private val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val drawRectF = RectF()
    private val strokeRectF = RectF()
    private val topStrip = RectF()
    private val botStrip = RectF()
    private val pixelBatch = com.csorca.orcaaitu.ui.theme.PixelRectBatch()
    private var effPixelCorner = cornerRadius
    private var hasPixelStrips = false

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        drawRectF.set(bounds)
        strokeRectF.set(bounds)
        if (strokeWidth > 0f) strokeRectF.inset(strokeWidth / 2f, strokeWidth / 2f)
        if (usePixelBevel) {
            pixelBatch.clear()
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w > 0f && h > 0f) {
                val ox = bounds.left.toFloat()
                val oy = bounds.top.toFloat()
                val step = pixelStepPx
                effPixelCorner = cornerRadius.coerceIn(0f, kotlin.math.min(w * 0.45f, h * 0.45f))
                val insetX = kotlin.math.max(effPixelCorner + step, step * 4f)
                val stripW = w - insetX * 2f
                hasPixelStrips = stripW > step * 2f && h > step * 5f
                if (hasPixelStrips) {
                    topStrip.set(ox + insetX, oy + step * 0.45f, ox + insetX + stripW, oy + step)
                    botStrip.set(ox + insetX, oy + h - step, ox + insetX + stripW, oy + h - step * 0.45f)
                }
                val d = com.csorca.orcaaitu.ui.components.resolvePixelPanelCornerArcDists(w, h, effPixelCorner)
                val c0 = com.csorca.orcaaitu.ui.components.roundedRectBorderPoint(w, h, effPixelCorner, d[0])
                val c1 = com.csorca.orcaaitu.ui.components.roundedRectBorderPoint(w, h, effPixelCorner, d[1])
                val c2 = com.csorca.orcaaitu.ui.components.roundedRectBorderPoint(w, h, effPixelCorner, d[2])
                val c3 = com.csorca.orcaaitu.ui.components.roundedRectBorderPoint(w, h, effPixelCorner, d[3])
                val studDark = 0xFF2D5A36.toInt()
                val studLight = 0xFFBAE6FD.toInt()
                val trAccent = (0xC7 shl 24) or (strokeColor and 0x00FFFFFF)
                val leafLight = 0xFF86C465.toInt()
                val leafMid = 0xCC4A8B4B.toInt()
                pixelBatch.addQuantized(ox + c0.x - step * 0.5f, oy + c0.y - step * 0.5f, step, step, step, studDark)
                pixelBatch.addQuantized(ox + c0.x - c0.nx * step - step * 0.5f, oy + c0.y - c0.ny * step - step * 0.5f, step, step, step, studLight)
                pixelBatch.addQuantized(ox + c1.x - step * 0.5f, oy + c1.y - step * 0.5f, step, step, step, studDark)
                pixelBatch.addQuantized(ox + c1.x - c1.nx * step - step * 0.5f, oy + c1.y - c1.ny * step - step * 0.5f, step, step, step, studLight)
                pixelBatch.addQuantized(ox + c2.x - step * 0.5f, oy + c2.y - step * 0.5f, step, step, step, studDark)
                pixelBatch.addQuantized(ox + c3.x - step * 0.5f, oy + c3.y - step * 0.5f, step, step, step, studDark)
                pixelBatch.addQuantized(ox + c1.x - step * 2f, oy + c1.y - step * 1.4f, step, step, step, trAccent)
                pixelBatch.addQuantized(ox + c1.x - step, oy + c1.y - step * 1.4f, step, step, step, leafLight)
                pixelBatch.addQuantized(ox + c3.x + step, oy + c3.y + step * 0.4f, step, step, step, leafMid)
            } else {
                hasPixelStrips = false
            }
        }
        if (bounds.width() <= 0 || bounds.height() <= 0) return
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val vw = bounds.width().toFloat()
        val vh = bounds.height().toFloat()
        val scale: Float
        var dx = 0f
        var dy = 0f
        if (bw * vh > vw * bh) {
            scale = vh / bh
            dx = (vw - bw * scale) * 0.5f
        } else {
            scale = vw / bw
            dy = (vh - bh * scale) * 0.5f
        }
        matrix.setScale(scale, scale)
        matrix.postTranslate(dx + bounds.left, dy + bounds.top)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
    }

    override fun draw(canvas: Canvas) {
        if (usePixelBevel) {
            canvas.drawRoundRect(drawRectF, effPixelCorner, effPixelCorner, paint)
            canvas.drawRoundRect(drawRectF, effPixelCorner, effPixelCorner, scrimPaint)
            canvas.drawRoundRect(drawRectF, effPixelCorner, effPixelCorner, strokePaint)
            if (hasPixelStrips) {
                stripPaint.color = 0xD0FFFFFF.toInt()
                canvas.drawRect(topStrip, stripPaint)
                stripPaint.color = 0x402D5A36
                canvas.drawRect(botStrip, stripPaint)
            }
            pixelBatch.drawAll(canvas, stripPaint)
            return
        }
        canvas.drawRoundRect(drawRectF, cornerRadius, cornerRadius, paint)
        canvas.drawRoundRect(drawRectF, cornerRadius, cornerRadius, scrimPaint)
        if (strokeWidth > 0f) {
            val halfStroke = strokeWidth / 2f
            canvas.drawRoundRect(strokeRectF, cornerRadius - halfStroke, cornerRadius - halfStroke, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        scrimPaint.alpha = (Color.alpha(scrimColor) * (alpha / 255f)).toInt()
        strokePaint.alpha = alpha
        stripPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

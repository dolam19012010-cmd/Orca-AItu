package com.csorca.orcaaitu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
enum class AituIconKind {
    HISTORY,
    NOTES,
    SETTINGS,
    FAST,
    BALANCED,
    DEEP,
    HOURGLASS,
    CHAT_BUBBLE,
    SEND_ARROW,
    STOP_SQUARE,
    MIC,
    ADVICE_SPARK,
    TASKS_CHECK,
    ALARM_CLOCK,
    PIN,
    LOCK,
    BOOKMARK,
    SEARCH,
    TRASH,
    RESTORE,
    COPY,
    PLUS,
    CHECK,
    PALETTE,
    PHOTO,
    MODE_CLEAR,
    MODE_BLUR,
    MODE_DYNAMIC,
    CLOSE,
    SUN_CLOUD,
    MOON_CLOUD,
    HELP,
    EXPAND_MORE,
    LANGUAGE,
    NOTIFICATIONS,
    KEY,
    FILTER,
    BRAIN,
    VISIBILITY,
    SECURITY,
    INFO,
    STORAGE,
    LOCK_OPEN,
    DELETE_SWEEP,
    DELETE_FOREVER,
    DOCUMENT,
    EDIT,
    ARROW_UP,
    ARROW_DOWN,
    BATTERY,
    VOLUME_UP,
    VISIBILITY_OFF,
    SWIPE
}

private val Gear6Path: Path by lazy {
    val path = Path()
    val cx = 12f
    val cy = 12f
    val teeth = 6
    val rOuter = 9.2f
    val rInner = 6.8f
    val step = (2.0 * PI) / teeth
    for (i in 0 until teeth) {
        val a0 = i * step
        val pts = listOf(
            a0 to rInner,
            (a0 + step * 0.16) to rInner,
            (a0 + step * 0.34) to rOuter,
            (a0 + step * 0.50) to rOuter,
            (a0 + step * 0.66) to rInner,
            (a0 + step * 0.84) to rInner
        )
        for ((idx, pair) in pts.withIndex()) {
            val px = cx + (pair.second * cos(pair.first)).toFloat()
            val py = cy + (pair.second * sin(pair.first)).toFloat()
            if (i == 0 && idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
    }
    path.close()
    path
}

@Composable
fun AituVectorIcon(
    kind: AituIconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    active: Boolean = false,
    secondaryFill: Color? = null,
    innerDotFill: Color? = null
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val cap = if (palette.iconSharpCorners) StrokeCap.Square else StrokeCap.Round
    val join = if (palette.iconSharpCorners) StrokeJoin.Miter else StrokeJoin.Round
    val strokeW = palette.iconStrokeWidth
    val softFill = secondaryFill ?: palette.dockIconFillHint
    val knobBg = innerDotFill ?: palette.dockBackground
    val useSlidersForSettings = palette.useSliderSettingsIcon
    val sharp = palette.iconSharpCorners
    val reusePath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        if (isPixelNature) {
            drawPixelArtIcon(
                kind = kind,
                tint = tint,
                active = active,
                softFill = softFill
            )
            return@Canvas
        }
        val scaleX = this.size.width / 24f
        val scaleY = this.size.height / 24f
        val stroke = Stroke(width = strokeW, cap = cap, join = join)
        withTransform({ scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero) }) {
            drawGlyph(
                kind = kind,
                tint = tint,
                active = active,
                softFill = softFill,
                knobBg = knobBg,
                accentColor = palette.accent,
                useSlidersForSettings = useSlidersForSettings,
                sharp = sharp,
                stroke = stroke,
                path = reusePath
            )
        }
    }
}

private fun DrawScope.drawGlyph(
    kind: AituIconKind,
    tint: Color,
    active: Boolean,
    softFill: Color,
    knobBg: Color,
    accentColor: Color,
    useSlidersForSettings: Boolean,
    sharp: Boolean,
    stroke: Stroke,
    path: Path
) {
    path.reset()
    when (kind) {
        AituIconKind.HISTORY -> {
            if (active) {
                drawCircle(color = softFill, radius = 8.2f, center = Offset(12.5f, 12f))
            }
            path.addArc(Rect(4f, 3.5f, 21f, 20.5f), startAngleDegrees = 148f, sweepAngleDegrees = 292f)
            drawPath(path, color = tint, style = stroke)
            path.reset()
            path.moveTo(3.5f, 7f)
            path.lineTo(3.5f, 11.5f)
            path.lineTo(8f, 11.5f)
            path.moveTo(12.5f, 7.8f)
            path.lineTo(12.5f, 12.2f)
            path.lineTo(15.5f, 14f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.NOTES -> {
            val r = if (sharp) 1.5f else 3f
            if (active) {
                drawRoundRect(color = softFill, topLeft = Offset(5f, 3.5f), size = Size(14f, 17f), cornerRadius = CornerRadius(r, r))
            }
            drawRoundRect(color = tint, topLeft = Offset(5f, 3.5f), size = Size(14f, 17f), cornerRadius = CornerRadius(r, r), style = stroke)
            drawLine(tint, Offset(8.5f, 8.8f), Offset(15.5f, 8.8f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(8.5f, 12.5f), Offset(15.5f, 12.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(8.5f, 16.2f), Offset(12.5f, 16.2f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.SETTINGS -> {
            if (useSlidersForSettings) {
                drawLine(tint, Offset(4f, 7.5f), Offset(20f, 7.5f), strokeWidth = stroke.width, cap = stroke.cap)
                drawLine(tint, Offset(4f, 16.5f), Offset(20f, 16.5f), strokeWidth = stroke.width, cap = stroke.cap)
                drawCircle(color = if (active) accentColor else knobBg, radius = 2.6f, center = Offset(15f, 7.5f))
                drawCircle(color = tint, radius = 2.6f, center = Offset(15f, 7.5f), style = stroke)
                drawCircle(color = knobBg, radius = 2.6f, center = Offset(9f, 16.5f))
                drawCircle(color = tint, radius = 2.6f, center = Offset(9f, 16.5f), style = stroke)
            } else {
                if (active) {
                    drawPath(Gear6Path, color = softFill)
                }
                drawPath(Gear6Path, color = tint, style = stroke)
                drawCircle(color = tint, radius = 2.8f, center = Offset(12f, 12f), style = stroke)
            }
        }

        AituIconKind.FAST -> {
            path.moveTo(13f, 2.5f)
            path.lineTo(5.2f, 13.2f)
            path.lineTo(11.4f, 13.2f)
            path.lineTo(10.6f, 21.5f)
            path.lineTo(18.8f, 10.8f)
            path.lineTo(12.6f, 10.8f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.BALANCED -> {
            drawLine(tint, Offset(12f, 4f), Offset(12f, 19.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(5f, 7.5f), Offset(19f, 7.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(8.5f, 19.5f), Offset(15.5f, 19.5f), strokeWidth = stroke.width, cap = stroke.cap)
            // Left pan
            path.moveTo(5f, 7.5f)
            path.lineTo(2.8f, 12.7f)
            path.addArc(Rect(2.8f, 10.2f, 7.2f, 15.2f), 180f, -180f)
            path.lineTo(5f, 7.5f)
            // Right pan
            path.moveTo(19f, 7.5f)
            path.lineTo(16.8f, 12.7f)
            path.addArc(Rect(16.8f, 10.2f, 21.2f, 15.2f), 180f, -180f)
            path.lineTo(19f, 7.5f)
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.DEEP -> {
            drawLine(tint, Offset(9.5f, 18f), Offset(14.5f, 18f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(10.2f, 20.5f), Offset(13.8f, 20.5f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(9f, 15.2f)
            path.cubicTo(7.2f, 14.1f, 6f, 12.2f, 6f, 10f)
            path.cubicTo(6f, 6.7f, 8.7f, 4f, 12f, 4f)
            path.cubicTo(15.3f, 4f, 18f, 6.7f, 18f, 10f)
            path.cubicTo(18f, 12.2f, 16.8f, 14.1f, 15f, 15.2f)
            path.lineTo(14.5f, 18f)
            path.lineTo(9.5f, 18f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
            drawLine(tint, Offset(12f, 8.5f), Offset(12f, 12f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(10.2f, 10.2f), Offset(13.8f, 10.2f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.HOURGLASS -> {
            drawLine(tint, Offset(6.5f, 3.5f), Offset(17.5f, 3.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(6.5f, 20.5f), Offset(17.5f, 20.5f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(8f, 3.5f)
            path.cubicTo(8f, 8f, 12f, 9f, 12f, 12f)
            path.cubicTo(12f, 15f, 8f, 16f, 8f, 20.5f)
            path.moveTo(16f, 3.5f)
            path.cubicTo(16f, 8f, 12f, 9f, 12f, 12f)
            path.cubicTo(12f, 15f, 16f, 16f, 16f, 20.5f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.CHAT_BUBBLE -> {
            path.moveTo(12f, 4f)
            path.cubicTo(16.8f, 4f, 20.5f, 7.3f, 20.5f, 11.4f)
            path.cubicTo(20.5f, 15.5f, 16.8f, 18.8f, 12f, 18.8f)
            path.cubicTo(10.8f, 18.8f, 9.6f, 18.6f, 8.6f, 18.2f)
            path.lineTo(4.5f, 20f)
            path.lineTo(5.6f, 16.7f)
            path.cubicTo(4.6f, 15.4f, 3.5f, 13.5f, 3.5f, 11.4f)
            path.cubicTo(3.5f, 7.3f, 7.2f, 4f, 12f, 4f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.SEND_ARROW -> {
            drawLine(tint, Offset(5f, 12f), Offset(18f, 12f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(13f, 6f)
            path.lineTo(19f, 12f)
            path.lineTo(13f, 18f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.STOP_SQUARE -> {
            drawRoundRect(color = tint, topLeft = Offset(7f, 7f), size = Size(10f, 10f), cornerRadius = CornerRadius(2f, 2f))
        }

        AituIconKind.MIC -> {
            drawRoundRect(color = tint, topLeft = Offset(9f, 3.5f), size = Size(6f, 10.5f), cornerRadius = CornerRadius(3f, 3f), style = stroke)
            path.addArc(Rect(6f, 7f, 18f, 16.5f), startAngleDegrees = 0f, sweepAngleDegrees = 180f)
            drawPath(path, color = tint, style = stroke)
            drawLine(tint, Offset(12f, 16.5f), Offset(12f, 20.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(9f, 20.5f), Offset(15f, 20.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.ADVICE_SPARK -> {
            path.moveTo(12f, 3f)
            path.lineTo(13.9f, 8.3f)
            path.lineTo(19f, 10.2f)
            path.lineTo(13.9f, 12.1f)
            path.lineTo(12f, 17.4f)
            path.lineTo(10.1f, 12.1f)
            path.lineTo(5f, 10.2f)
            path.lineTo(10.1f, 8.3f)
            path.close()
            drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.TASKS_CHECK -> {
            drawRoundRect(color = softFill, topLeft = Offset(4f, 4f), size = Size(16f, 16f), cornerRadius = CornerRadius(3f, 3f))
            drawRoundRect(color = tint, topLeft = Offset(4f, 4f), size = Size(16f, 16f), cornerRadius = CornerRadius(3f, 3f), style = stroke)
            path.moveTo(8.5f, 12f)
            path.lineTo(10.8f, 14.3f)
            path.lineTo(15.5f, 9.5f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.ALARM_CLOCK -> {
            drawCircle(color = softFill, radius = 7.5f, center = Offset(12f, 13f))
            drawCircle(color = tint, radius = 7.5f, center = Offset(12f, 13f), style = stroke)
            path.moveTo(12f, 9.5f)
            path.lineTo(12f, 13f)
            path.lineTo(14.2f, 14.4f)
            path.moveTo(5f, 4.8f)
            path.lineTo(3f, 6.8f)
            path.moveTo(19f, 4.8f)
            path.lineTo(21f, 6.8f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.PIN -> {
            path.moveTo(8.5f, 4f)
            path.lineTo(15.5f, 4f)
            path.lineTo(14.5f, 10.5f)
            path.lineTo(17f, 13.5f)
            path.lineTo(7f, 13.5f)
            path.lineTo(9.5f, 10.5f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
            drawLine(tint, Offset(12f, 13.5f), Offset(12f, 20.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.LOCK -> {
            drawRoundRect(color = softFill, topLeft = Offset(5f, 10.5f), size = Size(14f, 10f), cornerRadius = CornerRadius(2.6f, 2.6f))
            drawRoundRect(color = tint, topLeft = Offset(5f, 10.5f), size = Size(14f, 10f), cornerRadius = CornerRadius(2.6f, 2.6f), style = stroke)
            path.addArc(Rect(8.5f, 4f, 15.5f, 11f), startAngleDegrees = 180f, sweepAngleDegrees = 180f)
            drawLine(tint, Offset(8.5f, 7.5f), Offset(8.5f, 10.5f), strokeWidth = stroke.width)
            drawLine(tint, Offset(15.5f, 7.5f), Offset(15.5f, 10.5f), strokeWidth = stroke.width)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.BOOKMARK -> {
            path.moveTo(6.5f, 3.5f)
            path.lineTo(17.5f, 3.5f)
            path.lineTo(17.5f, 20.5f)
            path.lineTo(12f, 16.5f)
            path.lineTo(6.5f, 20.5f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.SEARCH -> {
            if (active) drawCircle(color = softFill, radius = 6.3f, center = Offset(10.8f, 10.8f))
            drawCircle(color = tint, radius = 6.3f, center = Offset(10.8f, 10.8f), style = stroke)
            drawLine(tint, Offset(15.6f, 15.6f), Offset(20f, 20f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.TRASH -> {
            drawLine(tint, Offset(4.5f, 6.5f), Offset(19.5f, 6.5f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(9.5f, 6.5f)
            path.lineTo(9.5f, 3.8f)
            path.lineTo(14.5f, 3.8f)
            path.lineTo(14.5f, 6.5f)
            path.moveTo(6.8f, 6.5f)
            path.lineTo(7.6f, 19.2f)
            path.lineTo(16.4f, 19.2f)
            path.lineTo(17.2f, 6.5f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.RESTORE -> {
            path.addArc(Rect(4.5f, 4.5f, 19.5f, 19.5f), startAngleDegrees = -150f, sweepAngleDegrees = 290f)
            drawPath(path, color = tint, style = stroke)
            path.reset()
            path.moveTo(4f, 5.5f)
            path.lineTo(4f, 10f)
            path.lineTo(8.5f, 10f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.COPY -> {
            drawRoundRect(color = tint, topLeft = Offset(9f, 9f), size = Size(11f, 11f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            path.moveTo(15f, 9f)
            path.lineTo(15f, 5.5f)
            path.lineTo(5.5f, 5.5f)
            path.lineTo(5.5f, 15f)
            path.lineTo(9f, 15f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.PLUS -> {
            drawLine(tint, Offset(12f, 5.5f), Offset(12f, 18.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(5.5f, 12f), Offset(18.5f, 12f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.CHECK -> {
            path.moveTo(5f, 12.5f)
            path.lineTo(9.5f, 17f)
            path.lineTo(19f, 7f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.PALETTE -> {
            drawCircle(color = tint, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
            drawCircle(color = tint, radius = 1.2f, center = Offset(9f, 10f))
            drawCircle(color = tint, radius = 1.2f, center = Offset(13.5f, 9f))
            drawCircle(color = tint, radius = 1.2f, center = Offset(15.5f, 13f))
        }

        AituIconKind.PHOTO -> {
            drawRoundRect(color = tint, topLeft = Offset(3.5f, 5f), size = Size(17f, 14f), cornerRadius = CornerRadius(2.5f, 2.5f), style = stroke)
            drawCircle(color = tint, radius = 1.4f, center = Offset(8.5f, 9.5f))
            path.moveTo(5f, 17f)
            path.lineTo(9.5f, 12.5f)
            path.lineTo(13f, 16f)
            path.lineTo(15.5f, 13.5f)
            path.lineTo(19f, 17f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.MODE_CLEAR -> {
            if (active) drawRoundRect(color = softFill, topLeft = Offset(4f, 4f), size = Size(16f, 16f), cornerRadius = CornerRadius(4f, 4f))
            drawRoundRect(color = tint, topLeft = Offset(4f, 4f), size = Size(16f, 16f), cornerRadius = CornerRadius(4f, 4f), style = stroke)
            drawCircle(color = tint, radius = 2.5f, center = Offset(12f, 12f), style = stroke)
        }

        AituIconKind.MODE_BLUR -> {
            path.moveTo(12f, 4.2f)
            path.cubicTo(15.5f, 8.4f, 17.5f, 11.2f, 17.5f, 14f)
            path.cubicTo(17.5f, 17f, 15f, 19.5f, 12f, 19.5f)
            path.cubicTo(9f, 19.5f, 6.5f, 17f, 6.5f, 14f)
            path.cubicTo(6.5f, 11.2f, 8.5f, 8.4f, 12f, 4.2f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.MODE_DYNAMIC -> {
            drawOval(color = tint, topLeft = Offset(3.5f, 8.2f), size = Size(17f, 7.6f), style = stroke)
            drawCircle(color = tint, radius = 2.6f, center = Offset(12f, 12f))
        }

        AituIconKind.CLOSE -> {
            drawLine(tint, Offset(6.5f, 6.5f), Offset(17.5f, 17.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(17.5f, 6.5f), Offset(6.5f, 17.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.SUN_CLOUD -> {
            // Delicate peeking sun arc & minimalist rays at upper-right
            path.addArc(Rect(13.3f, 5.4f, 19.1f, 11.2f), startAngleDegrees = -135f, sweepAngleDegrees = 210f)
            drawPath(path, color = tint, style = stroke)
            drawLine(tint, Offset(16.2f, 3.1f), Offset(16.2f, 4.1f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(20.1f, 4.6f), Offset(19.3f, 5.4f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(21.4f, 8.3f), Offset(20.3f, 8.3f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(12.3f, 4.6f), Offset(13.1f, 5.4f), strokeWidth = stroke.width, cap = stroke.cap)
            drawCloudSilhouette(path = path, tint = tint, softFill = softFill, active = active, stroke = stroke)
        }

        AituIconKind.MOON_CLOUD -> {
            // Minimalist crescent moon peeking at upper-right above cloud
            path.moveTo(15.9f, 4.3f)
            path.cubicTo(13.8f, 5.0f, 13.1f, 7.5f, 14.4f, 9.2f)
            path.cubicTo(15.6f, 10.7f, 17.8f, 10.9f, 19.5f, 9.6f)
            path.cubicTo(17.9f, 9.8f, 16.4f, 8.9f, 16.1f, 7.3f)
            path.cubicTo(15.8f, 6.1f, 16.0f, 5.0f, 15.9f, 4.3f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
            drawCloudSilhouette(path = path, tint = tint, softFill = softFill, active = active, stroke = stroke)
        }

        AituIconKind.HELP -> {
            drawCircle(color = tint, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
            path.moveTo(9.6f, 9.4f)
            path.cubicTo(9.8f, 7.8f, 14.4f, 7.6f, 14.4f, 9.8f)
            path.cubicTo(14.4f, 11.4f, 12f, 11.8f, 12f, 13.5f)
            drawPath(path, color = tint, style = stroke)
            drawCircle(color = tint, radius = 1f, center = Offset(12f, 16.5f))
        }

        AituIconKind.EXPAND_MORE -> {
            path.moveTo(6.5f, 9.5f)
            path.lineTo(12f, 15f)
            path.lineTo(17.5f, 9.5f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.LANGUAGE -> {
            drawCircle(color = tint, radius = 8.2f, center = Offset(12f, 12f), style = stroke)
            drawLine(tint, Offset(4f, 12f), Offset(20f, 12f), strokeWidth = stroke.width)
            drawOval(color = tint, topLeft = Offset(8.5f, 3.8f), size = Size(7f, 16.4f), style = stroke)
        }

        AituIconKind.NOTIFICATIONS -> {
            path.moveTo(12f, 4f)
            path.cubicTo(8.8f, 4f, 7f, 6.5f, 7f, 10f)
            path.lineTo(7f, 14.5f)
            path.lineTo(5f, 16.5f)
            path.lineTo(19f, 16.5f)
            path.lineTo(17f, 14.5f)
            path.lineTo(17f, 10f)
            path.cubicTo(17f, 6.5f, 15.2f, 4f, 12f, 4f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
            drawLine(tint, Offset(10f, 19f), Offset(14f, 19f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.KEY -> {
            drawCircle(color = tint, radius = 3.5f, center = Offset(8f, 12f), style = stroke)
            drawLine(tint, Offset(11.5f, 12f), Offset(20f, 12f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(16.5f, 12f), Offset(16.5f, 15.2f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(19.5f, 12f), Offset(19.5f, 15.2f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.FILTER -> {
            path.moveTo(4.5f, 5.5f)
            path.lineTo(19.5f, 5.5f)
            path.lineTo(14f, 12.2f)
            path.lineTo(14f, 18.5f)
            path.lineTo(10f, 17f)
            path.lineTo(10f, 12.2f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.BRAIN -> {
            drawCircle(color = tint, radius = 5.5f, center = Offset(9.2f, 11f), style = stroke)
            drawCircle(color = tint, radius = 5.5f, center = Offset(14.8f, 11f), style = stroke)
            drawLine(tint, Offset(12f, 6.5f), Offset(12f, 17.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.VISIBILITY -> {
            drawOval(color = tint, topLeft = Offset(3.5f, 7.5f), size = Size(17f, 9f), style = stroke)
            drawCircle(color = tint, radius = 2.6f, center = Offset(12f, 12f))
        }

        AituIconKind.SECURITY -> {
            path.moveTo(12f, 3.8f)
            path.lineTo(18.5f, 6.4f)
            path.lineTo(18.5f, 12.2f)
            path.cubicTo(18.5f, 16f, 15.6f, 18.8f, 12f, 20.2f)
            path.cubicTo(8.4f, 18.8f, 5.5f, 16f, 5.5f, 12.2f)
            path.lineTo(5.5f, 6.4f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.INFO -> {
            drawCircle(color = tint, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
            drawCircle(color = tint, radius = 1f, center = Offset(12f, 8f))
            drawLine(tint, Offset(12f, 11f), Offset(12f, 16.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.STORAGE -> {
            drawRoundRect(color = tint, topLeft = Offset(4.5f, 4.5f), size = Size(15f, 6.5f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            drawRoundRect(color = tint, topLeft = Offset(4.5f, 13f), size = Size(15f, 6.5f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            drawCircle(color = tint, radius = 1f, center = Offset(16f, 7.8f))
            drawCircle(color = tint, radius = 1f, center = Offset(16f, 16.2f))
        }

        AituIconKind.LOCK_OPEN -> {
            drawRoundRect(color = tint, topLeft = Offset(5.5f, 11f), size = Size(13f, 8.5f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            path.moveTo(8.5f, 11f)
            path.lineTo(8.5f, 7.8f)
            path.cubicTo(8.5f, 5.2f, 14f, 4.8f, 15.2f, 7.2f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.DELETE_SWEEP, AituIconKind.DELETE_FOREVER -> {
            drawLine(tint, Offset(5.5f, 7f), Offset(18.5f, 7f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(9.5f, 4.8f), Offset(14.5f, 4.8f), strokeWidth = stroke.width, cap = stroke.cap)
            drawRoundRect(color = tint, topLeft = Offset(7f, 7f), size = Size(10f, 12.2f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            drawLine(tint, Offset(9.5f, 10.5f), Offset(14.5f, 15.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(14.5f, 10.5f), Offset(9.5f, 15.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.DOCUMENT -> {
            drawRoundRect(color = tint, topLeft = Offset(5.5f, 4f), size = Size(13f, 16f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            drawLine(tint, Offset(8.5f, 9f), Offset(15.5f, 9f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(8.5f, 12.5f), Offset(15.5f, 12.5f), strokeWidth = stroke.width, cap = stroke.cap)
            drawLine(tint, Offset(8.5f, 16f), Offset(13f, 16f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.EDIT -> {
            path.moveTo(15.5f, 5.2f)
            path.lineTo(18.8f, 8.5f)
            path.lineTo(9.2f, 18.1f)
            path.lineTo(5.2f, 18.8f)
            path.lineTo(5.9f, 14.8f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.ARROW_UP -> {
            drawLine(tint, Offset(12f, 18f), Offset(12f, 6f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(7.2f, 10.8f)
            path.lineTo(12f, 6f)
            path.lineTo(16.8f, 10.8f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.ARROW_DOWN -> {
            drawLine(tint, Offset(12f, 6f), Offset(12f, 18f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(7.2f, 13.2f)
            path.lineTo(12f, 18f)
            path.lineTo(16.8f, 13.2f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.BATTERY -> {
            drawRoundRect(color = tint, topLeft = Offset(7f, 5.5f), size = Size(10f, 14.5f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
            drawLine(tint, Offset(10f, 4f), Offset(14f, 4f), strokeWidth = stroke.width, cap = stroke.cap)
            if (active) {
                drawRect(color = softFill, topLeft = Offset(8.5f, 12.5f), size = Size(7f, 6f))
            }
            path.moveTo(12.8f, 8.2f)
            path.lineTo(10.5f, 12.2f)
            path.lineTo(13.5f, 12.2f)
            path.lineTo(11.2f, 16.5f)
            drawPath(path, color = tint, style = stroke)
        }

        AituIconKind.VOLUME_UP -> {
            path.moveTo(5f, 10f)
            path.lineTo(8.5f, 10f)
            path.lineTo(12.5f, 6.5f)
            path.lineTo(12.5f, 17.5f)
            path.lineTo(8.5f, 14f)
            path.lineTo(5f, 14f)
            path.close()
            if (active) drawPath(path, color = softFill)
            drawPath(path, color = tint, style = stroke)
            drawArc(color = tint, startAngle = -45f, sweepAngle = 90f, useCenter = false, topLeft = Offset(14f, 9f), size = Size(3f, 6f), style = stroke)
            drawArc(color = tint, startAngle = -55f, sweepAngle = 110f, useCenter = false, topLeft = Offset(14.5f, 6.5f), size = Size(5f, 11f), style = stroke)
        }

        AituIconKind.VISIBILITY_OFF -> {
            drawOval(color = tint, topLeft = Offset(3.5f, 7.5f), size = Size(17f, 9f), style = stroke)
            drawCircle(color = tint, radius = 2.4f, center = Offset(12f, 12f), style = stroke)
            drawLine(tint, Offset(5f, 18.5f), Offset(19f, 5.5f), strokeWidth = stroke.width, cap = stroke.cap)
        }

        AituIconKind.SWIPE -> {
            drawLine(tint, Offset(5.5f, 9.5f), Offset(18.5f, 9.5f), strokeWidth = stroke.width, cap = stroke.cap)
            path.moveTo(8.5f, 6.5f)
            path.lineTo(5.5f, 9.5f)
            path.lineTo(8.5f, 12.5f)
            drawPath(path, color = tint, style = stroke)
            path.reset()
            path.moveTo(15.5f, 6.5f)
            path.lineTo(18.5f, 9.5f)
            path.lineTo(15.5f, 12.5f)
            drawPath(path, color = tint, style = stroke)
            drawRoundRect(color = tint, topLeft = Offset(7f, 14.5f), size = Size(10f, 5f), cornerRadius = CornerRadius(2f, 2f), style = stroke)
        }
    }
}

private fun DrawScope.drawCloudSilhouette(
    path: Path,
    tint: Color,
    softFill: Color,
    active: Boolean,
    stroke: Stroke
) {
    path.reset()
    path.moveTo(6.8f, 18.6f)
    path.lineTo(15.2f, 18.6f)
    path.cubicTo(17.2f, 18.6f, 18.5f, 17.2f, 18.5f, 15.4f)
    path.cubicTo(18.5f, 13.8f, 17.3f, 12.5f, 15.7f, 12.3f)
    path.cubicTo(15.0f, 10.3f, 12.9f, 9.3f, 10.7f, 9.9f)
    path.cubicTo(9.1f, 10.3f, 8.1f, 11.5f, 7.8f, 12.7f)
    path.cubicTo(5.6f, 12.7f, 4.0f, 14.1f, 4.0f, 15.8f)
    path.cubicTo(4.0f, 17.4f, 5.2f, 18.6f, 6.8f, 18.6f)
    path.close()
    if (active) drawPath(path, color = softFill)
    drawPath(path, color = tint, style = stroke)
}

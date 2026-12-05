package com.csorca.orcaaitu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.csorca.orcaaitu.domain.alarm.ParsedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PixelTaskVisualState {
    UPCOMING,
    IMMINENT,
    COMPLETED,
    CANCELLED
}

data class RoundedRectBorderSample(
    val x: Float,
    val y: Float,
    val nx: Float,
    val ny: Float
)

internal fun resolvePixelTaskVisualState(
    isCompleted: Boolean,
    isCancelled: Boolean,
    isToDoSection: Boolean,
    isPinned: Boolean,
    parsedDeadline: ParsedDateTime?
): PixelTaskVisualState = when {
    isCancelled -> PixelTaskVisualState.CANCELLED
    isCompleted -> PixelTaskVisualState.COMPLETED
    isToDoSection || isPinned || (parsedDeadline != null && !parsedDeadline.isFarFuture) -> PixelTaskVisualState.IMMINENT
    else -> PixelTaskVisualState.UPCOMING
}

/**
 * Exact arc-length parameterization clockwise from top-left tangent on `[0..w] x [0..h]`
 * with corner radius [r]. Handles degenerate or tiny dimensions cleanly with zero NaN.
 */
internal fun roundedRectBorderPoint(
    w: Float,
    h: Float,
    r: Float,
    dist: Float
): RoundedRectBorderSample {
    if (w <= 0f || h <= 0f) {
        return RoundedRectBorderSample(0f, 0f, 0f, -1f)
    }
    val cr = r.coerceIn(0f, min(w * 0.5f, h * 0.5f))
    val straightTop = max(0f, w - 2f * cr)
    val straightSide = max(0f, h - 2f * cr)
    val arcLen = (PI.toFloat() * 0.5f) * cr
    val total = 2f * straightTop + 2f * straightSide + 4f * arcLen
    if (total <= 1e-4f) {
        return RoundedRectBorderSample(w * 0.5f, 0f, 0f, -1f)
    }

    var d = ((dist % total) + total) % total

    if (d < straightTop) {
        return RoundedRectBorderSample(cr + d, 0f, 0f, -1f)
    }
    d -= straightTop

    if (d < arcLen && arcLen > 1e-4f) {
        val a = -PI.toFloat() * 0.5f + (d / arcLen) * (PI.toFloat() * 0.5f)
        val ca = cos(a)
        val sa = sin(a)
        return RoundedRectBorderSample(w - cr + ca * cr, cr + sa * cr, ca, sa)
    }
    d -= arcLen

    if (d < straightSide) {
        return RoundedRectBorderSample(w, cr + d, 1f, 0f)
    }
    d -= straightSide

    if (d < arcLen && arcLen > 1e-4f) {
        val a = (d / arcLen) * (PI.toFloat() * 0.5f)
        val ca = cos(a)
        val sa = sin(a)
        return RoundedRectBorderSample(w - cr + ca * cr, h - cr + sa * cr, ca, sa)
    }
    d -= arcLen

    if (d < straightTop) {
        return RoundedRectBorderSample(w - cr - d, h, 0f, 1f)
    }
    d -= straightTop

    if (d < arcLen && arcLen > 1e-4f) {
        val a = PI.toFloat() * 0.5f + (d / arcLen) * (PI.toFloat() * 0.5f)
        val ca = cos(a)
        val sa = sin(a)
        return RoundedRectBorderSample(cr + ca * cr, h - cr + sa * cr, ca, sa)
    }
    d -= arcLen

    if (d < straightSide) {
        return RoundedRectBorderSample(0f, h - cr - d, -1f, 0f)
    }
    d -= straightSide

    val a = if (arcLen > 1e-4f) {
        PI.toFloat() + (d / arcLen) * (PI.toFloat() * 0.5f)
    } else {
        PI.toFloat() * 1.25f
    }
    val ca = cos(a)
    val sa = sin(a)
    return RoundedRectBorderSample(cr + ca * cr, cr + sa * cr, ca, sa)
}

private val LEAF_YOUNG_R = arrayOf("..LL.", ".LMM.", "DMM..", ".D...")
private val LEAF_YOUNG_L = arrayOf(".LL..", ".MML.", "..MMD", "...D.")
private val LEAF_MATURE_UR = arrayOf("...LLL.", ".LLMMMD", "DDMMM..", "DD.....")
private val LEAF_MATURE_DL = arrayOf(".....DD", "..MMMDD", "DMMMLL.", ".LLL...")
private val LEAF_MATURE_DIAG = arrayOf("..LL..", ".LMMD.", "DMMMD.", ".DDD..")

private val COL_YOUNG_D = Color(0xFF3D9956)
private val COL_YOUNG_M = Color(0xFF68C97E)
private val COL_YOUNG_L = Color(0xFFBCEF92)
private val COL_TENDRIL = Color(0xFF92E39B)

private val COL_LEAF_D = Color(0xFF2D5A36)
private val COL_LEAF_M = Color(0xFF4A8B4B)
private val COL_LEAF_L = Color(0xFF86C465)

private val COL_BARK_DARK = Color(0xFF4A3222)
private val COL_BARK_MID = Color(0xFF6E4B32)
private val COL_BARK_LIGHT = Color(0xFF966A47)
private val COL_BARK_ALT = Color(0xFF5C3D28)

private val COL_MOSS_3 = Color(0xFFA3C48A)
private val COL_MOSS_2 = Color(0xFF6B9464)
private val COL_MOSS_1 = Color(0xFF48704F)
private val COL_MOSS_0 = Color(0xFF2F523A)
private val COL_MOSS_RIM_B = Color(0xFF9BB87E)
private val COL_MOSS_DK_B = Color(0xFF3E6548)

private val COL_STONE_DARK = Color(0xFF1E293B)
private val COL_STONE_MID = Color(0xFF475569)
private val COL_STONE_EDGE = Color(0xFF334155)
private val COL_STONE_LIGHT = Color(0xFFCBD5E1)
private val COL_STONE_TOP = Color(0xFFE2E8F0)
private val COL_STONE_ALT = Color(0xFF94A3B8)
private val COL_CRACK_DARK = Color(0x471E293B)
private val COL_CRACK_LIGHT = Color(0x6BFFFFFF)

private val COL_DEW_SKY = Color(0xFFBAE6FD)
private val COL_MUSH_STEM = Color(0xFFE7E5E4)

internal fun computePixelPanelStepPx(density: Float): Float =
    max(2f, (1.9f * max(1f, density)).roundToInt().toFloat())

internal fun resolvePixelPanelCornerArcDists(w: Float, h: Float, r: Float): FloatArray {
    if (w <= 0f || h <= 0f) return floatArrayOf(0f, 0f, 0f, 0f)
    val cr = r.coerceIn(0f, min(w * 0.5f, h * 0.5f))
    val straightTop = max(0f, w - 2f * cr)
    val straightSide = max(0f, h - 2f * cr)
    val arcLen = (PI.toFloat() * 0.5f) * cr
    val total = 2f * straightTop + 2f * straightSide + 4f * arcLen
    return floatArrayOf(
        total - arcLen * 0.5f,                                         // Top-Left mid
        straightTop + arcLen * 0.5f,                                   // Top-Right mid
        straightTop + arcLen + straightSide + arcLen * 0.5f,           // Bottom-Right mid
        2f * straightTop + 2f * arcLen + straightSide + arcLen * 0.5f  // Bottom-Left mid
    )
}

/**
 * Lightweight, restrained Pixel Nature panel frame for larger cards/containers
 * (History, Notes, Settings). Keeps interiors spacious & readable while giving
 * cards cohesive 16-bit stepped corners and sunlit sage rim accents.
 * Uses [drawWithCache] so `onDrawWithContent` performs zero per-frame heap allocations.
 */
fun Modifier.pixelPanelFrame(
    accentColor: Color = Color(0xFF4A8B4B),
    cornerRadiusDp: Dp = 14.dp,
    subtle: Boolean = false
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }

    val p = computePixelPanelStepPx(density)
    val r = cornerRadiusDp.toPx().coerceIn(0f, min(w * 0.45f, h * 0.45f))
    val cornerRadius = CornerRadius(r, r)
    val rimStroke = Stroke(width = if (subtle) 1.15.dp.toPx() else 1.4.dp.toPx())
    val rimCol = if (subtle) Color(0x9A558B65) else Color(0xCC3E734E)

    val insetX = max(r + p, p * 4f)
    val stripW = w - insetX * 2f
    val hasStrips = stripW > p * 2f
    val topHlCol = if (subtle) Color(0x96FFFFFF) else Color(0xD0FFFFFF)
    val botShCol = if (subtle) Color(0x282D5A36) else Color(0x402D5A36)
    val topHlPos = Offset(insetX, p * 0.45f)
    val botShPos = Offset(insetX, h - p)
    val stripSize = Size(stripW, p * 0.55f)

    val cornerDists = resolvePixelPanelCornerArcDists(w, h, r)
    val c0 = roundedRectBorderPoint(w, h, r, cornerDists[0])
    val c1 = roundedRectBorderPoint(w, h, r, cornerDists[1])
    val c2 = roundedRectBorderPoint(w, h, r, cornerDists[2])
    val c3 = roundedRectBorderPoint(w, h, r, cornerDists[3])

    val studDark = if (subtle) Color(0xA64A7C59) else COL_LEAF_D
    val studLight = if (subtle) Color(0xB8BAE6FD) else COL_DEW_SKY
    val trAccentCol = accentColor.copy(alpha = 0.78f)
    val blLeafCol = COL_LEAF_M.copy(alpha = 0.80f)

    onDrawWithContent {
        drawContent()
        drawRoundRect(
            color = rimCol,
            cornerRadius = cornerRadius,
            style = rimStroke
        )
        if (hasStrips) {
            drawRect(color = topHlCol, topLeft = topHlPos, size = stripSize)
            drawRect(color = botShCol, topLeft = botShPos, size = stripSize)
        }

        pxRect(c0.x - p * 0.5f, c0.y - p * 0.5f, studDark, p, p, p)
        pxRect(c0.x - c0.nx * p - p * 0.5f, c0.y - c0.ny * p - p * 0.5f, studLight, p, p, p)

        pxRect(c1.x - p * 0.5f, c1.y - p * 0.5f, studDark, p, p, p)
        pxRect(c1.x - c1.nx * p - p * 0.5f, c1.y - c1.ny * p - p * 0.5f, studLight, p, p, p)

        pxRect(c2.x - p * 0.5f, c2.y - p * 0.5f, studDark, p, p, p)
        pxRect(c3.x - p * 0.5f, c3.y - p * 0.5f, studDark, p, p, p)

        if (!subtle) {
            pxRect(c1.x - p * 2f, c1.y - p * 1.4f, trAccentCol, p, p, p)
            pxRect(c1.x - p, c1.y - p * 1.4f, COL_LEAF_L, p, p, p)
            pxRect(c3.x + p, c3.y + p * 0.4f, blLeafCol, p, p, p)
        }
    }
}

fun aituThemeShape(isPixelNature: Boolean, cornerRadiusDp: Dp): Shape =
    RoundedCornerShape(if (isPixelNature) 4.dp else cornerRadiusDp)

fun Modifier.aituThemedPanel(
    isPixelNature: Boolean,
    fillColor: Color,
    borderColor: Color,
    accentColor: Color = borderColor,
    cornerRadiusDp: Dp = 10.dp,
    subtle: Boolean = true
): Modifier {
    val shape = RoundedCornerShape(if (isPixelNature) 4.dp else cornerRadiusDp)
    return if (isPixelNature) {
        this
            .background(fillColor, shape)
            .pixelPanelFrame(
                accentColor = accentColor,
                cornerRadiusDp = 4.dp,
                subtle = subtle
            )
    } else {
        this
            .clip(shape)
            .background(fillColor, shape)
            .border(1.dp, borderColor, shape)
    }
}

fun Modifier.aituButtonFrame(
    isPixelNature: Boolean,
    accentColor: Color,
    subtle: Boolean = false
): Modifier = if (isPixelNature) {
    pixelPanelFrame(accentColor = accentColor, cornerRadiusDp = 4.dp, subtle = subtle)
} else {
    this
}

internal fun Modifier.pixelTaskCardFrame(
    state: PixelTaskVisualState,
    seed: Int,
    cornerRadiusDp: Dp = 10.dp
): Modifier = composed {
    drawWithContent {
        val p = max(2f, (1.9f * density).roundToInt().toFloat())
        val r = cornerRadiusDp.toPx()

        // Inner hairline stone cracks drawn behind task text for Cancelled cards
        if (state == PixelTaskVisualState.CANCELLED) {
            drawCancelledInnerCracks(size.width, size.height, seed, p)
        }

        drawContent()

        // Exact-perimeter outer botanical/stone decorator (0px gap against rounded card border)
        when (state) {
            PixelTaskVisualState.UPCOMING -> drawUpcomingSprouts(size.width, size.height, r, seed, p)
            PixelTaskVisualState.IMMINENT -> drawImminentWoodyVine(size.width, size.height, r, seed, p)
            PixelTaskVisualState.COMPLETED -> drawCompletedMoss(size.width, size.height, r, seed, p)
            PixelTaskVisualState.CANCELLED -> drawCancelledStoneNotches(size.width, size.height, r, seed, p)
        }
    }
}

private fun DrawScope.pxRect(x: Float, y: Float, col: Color, wPx: Float, hPx: Float, step: Float) {
    val qx = floor(x / step) * step
    val qy = floor(y / step) * step
    drawRect(color = col, topLeft = Offset(qx, qy), size = Size(wPx, hPx))
}

private fun DrawScope.stampLeaf(
    grid: Array<String>,
    ox: Float,
    oy: Float,
    colD: Color,
    colM: Color,
    colL: Color,
    step: Float
) {
    for (ry in grid.indices) {
        val row = grid[ry]
        for (rx in row.indices) {
            val col = when (row[rx]) {
                'D' -> colD
                'M' -> colM
                'L' -> colL
                else -> continue
            }
            pxRect(ox + rx * step, oy + ry * step, col, step, step, step)
        }
    }
}

private fun DrawScope.drawUpcomingSprouts(w: Float, h: Float, r: Float, seed: Int, p: Float) {
    drawRoundRect(
        color = Color(0xD886EFAC),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.2.dp.toPx())
    )
    val cr = min(r, min(w * 0.5f, h * 0.5f))
    val straightTop = max(0f, w - 2f * cr)
    val arcLen = (PI.toFloat() * 0.5f) * cr
    val straightSide = max(0f, h - 2f * cr)
    val total = 2f * straightTop + 2f * straightSide + 4f * arcLen
    // Rotate corner between TR and BL depending on seed, plus subtle edge offset for variety
    val halfFlip = if ((seed and 1) == 0) 0f else total * 0.5f
    val jitter = (((seed ushr 2) and 3) - 1.5f) * (p * 3f)
    val startD = halfFlip + straightTop * 0.66f + jitter
    val span = straightTop * 0.34f + arcLen + straightSide * 0.50f

    var d = 0f
    var idx = 0
    while (d <= span) {
        val pt = roundedRectBorderPoint(w, h, r, startD + d)
        val wave = sin(d * 0.14f) * (p * 0.6f)
        val px = pt.x + pt.nx * (p * 0.3f + wave)
        val py = pt.y + pt.ny * (p * 0.3f + wave)
        pxRect(px - p * 0.5f, py - p * 0.5f, if (idx % 3 == 0) COL_YOUNG_D else COL_YOUNG_M, p, p, p)
        d += p
        idx++
    }

    val pCurl = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.18f)
    val sign = if (halfFlip == 0f) 1f else -1f
    pxRect(pCurl.x, pCurl.y - sign * p, COL_TENDRIL, p, p, p)
    pxRect(pCurl.x - p * sign, pCurl.y - sign * 2f * p, COL_TENDRIL, p, p, p)
    pxRect(pCurl.x - p * 2f * sign, pCurl.y - sign * 2f * p, COL_TENDRIL, p, p, p)
    pxRect(pCurl.x - p * 2f * sign, pCurl.y - sign * p, COL_TENDRIL, p, p, p)

    val pLeaf1 = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.34f + arcLen * 0.35f)
    stampLeaf(LEAF_YOUNG_R, pLeaf1.x - p, pLeaf1.y - p * 3.5f, COL_YOUNG_D, COL_YOUNG_M, COL_YOUNG_L, p)
    val pLeaf2 = roundedRectBorderPoint(w, h, r, startD + straightTop * 0.34f + arcLen + straightSide * 0.25f)
    stampLeaf(LEAF_YOUNG_L, pLeaf2.x - p, pLeaf2.y - p, COL_YOUNG_D, COL_YOUNG_M, COL_YOUNG_L, p)

    // Tiny sunlit morning dewdrop glint
    pxRect(pLeaf1.x + p * 3f, pLeaf1.y - p * 4.5f, COL_DEW_SKY, p, p, p)
    pxRect(pLeaf1.x + p * 4f, pLeaf1.y - p * 4.5f, Color.White, p, p, p)
}

private fun DrawScope.drawImminentWoodyVine(w: Float, h: Float, r: Float, seed: Int, p: Float) {
    drawRoundRect(
        color = Color(0xD64A8B4B),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.3.dp.toPx())
    )
    val cr = min(r, min(w * 0.5f, h * 0.5f))
    val straightTop = max(0f, w - 2f * cr)
    val arcLen = (PI.toFloat() * 0.5f) * cr
    val straightSide = max(0f, h - 2f * cr)
    val total = 2f * straightTop + 2f * straightSide + 4f * arcLen

    // Vary primary corner across top-left vs bottom-right + shift along perimeter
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
        val bx = pt.x + pt.nx * (p * 0.25f + wiggle) - p
        val by = pt.y + pt.ny * (p * 0.25f + wiggle) - p
        val trunkSz = if (taper > 0.7f) p * 2f else p
        pxRect(bx, by, COL_BARK_DARK, trunkSz, trunkSz, p)
        pxRect(
            bx + if (pt.nx >= 0f) 0f else p,
            by,
            if (tick % 3 == 0) COL_BARK_LIGHT else COL_BARK_MID,
            p,
            p,
            p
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
        val bx = pt.x + pt.nx * (p * 0.25f + wiggle) - p * 0.5f
        val by = pt.y + pt.ny * (p * 0.25f + wiggle) - p * 0.5f
        pxRect(bx, by, if (tick % 3 == 0) COL_BARK_LIGHT else COL_BARK_ALT, p * 1.4f, p * 1.4f, p)
        t += p
        tick++
    }

    val leafStops = arrayOf(
        Triple(startLeft + straightSide * 0.20f, LEAF_MATURE_DIAG, Offset(-5f * p, -2f * p)),
        Triple(startLeft + straightSide * 0.55f, LEAF_MATURE_UR, Offset(-5.5f * p, -3f * p)),
        Triple(cornerBase + total - arcLen * 0.35f, LEAF_MATURE_UR, Offset(-2f * p, -4f * p)),
        Triple(cornerBase + straightTop * 0.12f, LEAF_MATURE_UR, Offset(-p, -3.5f * p)),
        Triple(cornerBase + straightTop * 0.28f, LEAF_MATURE_DL, Offset(-p, -0.5f * p)),
        Triple(cornerBase + straightTop * 0.40f, LEAF_YOUNG_R, Offset(-p, -3f * p)),
        Triple(startBR + straightSide * 0.32f, LEAF_MATURE_DIAG, Offset(-0.5f * p, -2f * p)),
        Triple(startBR + straightSide * 0.55f + arcLen * 0.55f, LEAF_MATURE_DL, Offset(-2f * p, -p))
    )
    for (i in leafStops.indices) {
        val (dist, sprite, off) = leafStops[i]
        val pt = roundedRectBorderPoint(w, h, r, dist)
        val isYoungAccent = (i == 5)
        stampLeaf(
            grid = sprite,
            ox = pt.x + off.x,
            oy = pt.y + off.y,
            colD = if (isYoungAccent) COL_YOUNG_D else COL_LEAF_D,
            colM = if (isYoungAccent) COL_YOUNG_M else COL_LEAF_M,
            colL = if (isYoungAccent) COL_YOUNG_L else COL_LEAF_L,
            step = p
        )
    }

    // Seed-varied tiny wildflowers in bark forks
    val flowerPalIdx = (seed ushr 1) and 3
    val petal1 = when (flowerPalIdx) {
        0 -> Color(0xFFFEF08A)
        1 -> Color(0xFFFBCFE8)
        2 -> Color(0xFFBAE6FD)
        else -> Color(0xFFFFFFFF)
    }
    val center1 = if (flowerPalIdx == 1) Color(0xFFDB2777) else Color(0xFFD97706)

    val flSpots = arrayOf(
        roundedRectBorderPoint(w, h, r, cornerBase + total - arcLen * 0.15f) to Offset(-p, -4f * p),
        roundedRectBorderPoint(w, h, r, cornerBase + straightTop * 0.21f) to Offset(0f, -3f * p),
        roundedRectBorderPoint(w, h, r, startBR + straightSide * 0.55f + arcLen * 0.35f) to Offset(0f, 0f)
    )
    flSpots.forEachIndexed { idx, (pt, off) ->
        val fx = pt.x + off.x
        val fy = pt.y + off.y
        val pet = if (idx == 0) petal1 else if (idx == 1) Color(0xFFFBCFE8) else Color(0xFFFFFFFF)
        val cen = if (idx == 0) center1 else if (idx == 1) Color(0xFFDB2777) else Color(0xFFFACC15)
        pxRect(fx - p, fy, pet, p, p, p)
        pxRect(fx + p, fy, pet, p, p, p)
        pxRect(fx, fy - p, pet, p, p, p)
        pxRect(fx, fy + p, pet, p, p, p)
        pxRect(fx, fy, cen, p, p, p)
    }
}

private fun DrawScope.drawCompletedMoss(w: Float, h: Float, r: Float, seed: Int, p: Float) {
    drawRoundRect(
        color = Color(0xD86B9464),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.25.dp.toPx())
    )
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
            pxRect(
                pt.x + pt.nx * (offStep * p) - p * 0.5f,
                pt.y + pt.ny * (offStep * p) - p * 0.5f,
                col,
                p,
                p,
                p
            )
        }
        if (t > arcLen && stepIdx % 7 == 0) {
            val hangCount = 1 + ((stepIdx + seed) and 1)
            for (hk in 1..hangCount) {
                pxRect(
                    pt.x - p * 0.5f,
                    pt.y + hk * p,
                    if (hk == hangCount) COL_MOSS_0 else COL_MOSS_1,
                    p,
                    p,
                    p
                )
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
            pxRect(
                pt.x + pt.nx * (offStep * p) - p * 0.5f,
                pt.y + pt.ny * (offStep * p) - p * 0.5f,
                if (offStep < 0) COL_MOSS_RIM_B else COL_MOSS_DK_B,
                p,
                p,
                p
            )
        }
        t += p
    }

    // Woodland mushrooms anchored snugly onto the top moss curve
    val mShift = baseRot * 0.9f + (((seed ushr 2) and 3) * p * 2f)
    val mushDists = floatArrayOf(straightTop * 0.08f + mShift, straightTop * 0.14f + mShift)
    for (i in 0..1) {
        val pt = roundedRectBorderPoint(w, h, r, mushDists[i])
        val mx = pt.x
        val my = pt.y - p * 1.5f
        val cap = if ((i + seed) % 2 == 0) Color(0xFFE11D48) else Color(0xFFD97706)
        val hi = if ((i + seed) % 2 == 0) Color(0xFFFDA4AF) else Color(0xFFFCD34D)
        val dot = if ((i + seed) % 2 == 0) Color(0xFFFFF1F2) else Color(0xFFFFFBEB)
        pxRect(mx, my - p, COL_MUSH_STEM, p, p * 2f, p)
        pxRect(mx - p, my - p * 3f, cap, p * 3f, p * 2f, p)
        pxRect(mx, my - p * 4f, hi, p, p, p)
        pxRect(mx + p, my - p * 3f, dot, p, p, p)
    }
}

private fun DrawScope.drawCrackPolyline(pts: FloatArray, p: Float, dark: Color, light: Color) {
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
            val x = x0 + (x1 - x0) * frac
            val y = y0 + (y1 - y0) * frac
            pxRect(x, y + p, light, p, p, p)
            pxRect(x, y, dark, p, p, p)
            k += p
        }
    }
}

private fun DrawScope.drawCancelledInnerCracks(w: Float, h: Float, seed: Int, p: Float) {
    val variant = (seed and 3)
    val trX = w * (0.64f + variant * 0.05f)
    val blX = w * (0.18f + (3 - variant) * 0.05f)
    drawCrackPolyline(
        floatArrayOf(trX, 0f, trX - 5f * p, 6f * p, trX - 12f * p, 11f * p, trX - 18f * p, 16f * p),
        p,
        COL_CRACK_DARK,
        COL_CRACK_LIGHT
    )
    drawCrackPolyline(
        floatArrayOf(trX - 5f * p, 6f * p, trX - p, 12f * p),
        p,
        COL_CRACK_DARK,
        COL_CRACK_LIGHT
    )
    drawCrackPolyline(
        floatArrayOf(blX, h, blX + 6f * p, h - 6f * p, blX + 13f * p, h - 11f * p),
        p,
        COL_CRACK_DARK,
        COL_CRACK_LIGHT
    )
}

private fun DrawScope.drawCancelledStoneNotches(w: Float, h: Float, r: Float, seed: Int, p: Float) {
    drawRoundRect(
        color = Color(0xDA475569),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.6.dp.toPx())
    )
    val cr = min(r, min(w * 0.5f, h * 0.5f))
    val straightTop = max(0f, w - 2f * cr)
    val arcLen = (PI.toFloat() * 0.5f) * cr
    val straightSide = max(0f, h - 2f * cr)
    val variant = (seed and 3)
    val trX = w * (0.64f + variant * 0.05f)
    val blX = w * (0.18f + (3 - variant) * 0.05f)

    // Beveled V-notch stone caps locked strictly onto the top & bottom crack origins
    val pTopCrack = roundedRectBorderPoint(w, h, r, max(p * 4f, trX - cr))
    pxRect(pTopCrack.x - p * 5f, pTopCrack.y - p, COL_STONE_MID, p * 9f, p * 2f, p)
    pxRect(pTopCrack.x - p * 2f, pTopCrack.y - p * 0.5f, COL_STONE_DARK, p * 3f, p * 2f, p)
    pxRect(pTopCrack.x - p * 4f, pTopCrack.y - p * 1.5f, COL_STONE_TOP, p * 3f, p, p)

    val botDist = straightTop + arcLen + straightSide + arcLen + max(p * 4f, w - blX - cr)
    val pBotCrack = roundedRectBorderPoint(w, h, r, botDist)
    pxRect(pBotCrack.x - p * 4f, pBotCrack.y - p, COL_STONE_MID, p * 8f, p * 2f, p)
    pxRect(pBotCrack.x - p, pBotCrack.y - p, COL_STONE_DARK, p * 3f, p * 2f, p)
    pxRect(pBotCrack.x + p, pBotCrack.y + p * 0.5f, COL_STONE_ALT, p * 3f, p, p)

    // Chipped corner (alternates BR vs TL with seed)
    val chipDist = if ((seed and 4) == 0) {
        straightTop + arcLen * 2f + straightSide
    } else {
        straightTop + arcLen
    }
    val chipPt = roundedRectBorderPoint(w, h, r, chipDist)
    pxRect(chipPt.x - p * 2.5f, chipPt.y - p * 2.5f, COL_STONE_EDGE, p * 3f, p * 3f, p)
    pxRect(chipPt.x - p * 1.5f, chipPt.y - p * 1.5f, COL_STONE_LIGHT, p * 2f, p, p)

    // Detached 2-tone pixel stone chips resting cleanly just outside the bottom border
    val chips = arrayOf(
        floatArrayOf(blX - 3f * p, h + 2f * p, 3f * p, 2f * p),
        floatArrayOf(blX + 3f * p, h + 4f * p, 2f * p, p),
        floatArrayOf(trX + 2f * p, h + 1.5f * p, 3f * p, 2f * p),
        floatArrayOf(trX + 7f * p, h + 3.5f * p, 2f * p, p)
    )
    for (c in chips) {
        pxRect(c[0], c[1], COL_STONE_LIGHT, c[2], c[3], p)
        pxRect(c[0], c[1] + c[3] - p, COL_STONE_MID, c[2], p, p)
    }
}

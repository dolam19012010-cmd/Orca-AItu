package com.csorca.orcaaitu.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.TypedValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil

private val GRID_SUN_CLOUD = arrayOf(
    "....Y...Y.....",
    ".Y..Y...Y..Y..",
    "..Y..OOO..Y...",
    "...OOYYYOO....",
    ".YYOYYYYYCC...",
    "...OYYCWWWWC..",
    "..OOYCWWWWWWC.",
    "..CCCWWWWWWWWC",
    ".CWWWWWWWWWWWC",
    ".CBBBBBBBBBBBC",
    "..CCCCCCCCCCC.",
    ".............."
)

private val GRID_MOON_CLOUD = arrayOf(
    ".......OOO....",
    "......OYYO....",
    ".....OYYO.....",
    ".....OYYO..P..",
    ".....OYYCC....",
    "....CCWWWWC...",
    "..CCWWWWWWWWC.",
    ".CWWWWWWWWWWWC",
    ".CBBBBBBBBBBBC",
    "..CCCCCCCCCCC.",
    "..............",
    ".............."
)

private val GRID_FAST = arrayOf(
    "......OOO.....",
    ".....OYYO.....",
    "....OYYO......",
    "...OYYYO......",
    "..OYYYYYYYYO..",
    "..OOOOOYYYO...",
    ".....OYYYO....",
    "....OYYO......",
    "...OYYO.......",
    "..OYOO........",
    "..OO..........",
    ".............."
)

private val GRID_BALANCED = arrayOf(
    "......TT......",
    "..TTTTTTTTTT..",
    "..T...TT...T..",
    ".T.T..TT..T.T.",
    "T...T.TT.T...T",
    "TTTTT.TT.TTTTT",
    ".BBB..TT..BBB.",
    "......TT......",
    "......TT......",
    "..TTTTTTTTTT..",
    "..............",
    ".............."
)

private val GRID_DEEP = arrayOf(
    "....OOOOOO....",
    "...OWWWWWWO...",
    "..OWWOOOOWWO..",
    "..OWOOTTOOWO..",
    "..OWWOOOOWWO..",
    "...OOOOOOOO...",
    "....OOOOOO....",
    ".....TTTT.....",
    ".....TTTT.....",
    "......TT......",
    "..............",
    ".............."
)

private val GRID_HOURGLASS = arrayOf(
    "..TTTTTTTTTT..",
    "...TFFFFFFT...",
    "...TFWWWWFT...",
    "....TFYYFT....",
    ".....TFFT.....",
    ".....TFFT.....",
    "....TFYYFT....",
    "...TFWYYWFT...",
    "...TYYYYYYT...",
    "..TTTTTTTTTT..",
    "..............",
    ".............."
)

private val GRID_HISTORY = arrayOf(
    "....TTTTTT....",
    "..TTFFFFFFTT..",
    ".TT........TT.",
    "TT....TT....TT",
    "T.....TT.....T",
    "T.....TTTT...T",
    "T......TT....T",
    "TT..........TT",
    ".TT........TT.",
    "..TT......TT..",
    "....TTTTTT....",
    ".............."
)

private val GRID_NOTES = arrayOf(
    "..TTTTTTTTTT..",
    ".TTFFFFFFFFTT.",
    ".TFTTTTTTTTFT.",
    ".TFFFFFFFFFFT.",
    ".TFTTTTTTTTFT.",
    ".TFFFFFFFFFFT.",
    ".TFTTTTTTFFFT.",
    ".TFFFFFFFFFFT.",
    ".TFFFFFFFFFFT.",
    ".TTFFFFFFFFTT.",
    "..TTTTTTTTTT..",
    ".............."
)

private val GRID_SETTINGS = arrayOf(
    "..............",
    "....TT........",
    "TTTTBBTTTTTTTT",
    "....TT........",
    "..............",
    "........TT....",
    "TTTTTTTTBBTTTT",
    "........TT....",
    "..............",
    "...TT.........",
    "TTTBBTTTTTTTTT",
    "...TT........."
)

private val GRID_CHAT_BUBBLE = arrayOf(
    "..TTTTTTTTTT..",
    ".TTFFFFFFFFTT.",
    ".TFTTFFFFTTFT.",
    ".TFFFFFFFFFFT.",
    ".TFTTTTTTFFFT.",
    ".TFFFFFFFFFFT.",
    "..TTTTTTTTTT..",
    "....TTT.......",
    "...TT.........",
    "..T...........",
    "..............",
    ".............."
)

private val GRID_SEND_ARROW = arrayOf(
    "..............",
    ".......TT.....",
    ".......TTT....",
    ".TTTTTTTTTT...",
    ".TTTTTTTTTTT..",
    ".TTTTTTTTTT...",
    ".......TTT....",
    ".......TT.....",
    "..............",
    ".............."
)

private val GRID_STOP_SQUARE = arrayOf(
    "............",
    "............",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "..TTTTTTTT..",
    "............",
    "............"
)

private val GRID_MIC = arrayOf(
    "....TTTT....",
    "...TTWWTT...",
    "...TTTTTT...",
    "...TTTTTT...",
    "...TTTTTT...",
    ".T..TTTT..T.",
    ".TT......TT.",
    "..TTTTTTTT..",
    ".....TT.....",
    ".....TT.....",
    "...TTTTTT...",
    "............"
)

private val GRID_ADVICE_SPARK = arrayOf(
    "......TT......",
    "......TT......",
    ".....TYYT.....",
    "....TYYYYT....",
    "..TTYYWWYYTT..",
    "TTTTYWWWWYTTTT",
    "..TTYYWWYYTT..",
    "....TYYYYT....",
    ".....TYYT.....",
    "......TT......",
    "......TT......",
    ".............."
)

private val GRID_TASKS_CHECK = arrayOf(
    "..TTTTTTTTTT..",
    ".TTFFFFFFFFTT.",
    ".TFFFFFFFFGGT.",
    ".TFFFFFFFGGGT.",
    ".TFFFFFFGGGFT.",
    ".TFGGFFGGGFFT.",
    ".TFGGGGGGFFFT.",
    ".TFFGGGGFFFFT.",
    ".TFFFGGFFFFFT.",
    ".TTFFFFFFFFTT.",
    "..TTTTTTTTTT..",
    ".............."
)

private val GRID_ALARM_CLOCK = arrayOf(
    ".TT......TT.",
    "T..TTTTTT..T",
    "..TTFFFFTT..",
    ".TFWWTWWFFT.",
    ".TFWWTWWFFT.",
    ".TFWWTTTFFT.",
    ".TFWWWWWWFT.",
    ".TTTTTTTTTT.",
    "..T......T..",
    "............"
)

private val GRID_PIN = arrayOf(
    "...TTTTTT...",
    "....TTTT....",
    "....TTTT....",
    "...TFFFFT...",
    "..TTTTTTTT..",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    "............"
)

private val GRID_LOCK = arrayOf(
    "....TTTT....",
    "...TT..TT...",
    "...T....T...",
    "..TTTTTTTT..",
    ".TTFFFFFFTT.",
    ".TFFFTTFFFT.",
    ".TFFFTTFFFT.",
    ".TFFFFFFFFT.",
    ".TTFFFFFFTT.",
    "..TTTTTTTT..",
    "............",
    "............"
)

private val GRID_BOOKMARK = arrayOf(
    "...TTTTTT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TFFFFT...",
    "...TT..TT...",
    "...T....T...",
    "............",
    "............"
)

private val GRID_SEARCH = arrayOf(
    "....TTTT....",
    "..TTFFFFTT..",
    ".TT......TT.",
    ".T........T.",
    ".T........T.",
    ".TT......TT.",
    "..TTFFFFTT..",
    "....TTTT.TT.",
    "..........TT",
    "...........T",
    "............",
    "............"
)

private val GRID_TRASH = arrayOf(
    "....TTTT....",
    "..TTTTTTTT..",
    ".TT......TT.",
    "..TTTTTTTT..",
    "...T.TT.T...",
    "...T.TT.T...",
    "...T.TT.T...",
    "...T.TT.T...",
    "...T.TT.T...",
    "...TTTTTT...",
    "............",
    "............"
)

private val GRID_RESTORE = arrayOf(
    "....TTTTTT..",
    "..TT......TT",
    ".TT........T",
    "TTTT.......T",
    "TTT........T",
    ".T.........T",
    "..........TT",
    "..TT....TTT.",
    "....TTTTT...",
    "............",
    "............",
    "............"
)

private val GRID_COPY = arrayOf(
    ".TTTTTT.....",
    ".T....T.....",
    ".T..TTTTTTT.",
    ".T..TFFFFFT.",
    ".TTTTFFFFFT.",
    "....TFFFFFT.",
    "....TFFFFFT.",
    "....TFFFFFT.",
    "....TTTTTTT.",
    "............",
    "............",
    "............"
)

private val GRID_PLUS = arrayOf(
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".TTTTTTTTTT.",
    ".TTTTTTTTTT.",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    "............",
    "............"
)

private val GRID_CHECK = arrayOf(
    "............",
    ".........TT.",
    "........TTT.",
    ".......TTT..",
    ".TT...TTT...",
    ".TTT.TTT....",
    "..TTTTT.....",
    "...TTT......",
    "....T.......",
    "............"
)

private val GRID_PALETTE = arrayOf(
    "...TTTTTT...",
    "..TTFFFFTT..",
    ".TFYYFFRFFT.",
    "TFYFFFFFFBFT",
    "TFFFFFFFFFFT",
    "TFFFFGFFFFFT",
    ".TFFFFFFFFT.",
    "..TTFFFFTT..",
    "...TTTTTT...",
    "............"
)

private val GRID_PHOTO = arrayOf(
    ".TTTTTTTTTT.",
    ".TFFFFFFFFT.",
    ".TFYYFFGGGT.",
    ".TFFFFGGGGT.",
    ".TFFGGGGGGT.",
    ".TFGGGGGGGT.",
    ".TGGGGGGGGT.",
    ".TTTTTTTTTT.",
    "............",
    "............"
)

private val GRID_MODE_CLEAR = arrayOf(
    "..TTTTTTTT..",
    ".TTFFFFFFTT.",
    ".TFFFFFFFFT.",
    ".TFFFTTFFFT.",
    ".TFFFTTFFFT.",
    ".TFFFFFFFFT.",
    ".TTFFFFFFTT.",
    "..TTTTTTTT..",
    "............",
    "............"
)

private val GRID_MODE_BLUR = arrayOf(
    ".....TT.....",
    "....TFFT....",
    "...TFFFFT...",
    "..TFWWFFFT..",
    "..TFWFFFFT..",
    "..TFFFFFFT..",
    "...TFFFFT...",
    "....TTTT....",
    "............",
    "............"
)

private val GRID_MODE_DYNAMIC = arrayOf(
    "............",
    "...TTTTTT...",
    ".TTTFFFFTTT.",
    "TTFFTTTTFFTT",
    ".TTTFFFFTTT.",
    "...TTTTTT...",
    "............",
    "............"
)

private val GRID_CLOSE = arrayOf(
    "............",
    "..TT....TT..",
    "..TTT..TTT..",
    "...TTTTTT...",
    "....TTTT....",
    "...TTTTTT...",
    "..TTT..TTT..",
    "..TT....TT..",
    "............",
    "............"
)

private val GRID_HELP = arrayOf(
    "..TTTTTTTT..",
    ".TTFFFFFFTT.",
    "TTFFTTTTFFTT",
    "TFFT....TFFT",
    "TF......TFFT",
    "TF....TTTFFT",
    "TF...TTFFFFT",
    "TF...TTFFFFT",
    "TF........FT",
    "TT...TT...TT",
    ".TTTTTTTTTT.",
    "............"
)

private val GRID_EXPAND_MORE = arrayOf(
    "............",
    "............",
    "............",
    ".TT......TT.",
    ".TTT....TTT.",
    "..TTT..TTT..",
    "...TTTTTT...",
    "....TTTT....",
    ".....TT.....",
    "............",
    "............",
    "............"
)

private val GRID_LANGUAGE = arrayOf(
    "..TTTTTTTT..",
    ".TTFFTTFFTT.",
    "TTFFTFFTFFTT",
    "TFFFFTTFFFFT",
    "TTTTTTTTTTTT",
    "TFFFFTTFFFFT",
    "TTTTTTTTTTTT",
    "TFFFFTTFFFFT",
    "TTFFTFFTFFTT",
    ".TTFFTTFFTT.",
    "..TTTTTTTT..",
    "............"
)

private val GRID_NOTIFICATIONS = arrayOf(
    ".....TT.....",
    "...TTTTTT...",
    "..TTFFFFTT..",
    "..TFFFFFFT..",
    "..TFFFFFFT..",
    "..TFFFFFFT..",
    ".TTFFFFFFTT.",
    ".TFFFFFFFFT.",
    "TTTTTTTTTTTT",
    "............",
    "....TTTT....",
    "............"
)

private val GRID_KEY = arrayOf(
    "............",
    "..TTTT......",
    ".TTFFTT.....",
    ".TF..FT.....",
    ".TF..FTTTTTT",
    ".TTFFTTTTTTT",
    "..TTTT..TT.T",
    "........TT.T",
    "............",
    "............",
    "............",
    "............"
)

private val GRID_FILTER = arrayOf(
    ".TTTTTTTTTT.",
    ".TFFFFFFFFT.",
    "..TTFFFFTT..",
    "...TTFFTT...",
    "....TTTT....",
    "....TFFT....",
    "....TFFT....",
    "....TFFT....",
    "....TTT.....",
    ".....TT.....",
    "............",
    "............"
)

private val GRID_BRAIN = arrayOf(
    "..TTT..TTT..",
    ".TFFTTTTFFT.",
    "TFFWWTTWWFFT",
    "TFFTTTTTTFFT",
    "TFFFTTTTFFFT",
    "TFFTFFFFTFFT",
    ".TFFTTTTFFT.",
    "..TTFFFFTT..",
    "...TTTTTT...",
    "....TTTT....",
    "............",
    "............"
)

private val GRID_VISIBILITY = arrayOf(
    "............",
    "...TTTTTT...",
    ".TTTFFFFTTT.",
    "TTFFTTTTFFTT",
    "TF.TTWWTT.FT",
    "TF.TTTTTT.FT",
    "TTFFTTTTFFTT",
    ".TTTFFFFTTT.",
    "...TTTTTT...",
    "............",
    "............",
    "............"
)

private val GRID_SECURITY = arrayOf(
    ".TTTTTTTTTT.",
    ".TFFFFFFFFT.",
    ".TFWWFFWWFT.",
    ".TFWFFFFWFT.",
    ".TFFFTTFFFT.",
    "..TFTTTTFT..",
    "..TFFFFFFT..",
    "...TFFFFT...",
    "....TFFT....",
    ".....TT.....",
    "............",
    "............"
)

private val GRID_INFO = arrayOf(
    "..TTTTTTTT..",
    ".TTFFFFFFTT.",
    "TTFFFTTFFFTT",
    "TFFFFTTFFFFT",
    "TFFFFFFFFFFT",
    "TFFFFTTFFFFT",
    "TFFFFTTFFFFT",
    "TFFFFTTFFFFT",
    "TTFFFTTFFFTT",
    ".TTFFFFFFTT.",
    "..TTTTTTTT..",
    "............"
)

private val GRID_STORAGE = arrayOf(
    ".TTTTTTTTTT.",
    ".TFFFFFFFFT.",
    ".TFFFFFFWWT.",
    ".TTTTTTTTTT.",
    "............",
    ".TTTTTTTTTT.",
    ".TFFFFFFFFT.",
    ".TFFFFFFWWT.",
    ".TTTTTTTTTT.",
    "....TTTT....",
    "..TTTTTTTT..",
    "............"
)

private val GRID_LOCK_OPEN = arrayOf(
    "....TTTT....",
    "...TT..TT...",
    "...TT.......",
    "...TT.......",
    "..TTTTTTTT..",
    ".TTFFFFFFTT.",
    ".TFFFTTFFFT.",
    ".TFFFTTFFFT.",
    ".TFFFFFFFFT.",
    ".TTTTTTTTTT.",
    "............",
    "............"
)

private val GRID_DELETE_SWEEP = arrayOf(
    "....TTTT....",
    ".TTTTTTTTTT.",
    "..TFFFFFFT..",
    "..TF.TT.FT..",
    "..TF.TT.FT..",
    "..TF.TT.FT..",
    "..TF.TT.FT..",
    "..TFFFFFFT..",
    "..TTTTTTTT..",
    "............",
    "............",
    "............"
)

private val GRID_DELETE_FOREVER = arrayOf(
    "....TTTT....",
    ".TTTTTTTTTT.",
    "..TFFFFFFT..",
    "..TFT..TFT..",
    "..TF.TT.FT..",
    "..TFT..TFT..",
    "..TFFFFFFT..",
    "..TTTTTTTT..",
    "............",
    "............",
    "............",
    "............"
)

private val GRID_DOCUMENT = arrayOf(
    "..TTTTTTT...",
    "..TFFFFFTT..",
    "..TFFFFFFT..",
    "..TFTTTTFT..",
    "..TFFFFFFT..",
    "..TFTTTTFT..",
    "..TFFFFFFT..",
    "..TFTTTFFT..",
    "..TFFFFFFT..",
    "..TTTTTTTT..",
    "............",
    "............"
)

private val GRID_EDIT = arrayOf(
    "........TTT.",
    ".......TTFFT",
    "......TTFFTT",
    ".....TTFFTT.",
    "....TTFFTT..",
    "...TTFFTT...",
    "..TTFFTT....",
    ".TTFFTT.....",
    ".TFFTT......",
    ".TTTT.......",
    ".TTT........",
    "............"
)

private val GRID_ARROW_UP = arrayOf(
    "............",
    ".....TT.....",
    "....TTTT....",
    "...TTTTTT...",
    "..TTT..TTT..",
    ".TT..TT..TT.",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    "............"
)

private val GRID_ARROW_DOWN = arrayOf(
    "............",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".....TT.....",
    ".TT..TT..TT.",
    "..TTT..TTT..",
    "...TTTTTT...",
    "....TTTT....",
    ".....TT.....",
    "............"
)

private val GRID_BATTERY = arrayOf(
    "....TTTT....",
    "...TTTTTT...",
    "..TTTTTTTT..",
    "..TFFFFFFT..",
    "..TFTTTTFT..",
    "..TFTT..FT..",
    "..TF..TTFT..",
    "..TFTTTTFT..",
    "..TGGGGGGT..",
    "..TGGGGGGT..",
    "..TTTTTTTT..",
    "............"
)

private val GRID_VOLUME_UP = arrayOf(
    "............",
    ".....TT..TT.",
    "....TTT...TT",
    ".TTTTTT.T..T",
    ".TFFFFT..T.T",
    ".TFFFFT..T.T",
    ".TFFFFT..T.T",
    ".TTTTTT.T..T",
    "....TTT...TT",
    ".....TT..TT.",
    "............",
    "............"
)

private val GRID_VISIBILITY_OFF = arrayOf(
    "............",
    ".........TT.",
    "..TTTTTTTT..",
    ".TTFFTTTFFT.",
    "TTFFT..TTTFT",
    "TFFT.TT..FFT",
    "TTF..TT.TFFT",
    ".TT.TTTTFFT.",
    "..TTTTTTTT..",
    ".TT.........",
    "............",
    "............"
)

private val GRID_SWIPE = arrayOf(
    "............",
    "..TT....TT..",
    ".TTT....TTT.",
    "TTTTTTTTTTTT",
    ".TTT....TTT.",
    "..TT....TT..",
    "............",
    "...TTTTTT...",
    "..TTFFFFTT..",
    "..TTTTTTTT..",
    "............",
    "............"
)

internal fun pixelArtGridFor(kind: AituIconKind): Array<String> = when (kind) {
    AituIconKind.HISTORY -> GRID_HISTORY
    AituIconKind.NOTES -> GRID_NOTES
    AituIconKind.SETTINGS -> GRID_SETTINGS
    AituIconKind.FAST -> GRID_FAST
    AituIconKind.BALANCED -> GRID_BALANCED
    AituIconKind.DEEP -> GRID_DEEP
    AituIconKind.HOURGLASS -> GRID_HOURGLASS
    AituIconKind.CHAT_BUBBLE -> GRID_CHAT_BUBBLE
    AituIconKind.SEND_ARROW -> GRID_SEND_ARROW
    AituIconKind.STOP_SQUARE -> GRID_STOP_SQUARE
    AituIconKind.MIC -> GRID_MIC
    AituIconKind.ADVICE_SPARK -> GRID_ADVICE_SPARK
    AituIconKind.TASKS_CHECK -> GRID_TASKS_CHECK
    AituIconKind.ALARM_CLOCK -> GRID_ALARM_CLOCK
    AituIconKind.PIN -> GRID_PIN
    AituIconKind.LOCK -> GRID_LOCK
    AituIconKind.BOOKMARK -> GRID_BOOKMARK
    AituIconKind.SEARCH -> GRID_SEARCH
    AituIconKind.TRASH -> GRID_TRASH
    AituIconKind.RESTORE -> GRID_RESTORE
    AituIconKind.COPY -> GRID_COPY
    AituIconKind.PLUS -> GRID_PLUS
    AituIconKind.CHECK -> GRID_CHECK
    AituIconKind.PALETTE -> GRID_PALETTE
    AituIconKind.PHOTO -> GRID_PHOTO
    AituIconKind.MODE_CLEAR -> GRID_MODE_CLEAR
    AituIconKind.MODE_BLUR -> GRID_MODE_BLUR
    AituIconKind.MODE_DYNAMIC -> GRID_MODE_DYNAMIC
    AituIconKind.CLOSE -> GRID_CLOSE
    AituIconKind.SUN_CLOUD -> GRID_SUN_CLOUD
    AituIconKind.MOON_CLOUD -> GRID_MOON_CLOUD
    AituIconKind.HELP -> GRID_HELP
    AituIconKind.EXPAND_MORE -> GRID_EXPAND_MORE
    AituIconKind.LANGUAGE -> GRID_LANGUAGE
    AituIconKind.NOTIFICATIONS -> GRID_NOTIFICATIONS
    AituIconKind.KEY -> GRID_KEY
    AituIconKind.FILTER -> GRID_FILTER
    AituIconKind.BRAIN -> GRID_BRAIN
    AituIconKind.VISIBILITY -> GRID_VISIBILITY
    AituIconKind.SECURITY -> GRID_SECURITY
    AituIconKind.INFO -> GRID_INFO
    AituIconKind.STORAGE -> GRID_STORAGE
    AituIconKind.LOCK_OPEN -> GRID_LOCK_OPEN
    AituIconKind.DELETE_SWEEP -> GRID_DELETE_SWEEP
    AituIconKind.DELETE_FOREVER -> GRID_DELETE_FOREVER
    AituIconKind.DOCUMENT -> GRID_DOCUMENT
    AituIconKind.EDIT -> GRID_EDIT
    AituIconKind.ARROW_UP -> GRID_ARROW_UP
    AituIconKind.ARROW_DOWN -> GRID_ARROW_DOWN
    AituIconKind.BATTERY -> GRID_BATTERY
    AituIconKind.VOLUME_UP -> GRID_VOLUME_UP
    AituIconKind.VISIBILITY_OFF -> GRID_VISIBILITY_OFF
    AituIconKind.SWIPE -> GRID_SWIPE
}

/**
 * Renders crisp integer-aligned 16-bit pixel art matrices for all [AituIconKind] entries.
 * Zero per-draw heap allocations.
 */
internal fun DrawScope.drawPixelArtIcon(
    kind: AituIconKind,
    tint: Color,
    active: Boolean,
    softFill: Color
) {
    val grid = pixelArtGridFor(kind)

    val rows = grid.size
    val cols = grid[0].length
    val cellW = size.width / cols.toFloat()
    val cellH = size.height / rows.toFloat()
    val fillTint = if (active && softFill.alpha > 0.05f) softFill else tint.copy(alpha = 0.22f)

    for (r in 0 until rows) {
        val row = grid[r]
        for (c in 0 until row.length) {
            val ch = row[c]
            if (ch == '.') continue
            val col = when (ch) {
                'T' -> tint
                'F' -> fillTint
                'Y' -> Color(0xFFFACC15)
                'O' -> Color(0xFFF59E0B)
                'W' -> Color(0xFFFFFFFF)
                'B' -> Color(0xFFBAE6FD)
                'C' -> Color(0xFF0EA5E9)
                'G' -> Color(0xFF10B981)
                'R' -> Color(0xFFF43F5E)
                'P' -> Color(0xFFFDE68A)
                else -> tint
            }
            val left = c * cellW
            val top = r * cellH
            drawRect(
                color = col,
                topLeft = Offset(left, top),
                size = Size(ceil(cellW + 0.35f), ceil(cellH + 0.35f))
            )
        }
    }
}

/**
 * Native Android [Drawable] rendering any [AituIconKind] 12x12 pixel matrix for overlay Views
 * (zero per-draw allocations).
 */
internal fun createPixelArtIconDrawable(
    context: Context,
    kind: AituIconKind,
    tintArgb: Int,
    sizeDp: Int = 11,
    active: Boolean = true
): Drawable {
    val px = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        sizeDp.toFloat(),
        context.resources.displayMetrics
    ).toInt().coerceAtLeast(8)
    return PixelArtCanvasDrawable(pixelArtGridFor(kind), tintArgb, px, active).apply {
        setBounds(0, 0, px, px)
    }
}

private class PixelArtCanvasDrawable(
    private val grid: Array<String>,
    private val tintArgb: Int,
    private val sizePx: Int,
    private val active: Boolean
) : Drawable() {
    private val paint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val fillArgb: Int = run {
        val a = ((android.graphics.Color.alpha(tintArgb) * (if (active) 0.24f else 0.18f)).toInt()).coerceIn(28, 96)
        (a shl 24) or (tintArgb and 0x00FFFFFF)
    }

    override fun getIntrinsicWidth(): Int = sizePx
    override fun getIntrinsicHeight(): Int = sizePx

    override fun draw(canvas: Canvas) {
        val b = bounds
        val bw = b.width()
        val bh = b.height()
        val w = if (bw > 0) bw.toFloat() else sizePx.toFloat()
        val h = if (bh > 0) bh.toFloat() else sizePx.toFloat()
        val rows = grid.size
        val cols = grid[0].length
        val cellW = w / cols.toFloat()
        val cellH = h / rows.toFloat()
        val cw = ceil(cellW + 0.35f)
        val ch = ceil(cellH + 0.35f)

        for (r in 0 until rows) {
            val row = grid[r]
            for (c in 0 until row.length) {
                val sym = row[c]
                if (sym == '.') continue
                paint.color = when (sym) {
                    'T' -> tintArgb
                    'F' -> fillArgb
                    'Y' -> 0xFFFACC15.toInt()
                    'O' -> 0xFFF59E0B.toInt()
                    'W' -> 0xFFFFFFFF.toInt()
                    'B' -> 0xFFBAE6FD.toInt()
                    'C' -> 0xFF0EA5E9.toInt()
                    'G' -> 0xFF10B981.toInt()
                    'R' -> 0xFFF43F5E.toInt()
                    'P' -> 0xFFFDE68A.toInt()
                    else -> tintArgb
                }
                val left = b.left + c * cellW
                val top = b.top + r * cellH
                canvas.drawRect(left, top, left + cw, top + ch, paint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

package app.aaps.ui.widget.glance

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.aaps.core.ui.compose.AppDisplayFontFamily
import app.aaps.core.ui.compose.AppTextFontFamily
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.ui.compose.overview.KoalaMood
import app.aaps.ui.compose.overview.NARROW_ARROW
import app.aaps.ui.compose.overview.NO_BG_TEXT
import app.aaps.ui.compose.overview.SceneLayout
import app.aaps.ui.compose.overview.drawStillKoalaScene
import app.aaps.ui.compose.overview.drawTrendArrow
import app.aaps.ui.compose.overview.toArcIndicator
import app.aaps.ui.compose.overview.toFill
import app.aaps.ui.compose.overview.toMood
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the koala widget as one picture: the scene of the overview card, with the numbers on top.
 *
 * It is a picture because Glance has neither drawing nor the fonts of the app. All sizes below are in dp, and the
 * system font size does not change them, because the space of a widget does not grow with it.
 */
internal class KoalaBitmapRenderer(context: Context) {

    private val fontResolver = createFontFamilyResolver(context)
    private val screenDensity = context.resources.displayMetrics.density

    /** @param state Null without any reading */
    fun render(widthDp: Float, heightDp: Float, state: KoalaWidgetState?): Bitmap {
        val width = widthDp.coerceAtLeast(1f)
        val height = heightDp.coerceAtLeast(1f)
        // Android refuses a widget whose pictures are too large, so a very large widget gets a less sharp one
        val scale = min(screenDensity, MAX_SIDE_PX / max(width, height))
        val size = Size(width * scale, height * scale)
        val bitmap = Bitmap.createBitmap(max(1, size.width.toInt()), max(1, size.height.toInt()), Bitmap.Config.ARGB_8888)
        val density = Density(scale, fontScale = 1f)
        val measurer = TextMeasurer(fontResolver, density, LayoutDirection.Ltr)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) {
            val corner = min(CORNER, height / 3) * scale
            clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner))) }) {
                if (state == null) drawPlaceholder(measurer) else drawReading(measurer, state, width, height)
            }
        }
        return bitmap
    }

    private fun DrawScope.drawPlaceholder(measurer: TextMeasurer) {
        drawRect(OverviewFills.bgOld.container)
        val text = measurer.measure(NO_BG_TEXT, valueStyle(OverviewFills.bgOld, SMALL_VALUE, isOutdated = false), softWrap = false, maxLines = 1)
        drawText(text, topLeft = Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2))
    }

    private fun DrawScope.drawReading(measurer: TextMeasurer, state: KoalaWidgetState, width: Float, height: Float) {
        val colors = if (state.isOutdated) OverviewFills.bgOld else state.range.toFill()
        val mood = if (state.isOutdated) KoalaMood.ASLEEP else state.range.toMood()
        // A tall and narrow widget has the koala below the numbers, all others have it beside them
        val stacked = width < SIDE_BY_SIDE_WIDTH && height >= STACKED_HEIGHT
        val unit = if (stacked) minOf((height - NUMBERS_HEIGHT) / STACKED_UNITS, width / KOALA_WIDTH, MAX_UNIT) else min(height / SIDE_UNITS, MAX_UNIT)
        val numbers = Numbers(
            measurer = measurer,
            state = state,
            colors = colors,
            density = density,
            top = min(PADDING, height * TOP_SHARE),
            width = if (stacked) width - 2 * PADDING else width - KOALA_WIDTH * unit - PADDING,
            height = if (stacked) NUMBERS_HEIGHT else height * NUMBERS_SHARE,
            maxValueSize = if (stacked) SMALL_VALUE else LARGE_VALUE
        )

        // The line stays below the numbers, and the branch goes up only as far as the whole koala still fits
        val lowestY = height / unit - GROUND
        val sceneTop = if (stacked) numbers.bottom / unit else 0f
        val highestY = minOf(lowestY, max(sceneTop + KOALA_HEIGHT, numbers.bottom / unit + LEAF_HEIGHT))
        val hasSun = !stacked || numbers.right < width - SUN_ROOM * unit
        val layout = SceneLayout(width = width / unit, highestY = highestY, lowestY = lowestY, hasSun = hasSun)

        drawRect(colors.container)
        // Each reading shows another moment of the walk. With an old one nothing moves.
        val time = if (state.isOutdated) 0f else (state.timestamp / MILLIS_PER_SECOND % TIME_CYCLE) * TIME_STEP
        drawStillKoalaScene(layout, unit * density, state.curve, mood, colors, time)
        with(numbers) { draw() }
    }

    /**
     * The value with the trend arrow, and below it the range, the delta and the time. Measured before anything is
     * drawn, because the scene has to stay clear of it.
     */
    private class Numbers(
        measurer: TextMeasurer,
        state: KoalaWidgetState,
        private val colors: FilledColors,
        private val density: Float,
        private val top: Float,
        width: Float,
        height: Float,
        maxValueSize: Float
    ) {

        private val arrow = state.trendArrow?.toArcIndicator()
        private val small = TextStyle(color = colors.content, fontFamily = AppTextFontFamily, fontSize = SMALL_TEXT.sp)
        private val word = measurer.measure(state.rangeText, small.copy(color = Color.White, fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1)
        private val delta = state.deltaText?.let { measurer.measure(it, small.copy(fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1) }
        private val time = measurer.measure(state.timeText, small, softWrap = false, maxLines = 1)
        private val lineHeight = word.size.height / density + 2 * CHIP_PADDING_VERTICAL
        private val wordWidth = word.size.width / density + 2 * CHIP_PADDING

        // The line below the value drops what does not fit: first the delta, then the word. Without the word the delta may fit again. The time always stays, so an old picture can be told.
        private val showWord = wordWidth + GAP + time.size.width / density <= width
        private val showDelta = delta != null && (if (showWord) wordWidth + GAP else 0f) + GAP + (delta.size.width + time.size.width) / density <= width

        // The value is the most important part: it gets smaller only when it does not fit
        private var valueSize = maxValueSize
        private var value = measurer.measure(state.bgText, valueStyle(colors, valueSize, state.isOutdated), softWrap = false, maxLines = 1)

        init {
            while (valueSize > MIN_VALUE && (valueWidth() > width || bottom > height)) {
                valueSize -= 1f
                value = measurer.measure(state.bgText, valueStyle(colors, valueSize, state.isOutdated), softWrap = false, maxLines = 1)
            }
        }

        val bottom: Float get() = top + value.size.height / density + lineHeight
        val right: Float get() = PADDING + valueWidth()

        private fun valueWidth(): Float {
            val count = arrow?.triangleCount ?: 0
            return value.size.width / density + if (count == 0) 0f else ARROW_GAP + arrowStep(count) * count
        }

        /** Several arrows stand closer together, as on the overview card. */
        private fun arrowStep(count: Int): Float = valueSize * ARROW_SIZE * if (count == 1) 1f else NARROW_ARROW

        fun DrawScope.draw() {
            drawText(value, topLeft = Offset(PADDING, top) * density)
            val valueHeight = value.size.height / density
            arrow?.let {
                val side = valueSize * ARROW_SIZE
                repeat(it.triangleCount) { index ->
                    val x = PADDING + value.size.width / density + ARROW_GAP + arrowStep(it.triangleCount) * (index + 0.5f)
                    drawTrendArrow(Offset(x, top + valueHeight / 2) * density, side * density, it.centerAngle, side * ARROW_STROKE * density, colors.content)
                }
            }

            var x = PADDING
            val lineTop = top + valueHeight
            fun drawSmall(text: TextLayoutResult) {
                drawText(text, topLeft = Offset(x, lineTop + CHIP_PADDING_VERTICAL) * density)
                x += text.size.width / density + GAP
            }
            if (showWord) {
                drawRoundRect(colors.accent, topLeft = Offset(x, lineTop) * density, size = Size(wordWidth, lineHeight) * density, cornerRadius = CornerRadius(lineHeight / 2 * density))
                x += CHIP_PADDING
                drawSmall(word)
                x += CHIP_PADDING
            }
            if (showDelta) delta?.let { drawSmall(it) }
            drawSmall(time)
        }
    }

    private companion object {

        const val MAX_SIDE_PX = 1200f
        const val CORNER = 24f
        const val PADDING = 14f
        const val GAP = 6f

        // From this width there is room for the koala beside the numbers
        const val SIDE_BY_SIDE_WIDTH = 240f
        const val STACKED_HEIGHT = 120f
        const val NUMBERS_HEIGHT = 76f
        const val NUMBERS_SHARE = 0.74f
        const val TOP_SHARE = 0.07f

        const val LARGE_VALUE = 50f
        const val SMALL_VALUE = 36f
        const val MIN_VALUE = 18f
        const val ARROW_SIZE = 0.6f
        const val ARROW_STROKE = 0.17f
        const val ARROW_GAP = 6f

        const val SMALL_TEXT = 13f
        const val CHIP_PADDING = 7f
        const val CHIP_PADDING_VERTICAL = 2f

        // In scene units: the koala, the ground below the lowest line, and the scene heights that the koala is scaled for
        const val KOALA_HEIGHT = 88f
        const val KOALA_WIDTH = 145f
        const val LEAF_HEIGHT = 10f
        const val SUN_ROOM = 48f
        const val GROUND = 14f
        const val STACKED_UNITS = 118f
        const val SIDE_UNITS = 165f
        const val MAX_UNIT = 1.3f

        const val MILLIS_PER_SECOND = 1000L
        const val TIME_CYCLE = 3600L
        const val TIME_STEP = 0.37f
    }
}

private fun valueStyle(colors: FilledColors, size: Float, isOutdated: Boolean) = TextStyle(
    color = colors.content,
    fontFamily = AppDisplayFontFamily,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size.sp,
    textDecoration = if (isOutdated) TextDecoration.LineThrough else TextDecoration.None
)

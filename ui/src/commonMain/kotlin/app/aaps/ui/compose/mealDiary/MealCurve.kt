package app.aaps.ui.compose.mealDiary

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aaps.core.data.time.T
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.LocalProfileUtil
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import kotlin.math.max
import kotlin.math.min

/**
 * BG around one meal. The band is the range of the overview, and the dashed line is the meal.
 *
 * Where readings are missing there is no line, so a gap can be seen.
 *
 * @param labels style of the numbers beside the curve, or null for a small curve without them
 */
@Composable
internal fun MealCurve(
    meal: DiaryMeal,
    range: ClosedFloatingPointRange<Double>,
    colors: FilledColors,
    labels: TextStyle?,
    modifier: Modifier = Modifier
) {
    val readings = meal.course?.readings.orEmpty()
    val profileUtil = LocalProfileUtil.current
    val measurer = rememberTextMeasurer()
    val low = labels?.let { measurer.measure(profileUtil.fromMgdlToStringInUnits(range.start), it) }
    val high = labels?.let { measurer.measure(profileUtil.fromMgdlToStringInUnits(range.endInclusive), it) }
    val hours = labels?.let { style -> (0..AFTER_MEAL_HOURS).map { measurer.measure(stringResource(CoreUiStrings.units_format_hours, it), style) } }.orEmpty()
    val lines = remember(readings) { unbroken(readings) }
    val description = stringResource(UiStrings.meal_diary_curve_description, AFTER_MEAL_HOURS)

    // Time runs from left to right in every language, as in the graphs
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(modifier = if (labels == null) modifier else modifier.semantics { contentDescription = description }) {
            val left = if (low == null || high == null) 0f else max(low.size.width, high.size.width) + LABEL_GAP.toPx()
            val right = size.width - (hours.lastOrNull()?.size?.width ?: 0) / 2f
            val bottom = size.height - (hours.firstOrNull()?.size?.height?.plus(LABEL_GAP.toPx()) ?: 0f)
            val bottomBg = min(range.start, readings.minOfOrNull { it.mgdl } ?: range.start) - BG_MARGIN
            val topBg = max(range.endInclusive, readings.maxOfOrNull { it.mgdl } ?: range.endInclusive) + BG_MARGIN

            fun x(time: Long) = left + (right - left) * (time - meal.courseStart) / (meal.courseEnd - meal.courseStart)
            fun y(mgdl: Double) = (bottom - bottom * (mgdl - bottomBg) / (topBg - bottomBg)).toFloat()

            drawRoundRect(
                color = colors.track.copy(alpha = BAND_ALPHA),
                topLeft = Offset(left, y(range.endInclusive)),
                size = Size(right - left, y(range.start) - y(range.endInclusive)),
                cornerRadius = CornerRadius(BAND_CORNER.toPx())
            )
            low?.let { drawText(it, topLeft = Offset(0f, y(range.start) - it.size.height / 2f)) }
            high?.let { drawText(it, topLeft = Offset(0f, y(range.endInclusive) - it.size.height / 2f)) }
            hours.forEachIndexed { hour, text ->
                drawText(text, topLeft = Offset(x(meal.timestamp + T.hours(hour.toLong()).msecs()) - text.size.width / 2f, size.height - text.size.height))
            }
            drawLine(
                color = colors.content.copy(alpha = MEAL_LINE_ALPHA),
                start = Offset(x(meal.timestamp), 0f),
                end = Offset(x(meal.timestamp), bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            )
            lines.forEach { line -> drawReadings(line.map { Offset(x(it.timestamp), y(it.mgdl)) }, colors) }
        }
    }
}

private fun DrawScope.drawReadings(points: List<Offset>, colors: FilledColors) {
    // A reading with a gap on both sides has no line, but it was measured.
    points.singleOrNull()?.let { drawCircle(colors.accent, radius = LINE_WIDTH.toPx(), center = it) }
    points.zipWithNext { from, to -> drawLine(colors.accent, from, to, strokeWidth = LINE_WIDTH.toPx(), cap = StrokeCap.Round) }
}

/** The readings, cut where they are more than [MAX_READING_GAP] apart. */
internal fun unbroken(readings: List<BgReading>): List<List<BgReading>> {
    val lines = mutableListOf<MutableList<BgReading>>()
    readings.forEach { reading ->
        val line = lines.lastOrNull()
        if (line == null || reading.timestamp - line.last().timestamp > MAX_READING_GAP) lines += mutableListOf(reading)
        else line += reading
    }
    return lines
}

private const val BG_MARGIN = 15.0
private const val BAND_ALPHA = 0.55f
private const val MEAL_LINE_ALPHA = 0.5f
private val LINE_WIDTH = 2.dp
private val LABEL_GAP = 6.dp
private val BAND_CORNER = 6.dp

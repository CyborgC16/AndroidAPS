package app.aaps.ui.compose.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgInfoData
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.AapsTheme
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.LocalProfileUtil
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import app.aaps.ui.compose.components.bgSpokenDescription

/**
 * Current BG on the phone overview: the value on a small moving scene, where a koala walks on a branch that follows the BG.
 *
 * The whole card takes the color of the range (low, in range, high), so the state reads from far away. The
 * range is also written as a word, and the trend is an arrow, so color is never the only sign. With an old
 * reading the value is struck through, as in [BgInfoSection], the card turns grey, the scene stands still, and the
 * arrow and the delta are gone: they say where BG was going then, not now.
 *
 * @param bgInfo Current BG, or null when there is no reading
 * @param timeAgoText Text like "2 min ago", from `DateUtil.minAgo`
 * @param readings BG of the last hours in the units of the user, for the line
 * @param predictions Predicted BG in the units of the user, shown as dots in front of the koala
 */
@Composable
fun BgCard(
    bgInfo: BgInfoData?,
    timeAgoText: String,
    readings: List<BgDataPoint>,
    predictions: List<BgDataPoint>,
    modifier: Modifier = Modifier
) {
    if (bgInfo == null) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier.fillMaxWidth()
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(AapsSpacing.extraLarge)) {
                Text(
                    text = NO_BG_TEXT,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val colors = if (bgInfo.isOutdated) OverviewFills.bgOld else bgInfo.bgRange.toFill()
    val mood = if (bgInfo.isOutdated) KoalaMood.ASLEEP else bgInfo.bgRange.toMood()
    val profileUtil = LocalProfileUtil.current
    val units = profileUtil.units
    val curve = remember(bgInfo.timestamp, bgInfo.bgValue, readings, predictions, units) {
        koalaCurve(now = bgInfo.timestamp, current = profileUtil.convertToMgdl(bgInfo.bgValue, units), readings = readings, predictions = predictions) {
            profileUtil.convertToMgdl(it, units)
        }
    }
    val clock = rememberSceneClock(running = !bgInfo.isOutdated, speed = mood.speed)
    val description = bgSpokenDescription(
        bgText = bgInfo.bgText,
        range = bgInfo.bgRange,
        trend = bgInfo.trendDescription,
        deltaText = bgInfo.deltaText,
        timeAgo = timeAgoText,
        isOutdated = bgInfo.isOutdated
    )

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.container,
        contentColor = colors.content,
        // Merging, so a screen reader reads the sentence once and not the loose numbers, see BgInfoSection
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description }
    ) {
        // Time runs from left to right in every language, as in the graphs, and the numbers stay clear of the koala
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box {
                KoalaScene(
                    curve = curve,
                    mood = mood,
                    colors = colors,
                    seconds = { clock.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(SCENE_RATIO)
                )
                BgNumbers(bgInfo = bgInfo, timeAgoText = timeAgoText, colors = colors, modifier = Modifier.padding(AapsSpacing.extraLarge))
            }
        }
    }
}

/** The value with the trend arrow, and below it the range, the delta and the age. */
@Composable
private fun BgNumbers(bgInfo: BgInfoData, timeAgoText: String, colors: FilledColors, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
            // The scene does not grow with the system font, so the value keeps its size, see BgInfoSection
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
                val style = AapsTheme.typography.bgValue
                Text(
                    text = bgInfo.bgText,
                    style = style.copy(fontSize = style.fontSize * VALUE_SCALE, lineHeight = style.lineHeight * VALUE_SCALE, fontWeight = FontWeight.ExtraBold),
                    textDecoration = if (bgInfo.isOutdated) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1
                )
            }
            if (!bgInfo.isOutdated) bgInfo.trendArrow?.let { TrendArrows(arrow = it, color = colors.content) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
            Surface(shape = MaterialTheme.shapes.small, color = colors.accent, contentColor = Color.White) {
                Text(
                    text = stringResource(if (bgInfo.isOutdated) UiStrings.a11y_bg_old_reading else bgInfo.bgRange.word()),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = AapsSpacing.medium, vertical = AapsSpacing.extraSmall)
                )
            }
            if (!bgInfo.isOutdated) bgInfo.deltaText?.let {
                Text(
                    text = it,
                    // Left to right also in a right-to-left language, or "+0.4" shows as "0.4+"
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Text(
                text = timeAgoText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** One arrow, or two or three for a fast change. Draws nothing for [TrendArrow.NONE]. */
@Composable
private fun TrendArrows(arrow: TrendArrow, color: Color) {
    val indicator = arrow.toArcIndicator() ?: return
    Row {
        repeat(indicator.triangleCount) {
            // More arrows get narrower boxes, so three of them still fit on a small phone
            val width = if (indicator.triangleCount == 1) AapsSpacing.bgCardArrowSize else AapsSpacing.bgCardArrowSize * NARROW_ARROW
            Canvas(modifier = Modifier.size(width = width, height = AapsSpacing.bgCardArrowSize)) {
                drawTrendArrow(center, size.height, indicator.centerAngle, AapsSpacing.bgCardArrowStrokeWidth.toPx(), color)
            }
        }
    }
}

/** One arrow that fills a square of [side] around [center] and points to [angle], where 0 is to the right. */
internal fun DrawScope.drawTrendArrow(center: Offset, side: Float, angle: Float, stroke: Float, color: Color) {
    val half = side / 2 - stroke / 2
    val head = half * ARROW_HEAD
    val tip = Offset(center.x + half, center.y)
    rotate(angle, pivot = center) {
        drawLine(color, Offset(center.x - half, center.y), tip, stroke, StrokeCap.Round)
        drawLine(color, Offset(tip.x - head, tip.y - head), tip, stroke, StrokeCap.Round)
        drawLine(color, Offset(tip.x - head, tip.y + head), tip, stroke, StrokeCap.Round)
    }
}

internal fun BgRange.toFill(): FilledColors = when (this) {
    BgRange.HIGH     -> OverviewFills.bgHigh
    BgRange.IN_RANGE -> OverviewFills.bgInRange
    BgRange.LOW      -> OverviewFills.bgLow
}

internal fun BgRange.toMood(): KoalaMood = when (this) {
    BgRange.HIGH     -> KoalaMood.HIGH
    BgRange.IN_RANGE -> KoalaMood.IN_RANGE
    BgRange.LOW      -> KoalaMood.LOW
}

internal fun BgRange.word(): TextRef = when (this) {
    BgRange.HIGH     -> CoreUiStrings.high
    BgRange.IN_RANGE -> UiStrings.koala_in_range
    BgRange.LOW      -> CoreUiStrings.low
}

internal const val NO_BG_TEXT = "---"

/** The value is this much larger than in the BG circle. */
private const val VALUE_SCALE = 1.2f

private const val ARROW_HEAD = 0.7f
internal const val NARROW_ARROW = 0.6f

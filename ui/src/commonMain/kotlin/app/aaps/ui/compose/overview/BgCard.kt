package app.aaps.ui.compose.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import app.aaps.core.data.model.TrendArrow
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
import app.aaps.ui.compose.components.bgSpokenDescription

/**
 * Current BG on the phone overview: a filled card with a gauge shaped like the letter C around the value.
 *
 * The whole card takes the color of the range (low, in range, high), so the state reads from far away. The
 * range is also written as a word, and the trend is an arrow in the opening of the C, so color is never
 * the only sign. An old reading is struck through, as in [BgInfoSection].
 *
 * @param bgInfo Current BG, or null when there is no reading
 * @param timeAgoText Text like "2 min ago", from `DateUtil.minAgo`
 */
@Composable
fun BgCard(
    bgInfo: BgInfoData?,
    timeAgoText: String,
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

    val colors = bgInfo.bgRange.toFill()
    val profileUtil = LocalProfileUtil.current
    val filled = gaugeFraction(profileUtil.convertToMgdl(bgInfo.bgValue, profileUtil.units))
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(AapsSpacing.large)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(AapsSpacing.bgGaugeSize)) {
                Gauge(filled = filled, colors = colors)
                // The gauge does not grow with the system font, so the value keeps its size, see BgInfoSection
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
                    Text(
                        text = bgInfo.bgText,
                        style = AapsTheme.typography.bgValue.copy(fontWeight = FontWeight.ExtraBold),
                        textDecoration = if (bgInfo.isOutdated) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AapsSpacing.extraSmall),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AapsSpacing.medium)
            ) {
                bgInfo.trendArrow?.let { TrendArrows(arrow = it, color = colors.accent) }
                bgInfo.deltaText?.let {
                    Text(
                        text = it,
                        // Left to right also in a right-to-left language, or "+0.4" shows as "0.4+"
                        style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Ltr, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(bgInfo.bgRange.word()),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeAgoText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The C: a track that is open on the right, filled from its lower end as BG goes up. */
@Composable
private fun Gauge(filled: Float, colors: FilledColors) {
    Canvas(modifier = Modifier.size(AapsSpacing.bgGaugeSize)) {
        val stroke = AapsSpacing.bgGaugeStrokeWidth.toPx()
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(stroke / 2, stroke / 2)
        val style = Stroke(width = stroke, cap = StrokeCap.Round)
        drawArc(colors.track, GAUGE_START, GAUGE_SWEEP, useCenter = false, topLeft = topLeft, size = arcSize, style = style)
        drawArc(colors.accent, GAUGE_START, GAUGE_SWEEP * filled, useCenter = false, topLeft = topLeft, size = arcSize, style = style)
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
                val stroke = AapsSpacing.bgCardArrowStrokeWidth.toPx()
                val half = size.height / 2 - stroke / 2
                val head = half * ARROW_HEAD
                val tip = Offset(center.x + half, center.y)
                rotate(indicator.centerAngle) {
                    drawLine(color, Offset(center.x - half, center.y), tip, stroke, StrokeCap.Round)
                    drawLine(color, Offset(tip.x - head, tip.y - head), tip, stroke, StrokeCap.Round)
                    drawLine(color, Offset(tip.x - head, tip.y + head), tip, stroke, StrokeCap.Round)
                }
            }
        }
    }
}

/** Part of the gauge to fill for [mgdl], from 0 to 1. */
internal fun gaugeFraction(mgdl: Double): Float =
    ((mgdl - GAUGE_MIN_MGDL) / (GAUGE_MAX_MGDL - GAUGE_MIN_MGDL)).toFloat().coerceIn(GAUGE_MIN_FILL, 1f)

private fun BgRange.toFill(): FilledColors = when (this) {
    BgRange.HIGH     -> OverviewFills.bgHigh
    BgRange.IN_RANGE -> OverviewFills.bgInRange
    BgRange.LOW      -> OverviewFills.bgLow
}

private fun BgRange.word(): TextRef = when (this) {
    BgRange.HIGH     -> CoreUiStrings.high
    BgRange.IN_RANGE -> CoreUiStrings.in_range
    BgRange.LOW      -> CoreUiStrings.low
}

private const val NO_BG_TEXT = "---"

/** The ends of the C are 45 degrees below and above the right side. */
private const val GAUGE_START = 45f
private const val GAUGE_SWEEP = 270f

private const val GAUGE_MIN_MGDL = 40.0
private const val GAUGE_MAX_MGDL = 280.0

/** A very low BG still shows a short piece, so the gauge never looks switched off. */
private const val GAUGE_MIN_FILL = 0.03f

private const val ARROW_HEAD = 0.7f
private const val NARROW_ARROW = 0.6f

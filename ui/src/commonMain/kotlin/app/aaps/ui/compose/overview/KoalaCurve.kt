package app.aaps.ui.compose.overview

import app.aaps.core.data.time.T
import app.aaps.core.interfaces.overview.graph.BgDataPoint

/**
 * BG of the last two hours, read at fixed steps, for the branch the koala walks on.
 *
 * @property mgdl Value at each step, oldest first. The last one is the current BG
 * @property measured False where there was no reading near the step. There is only a thin line there and no
 * branch, so a gap in the data can be seen
 * @property predictions Predicted values after the current BG
 */
internal data class KoalaCurve(
    val mgdl: List<Float>,
    val measured: List<Boolean>,
    val predictions: List<KoalaPrediction>
)

/** @property steps How far after the current BG, in steps of the curve */
internal data class KoalaPrediction(val steps: Float, val mgdl: Float)

/**
 * Builds the curve that ends at the current BG.
 *
 * @param now Time of the current BG
 * @param current The current BG in mg/dl
 * @param toMgdl Converts a value from the units of the user
 */
internal fun koalaCurve(
    now: Long,
    current: Double,
    readings: List<BgDataPoint>,
    predictions: List<BgDataPoint>,
    toMgdl: (Double) -> Double
): KoalaCurve {
    val points = readings
        .filter { !it.filledGap && it.timestamp < now && it.timestamp >= now - WINDOW - MAX_GAP }
        .sortedBy { it.timestamp }
        .map { it.timestamp to toMgdl(it.value) } + (now to current)
    val mgdl = mutableListOf<Float>()
    val measured = mutableListOf<Boolean>()
    for (step in 0..KOALA_CURVE_STEPS) {
        val time = now - (KOALA_CURVE_STEPS - step) * STEP
        val nextIndex = points.indexOfFirst { it.first >= time }
        val next = points[nextIndex]
        val previous = points.getOrNull(nextIndex - 1)
        if (next.first == time || previous == null) {
            mgdl += next.second.toFloat()
            measured += next.first == time
        } else {
            val gap = next.first - previous.first
            val part = (time - previous.first).toDouble() / gap
            mgdl += (previous.second + (next.second - previous.second) * part).toFloat()
            measured += gap <= MAX_GAP
        }
    }
    val future = predictions
        .filter { it.timestamp > now }
        .map { KoalaPrediction(steps = (it.timestamp - now).toFloat() / STEP, mgdl = toMgdl(it.value).toFloat()) }
    return KoalaCurve(mgdl, measured, future)
}

/** Number of steps between the oldest value and the current one. */
internal const val KOALA_CURVE_STEPS = 24

private val STEP = T.mins(5).msecs()
private val WINDOW = STEP * KOALA_CURVE_STEPS

/** Readings further apart than this have a gap between them. */
private val MAX_GAP = T.mins(15).msecs()

package app.aaps.ui.compose.overview

import app.aaps.core.data.time.T
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.BgType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class KoalaCurveTest {

    private val now = 1_700_000_000_000L

    private fun point(minutes: Long, value: Double, filledGap: Boolean = false) =
        BgDataPoint(now + T.mins(minutes).msecs(), value, BgRange.IN_RANGE, BgType.BUCKETED, filledGap)

    private fun curve(readings: List<BgDataPoint>, predictions: List<BgDataPoint> = emptyList(), factor: Double = 1.0) =
        koalaCurve(now, current = 150.0, readings = readings, predictions = predictions, toMgdl = { it * factor })

    @Test
    fun endsAtTheCurrentValue() {
        val curve = curve(listOf(point(0, 90.0), point(-5, 140.0), point(-10, 130.0)))

        assertThat(curve.mgdl).hasSize(KOALA_CURVE_STEPS + 1)
        assertThat(curve.mgdl.takeLast(3)).containsExactly(130f, 140f, 150f).inOrder()
        assertThat(curve.measured.takeLast(3)).containsExactly(true, true, true)
    }

    @Test
    fun marksAGapAsNotMeasured() {
        val curve = curve(listOf(point(-5, 140.0), point(-35, 110.0), point(-40, 110.0), point(-20, 60.0, filledGap = true)))

        // 20 minutes ago is inside the gap: on the straight way from 110 to 140, and not marked as measured
        assertThat(curve.mgdl[KOALA_CURVE_STEPS - 4]).isWithin(0.01f).of(125f)
        assertThat(curve.measured[KOALA_CURVE_STEPS - 4]).isFalse()
        assertThat(curve.measured[KOALA_CURVE_STEPS - 1]).isTrue()
        assertThat(curve.measured[KOALA_CURVE_STEPS - 8]).isTrue()
    }

    @Test
    fun staysFlatBeforeTheFirstReading() {
        val curve = curve(emptyList())

        assertThat(curve.mgdl.toSet()).containsExactly(150f)
        assertThat(curve.measured.dropLast(1)).doesNotContain(true)
    }

    @Test
    fun convertsUnitsAndDropsPastPredictions() {
        val curve = curve(listOf(point(-5, 5.0)), predictions = listOf(point(-5, 1.0), point(10, 6.0)), factor = 18.0)

        assertThat(curve.mgdl[KOALA_CURVE_STEPS - 1]).isWithin(0.01f).of(90f)
        assertThat(curve.predictions).containsExactly(KoalaPrediction(steps = 2f, mgdl = 108f))
    }

    @Test
    fun higherValuesAreHigherAndStayOnTheScene() {
        val layout = SceneLayout.CARD
        assertThat(layout.sceneY(200f)).isLessThan(layout.sceneY(100f))
        assertThat(layout.sceneY(20f)).isEqualTo(layout.sceneY(40f))
        assertThat(layout.sceneY(500f)).isEqualTo(layout.sceneY(340f))
    }
}

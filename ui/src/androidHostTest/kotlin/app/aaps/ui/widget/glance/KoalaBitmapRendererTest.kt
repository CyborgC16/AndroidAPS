package app.aaps.ui.widget.glance

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.ui.compose.overview.KOALA_CURVE_STEPS
import app.aaps.ui.compose.overview.KoalaCurve
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "xhdpi")
class KoalaBitmapRendererTest {

    private val renderer = KoalaBitmapRenderer(ApplicationProvider.getApplicationContext<Context>())

    private fun state(
        bgText: String = "124",
        mgdl: Float = 124f,
        range: BgRange = BgRange.IN_RANGE,
        isOutdated: Boolean = false,
        trendArrow: TrendArrow? = TrendArrow.FLAT,
        timestamp: Long = 1_700_000_000_000L
    ) = KoalaWidgetState(
        bgText = bgText,
        range = range,
        isOutdated = isOutdated,
        trendArrow = trendArrow,
        rangeText = "In range",
        deltaText = if (isOutdated) null else "+3",
        timeText = "14:32",
        timestamp = timestamp,
        curve = KoalaCurve(List(KOALA_CURVE_STEPS + 1) { mgdl }, List(KOALA_CURVE_STEPS + 1) { true }, emptyList()),
        spoken = ""
    )

    /** The color that is there most along the top. Trunks and leaves cover only small parts of it. */
    private fun Bitmap.sky() = (0 until width).map { getPixel(it, 3) }.groupingBy { it }.eachCount().maxBy { it.value }.key

    @Test
    fun colorTellsTheRangeAndAnOldReading() {
        assertThat(renderer.render(340f, 160f, state()).sky()).isEqualTo(OverviewFills.bgInRange.container.toArgb())
        assertThat(renderer.render(340f, 160f, state(range = BgRange.LOW)).sky()).isEqualTo(OverviewFills.bgLow.container.toArgb())
        assertThat(renderer.render(340f, 160f, state(range = BgRange.HIGH)).sky()).isEqualTo(OverviewFills.bgHigh.container.toArgb())
        assertThat(renderer.render(340f, 160f, state(range = BgRange.LOW, isOutdated = true, trendArrow = null)).sky()).isEqualTo(OverviewFills.bgOld.container.toArgb())
    }

    @Test
    fun hasTheSizeOfTheWidgetButNeverTooLarge() {
        val normal = renderer.render(340f, 160f, state())
        assertThat(normal.width).isEqualTo(680)
        assertThat(normal.height).isEqualTo(320)

        val large = renderer.render(1200f, 800f, state())
        assertThat(large.width).isEqualTo(1200)
        assertThat(large.height).isEqualTo(800)
    }

    @Test
    fun drawsEverySizeArrowAndValue() {
        val sizes = listOf(0f to 0f, 60f to 40f, 110f to 50f, 160f to 75f, 160f to 160f, 250f to 60f, 340f to 160f, 340f to 340f, 160f to 340f)
        for ((width, height) in sizes) {
            renderer.render(width, height, null)
            for (arrow in TrendArrow.entries) for (mgdl in listOf(20f, 124f, 400f))
                renderer.render(width, height, state(bgText = mgdl.toString(), mgdl = mgdl, trendArrow = arrow))
        }
    }

    /** An old reading must not look live, so its koala does not walk. */
    @Test
    fun theKoalaWalksWithEachReadingButSleepsWhenItIsOld() {
        val next = 1_700_000_300_000L
        assertThat(renderer.render(340f, 160f, state()).sameAs(renderer.render(340f, 160f, state(timestamp = next)))).isFalse()
        assertThat(renderer.render(340f, 160f, state(isOutdated = true)).sameAs(renderer.render(340f, 160f, state(isOutdated = true, timestamp = next)))).isTrue()
    }
}

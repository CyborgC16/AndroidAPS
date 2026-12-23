package app.aaps.ui.compose.overview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgInfoData
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.BgType
import app.aaps.ui.compose.testing.AapsScreenFixture
import app.aaps.ui.compose.testing.setAapsContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class BgCardTest {

    @get:Rule
    val compose = createComposeRule()

    private val screen = AapsScreenFixture()

    private fun bgInfo(
        bgText: String = "120",
        bgRange: BgRange = BgRange.IN_RANGE,
        isOutdated: Boolean = false,
        trendArrow: TrendArrow? = TrendArrow.FLAT,
        deltaText: String? = "+2"
    ) = BgInfoData(
        bgValue = bgText.toDouble(), bgText = bgText, bgRange = bgRange, isOutdated = isOutdated,
        timestamp = 1_700_000_000_000L, trendArrow = trendArrow, trendDescription = "Flat",
        delta = 2.0, deltaText = deltaText, shortAvgDelta = null, shortAvgDeltaText = null,
        longAvgDelta = null, longAvgDeltaText = null
    )

    @Test
    fun showsValueDeltaRangeAndAge() {
        compose.setAapsContent(screen) { BgCard(bgInfo = bgInfo(), timeAgoText = "2 min ago", readings = emptyList(), predictions = emptyList()) }

        compose.onNodeWithText("120", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("+2", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("In range", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("2 min ago", useUnmergedTree = true).assertIsDisplayed()
    }

    /** Color must not be the only sign of a low or a high value. */
    @Test
    fun lowAndHighAreWrittenAndSpoken() {
        compose.setAapsContent(screen) {
            Column {
                BgCard(bgInfo = bgInfo(bgText = "60", bgRange = BgRange.LOW), timeAgoText = "", readings = emptyList(), predictions = emptyList())
                BgCard(bgInfo = bgInfo(bgText = "250", bgRange = BgRange.HIGH), timeAgoText = "", readings = emptyList(), predictions = emptyList())
            }
        }

        compose.onNodeWithText("Low", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("High", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Glucose: 60, low, Flat, delta +2").assertExists()
        compose.onNodeWithContentDescription("Glucose: 250, high, Flat, delta +2").assertExists()
    }

    @Test
    fun saysThatAReadingIsOld() {
        compose.setAapsContent(screen) { BgCard(bgInfo = bgInfo(isOutdated = true), timeAgoText = "12 min ago", readings = emptyList(), predictions = emptyList()) }

        compose.onNodeWithContentDescription("Glucose: 120, Flat, delta +2, 12 min ago, old reading").assertExists()
        compose.onNodeWithText("old reading", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+2", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun showsPlaceholderWithoutAReading() {
        compose.setAapsContent(screen) { BgCard(bgInfo = null, timeAgoText = "2 min ago", readings = emptyList(), predictions = emptyList()) }

        compose.onNodeWithText("---").assertIsDisplayed()
        compose.onNodeWithText("2 min ago").assertDoesNotExist()
    }

    @Test
    fun drawsEveryTrendArrow() {
        compose.setAapsContent(screen) {
            Column { TrendArrow.entries.forEach { BgCard(bgInfo = bgInfo(trendArrow = it), timeAgoText = "", readings = emptyList(), predictions = emptyList()) } }
        }

        compose.onAllNodesWithText("120", useUnmergedTree = true).assertCountEquals(TrendArrow.entries.size)
    }

    /** The scene must take readings, a gap and predictions, in every mood. */
    @Test
    fun drawsTheSceneWithReadingsAndPredictions() {
        val now = bgInfo().timestamp
        val readings = listOf(1, 2, 3, 12, 13).map { BgDataPoint(now - T.mins(it * 5L).msecs(), 100.0 + it, BgRange.IN_RANGE, BgType.BUCKETED) }
        val predictions = listOf(BgDataPoint(now + T.mins(5).msecs(), 125.0, BgRange.IN_RANGE, BgType.IOB_PREDICTION))
        compose.setAapsContent(screen) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                BgRange.entries.forEach { BgCard(bgInfo = bgInfo(bgRange = it), timeAgoText = "", readings = readings, predictions = predictions) }
            }
        }

        compose.onRoot().captureToImage()
        compose.onAllNodesWithText("120", useUnmergedTree = true).assertCountEquals(BgRange.entries.size)
    }
}

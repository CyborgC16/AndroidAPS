package app.aaps.ui.compose.weekStory

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.ui.compose.overview.KOALA_CURVE_STEPS
import app.aaps.ui.compose.overview.KoalaCurve
import app.aaps.ui.compose.testing.AapsScreenFixture
import app.aaps.ui.compose.testing.setAapsContent
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeekStoryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val screen = AapsScreenFixture()

    private val story = WeekStory(
        week = StoryWeek(from = 0L, to = 1L),
        shares = RangeShares(below = 0.002, inRange = 0.718, above = 0.28),
        measured = 0.8,
        previousInRange = 0.65,
        tone = WeekTone.CALM,
        moments = listOf(WeekMoment.BestDay(day = 0L, inRange = 0.9), WeekMoment.CalmNights(nights = 4, measured = 6)),
        curve = KoalaCurve(mgdl = List(KOALA_CURVE_STEPS + 1) { 120f }, measured = List(KOALA_CURVE_STEPS + 1) { true }, predictions = emptyList())
    )

    @Before
    fun setUp() {
        whenever(screen.dateUtil.dateStringShort(any())).thenReturn("13/12")
        whenever(screen.dateUtil.dayNameString(any(), any())).thenReturn("Wednesday")
        whenever(screen.profileUtil.fromMgdlToStringInUnits(any(), any())).thenReturn("70")
    }

    private fun show(state: WeekStoryUiState) = compose.setAapsContent(screen) { WeekStoryContent(state = state, onNavigateBack = {}) }

    @Test
    fun showsTheWholePictureAndTheGoodMoments() {
        show(WeekStoryUiState(loading = false, story = story))

        compose.onNodeWithText("72%", useUnmergedTree = true).assertExists()
        // The low part is told too, also when it is short
        compose.onNodeWithText("Below <1%, above 28%", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The week before: 65%", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("I have readings for 80% of the week.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Wednesday, 90% in range", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("4 of 6, always in range from midnight to 6", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun saysWhenThereIsNothingToTell() {
        show(WeekStoryUiState(loading = false, story = story.copy(moments = emptyList())))

        compose.onNodeWithText("No special moment this week, and that is fine. A new week starts now.").assertExists()
    }

    @Test
    fun saysWhenThereAreTooFewReadings() {
        show(WeekStoryUiState(loading = false, story = null))

        compose.onNodeWithText("I slept too much this week: there are not enough readings to tell a story.").assertIsDisplayed()
    }

    @Test
    fun theCardOpensOrCloses() {
        var opened = 0
        var closed = 0
        compose.setAapsContent(screen) { WeekStoryBannerContent(onOpen = { opened++ }, onClose = { closed++ }) }

        compose.onNodeWithContentDescription("Close").performClick()
        assertThat(opened to closed).isEqualTo(0 to 1)
        compose.onNodeWithText("The koala's week is ready").performClick()
        assertThat(opened to closed).isEqualTo(1 to 1)
    }
}

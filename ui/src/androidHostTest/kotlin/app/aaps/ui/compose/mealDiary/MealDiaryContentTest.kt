package app.aaps.ui.compose.mealDiary

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.core.data.time.T
import app.aaps.ui.compose.testing.AapsScreenFixture
import app.aaps.ui.compose.testing.setAapsContent
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MealDiaryContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val screen = AapsScreenFixture()
    private val mealTime = T.days(1000).msecs()

    private fun meal(timestamp: Long, dish: String, carbs: Int) = DiaryMeal(
        timestamp = timestamp, dish = dish, note = "", carbs = carbs, foods = listOf(DiaryFood("Spaghetti", 210.0, carbs.toDouble())),
        course = MealCourse(listOf(0L to 110.0, 60L to 190.0, 70L to 185.0, 240L to 125.0).map { (minutes, mgdl) -> BgReading(timestamp + T.mins(minutes).msecs(), mgdl) }, carbs)
    )

    private val state = MealDiaryUiState(
        meals = listOf(meal(mealTime, "Pasta al pesto", 62), meal(mealTime - T.days(7).msecs(), "pasta al pesto", 70), meal(mealTime - T.days(8).msecs(), "Pizza", 95)),
        range = 70.0..180.0
    )

    @Before
    fun setUp() {
        whenever(screen.dateUtil.dateAndTimeString(any())).thenAnswer { "day ${(it.arguments[0] as Long) / T.days(1).msecs()}" }
        whenever(screen.dateUtil.timeString(any<Long>())).thenReturn("13:05")
        whenever(screen.profileUtil.fromMgdlToStringInUnits(anyOrNull(), any())).thenAnswer { (it.arguments[0] as Double).toInt().toString() }
    }

    @Test
    fun aMealInTheListOpens() {
        val opened = mutableListOf<Long>()
        compose.setAapsContent(screen) { MealDiaryContent(state, MealDiaryActions(onOpen = { opened += it })) }

        compose.onNodeWithText("95 g", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Pizza").performClick()

        assertThat(opened).containsExactly(mealTime - T.days(8).msecs())
    }

    @Test
    fun anOpenMealShowsItsCurveAndTheOtherTimesOfTheDish() {
        val opened = mutableListOf<Long>()
        compose.setAapsContent(screen) { MealDiaryContent(state.copy(openIds = listOf(mealTime)), MealDiaryActions(onOpen = { opened += it })) }

        compose.onNodeWithContentDescription("Glucose curve from 30 minutes before the meal to 4 hours after").assertExists()
        compose.onNodeWithText("190", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Carbs entered in these hours: 62 g").assertExists()
        compose.onNodeWithText("Pizza").assertDoesNotExist()
        compose.onNodeWithText("day 993").performScrollTo().performClick()

        assertThat(opened).containsExactly(mealTime - T.days(7).msecs())
    }

    @Test
    fun aMealIsRemovedOnlyAfterAQuestion() {
        val deleted = mutableListOf<Long>()
        compose.setAapsContent(screen) { MealDiaryContent(state.copy(openIds = listOf(mealTime)), MealDiaryActions(onDelete = { deleted += it })) }

        compose.onNodeWithContentDescription("Delete").performClick()
        assertThat(deleted).isEmpty()
        compose.onNodeWithText("OK").performClick()

        assertThat(deleted).containsExactly(mealTime)
    }

    @Test
    fun anEmptyDiarySaysHowMealsGetThere() {
        compose.setAapsContent(screen) { MealDiaryContent(MealDiaryUiState(meals = emptyList(), range = 70.0..180.0), MealDiaryActions()) }

        compose.onNodeWithText("Nothing here yet", substring = true).assertIsDisplayed()
    }
}

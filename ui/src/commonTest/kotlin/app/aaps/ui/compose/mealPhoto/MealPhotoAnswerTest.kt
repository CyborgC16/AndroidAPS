package app.aaps.ui.compose.mealPhoto

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class MealPhotoAnswerTest {

    private val pasta = """{"name": "Pasta", "portion_g": 200, "carbs_g": 60, "carbs_low_g": 50, "carbs_high_g": 72.5}"""

    private fun answer(foods: String, meal: String = "\"123456\"") = """{"meal": $meal, "foods": [$foods], "question": "Which sauce?"}"""

    private fun errorOf(text: String): MealEstimateError =
        (MealPhotoAnswer.read(text, "123456") as MealEstimateResult.Failure).error

    @Test
    fun readsAnAnswerInACodeBlockWithTextAroundIt() {
        val result = MealPhotoAnswer.read("Here it is:\n```json\n${answer(pasta)}\n```\nEnjoy!", "123456")

        assertEquals(MealEstimateResult.Success(MealEstimate(listOf(EstimatedFood("Pasta", 200.0, 60.0, 50.0, 72.5)), "Which sauce?")), result)
    }

    @Test
    fun readsTheMealCodeAlsoAsANumber() {
        assertTrue(MealPhotoAnswer.read(answer(pasta, meal = "123456"), "123456") is MealEstimateResult.Success)
    }

    @Test
    fun refusesTheAnswerForAnotherMeal() {
        assertEquals(MealEstimateError.OTHER_MEAL, errorOf(answer(pasta, meal = "\"654321\"")))
    }

    @Test
    fun anEmptyListMeansNoFood() {
        assertEquals(MealEstimateError.NO_FOOD, errorOf(answer("")))
    }

    @Test
    fun refusesTextThatIsNotAWholeAnswer() {
        assertEquals(MealEstimateError.BAD_ANSWER, errorOf("About 60 g of carbs"))
        assertEquals(MealEstimateError.BAD_ANSWER, errorOf(answer(pasta).dropLast(20)))
        assertEquals(MealEstimateError.BAD_ANSWER, errorOf("""{"foods": [$pasta]}"""))
    }

    @Test
    fun oneBadFoodMakesTheWholeAnswerBad() {
        val bad = listOf(
            """{"name": "Bread", "portion_g": 50, "carbs_low_g": 20, "carbs_high_g": 30}""",
            """{"name": "Bread", "portion_g": 50, "carbs_g": "25", "carbs_low_g": 20, "carbs_high_g": 30}""",
            """{"name": "Bread", "portion_g": 50, "carbs_g": 60, "carbs_low_g": 20, "carbs_high_g": 70}""",
            """{"name": "Bread", "portion_g": 50, "carbs_g": 25, "carbs_low_g": 30, "carbs_high_g": 40}""",
            """{"name": "Bread", "portion_g": 50, "carbs_g": 5, "carbs_low_g": -1, "carbs_high_g": 30}""",
            """{"name": "", "portion_g": 50, "carbs_g": 25, "carbs_low_g": 20, "carbs_high_g": 30}""",
            """{"name": "Bread", "portion_g": 9000, "carbs_g": 25, "carbs_low_g": 20, "carbs_high_g": 30}"""
        )
        bad.forEach { food -> assertEquals(MealEstimateError.BAD_ANSWER, errorOf(answer("$pasta, $food")), food) }
    }

    @Test
    fun theRequestHasTheCodeTheNoteAndTheLanguage() {
        val request = MealPhotoAnswer.request("123456", " 80 g dry pasta ", "it-IT")

        assertTrue("\"meal\": \"123456\"" in request)
        assertTrue("about the meal: 80 g dry pasta" in request)
        assertTrue("it-IT" in request)
    }

    /** AAPS copies the request, so it is what the user pastes when they forget to copy the answer. */
    @Test
    fun theRequestItselfIsNotAnAnswer() {
        assertEquals(MealEstimateError.BAD_ANSWER, errorOf(MealPhotoAnswer.request("123456", "", "en")))
    }
}

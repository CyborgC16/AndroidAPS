package app.aaps.ui.compose.mealPhoto

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * One meal: what the AI estimated and what the user confirmed. The next phases learn from the
 * difference. The photo is not here but in the [app.aaps.ui.compose.mealDiary.MealDiary].
 *
 * Confirmed means that the carbs were handed to the bolus calculator. Whether a bolus followed is in
 * the treatments, not here.
 */
internal data class MealRecord(
    val timestamp: Long,
    val note: String,
    val estimate: MealEstimate,
    val confirmed: List<MealFood>,
    val confirmedCarbs: Int
) {

    fun toJsonLine(): String = buildJsonObject {
        put("v", FORMAT_VERSION)
        put("timestamp", timestamp)
        put("note", note)
        putJsonArray("estimated") {
            estimate.foods.forEach { food ->
                addJsonObject {
                    put("name", food.name)
                    put("portion", food.portionGrams)
                    put("carbs", food.carbs)
                    put("carbsLow", food.carbsLow)
                    put("carbsHigh", food.carbsHigh)
                }
            }
        }
        putJsonArray("confirmed") {
            confirmed.forEach { food ->
                addJsonObject {
                    // The place of the food in "estimated", so a renamed food is still the same one.
                    // Null for a food the user added.
                    put("estimatedIndex", food.estimatedIndex)
                    put("name", food.name)
                    put("portion", food.portionGrams)
                    put("carbs", food.carbs)
                }
            }
        }
        put("confirmedCarbs", confirmedCarbs)
    }.toString()

    private companion object {

        const val FORMAT_VERSION = 1
    }
}

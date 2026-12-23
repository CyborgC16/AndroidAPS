package app.aaps.ui.compose.mealDiary

import androidx.compose.runtime.Immutable
import app.aaps.core.data.time.T
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * One meal in the diary.
 *
 * @param timestamp when the carbs were confirmed. It also names the meal: it is the same number as in
 *   the [app.aaps.ui.compose.mealPhoto.MealRecordStore] line of this meal.
 * @param dish the name of the dish. Meals with the same name are the same dish, see
 *   [isSameDish]. Empty when no food had a name.
 * @param carbs the confirmed carbs in grams
 * @param course what happened after the meal, or null while that is not in the diary yet
 */
@Immutable
data class DiaryMeal(
    val timestamp: Long,
    val dish: String,
    val note: String,
    val carbs: Int,
    val foods: List<DiaryFood>,
    val course: MealCourse? = null
) {

    /** The time the curve covers. */
    val courseStart: Long get() = timestamp - BEFORE_MEAL
    val courseEnd: Long get() = timestamp + AFTER_MEAL

    fun isSameDish(other: DiaryMeal): Boolean = dish.isNotBlank() && dishKey(dish) == dishKey(other.dish)

    fun toJson(): String = buildJsonObject {
        put("v", FORMAT_VERSION)
        put("timestamp", timestamp)
        put("dish", dish)
        put("note", note)
        put("carbs", carbs)
        putJsonArray("foods") {
            foods.forEach { food ->
                addJsonObject {
                    put("name", food.name)
                    put("portion", food.portionGrams)
                    put("carbs", food.carbs)
                }
            }
        }
        course?.let { course ->
            putJsonObject("course") {
                put("carbsEntered", course.carbsEntered)
                putJsonArray("bg") {
                    course.readings.forEach { reading ->
                        addJsonArray {
                            add(reading.timestamp)
                            add(reading.mgdl)
                        }
                    }
                }
            }
        }
    }.toString()

    companion object {

        private const val FORMAT_VERSION = 1

        /** A little of the time before, to see where BG was and where it was going. */
        val BEFORE_MEAL = T.mins(30).msecs()
        val AFTER_MEAL = T.hours(AFTER_MEAL_HOURS.toLong()).msecs()

        /** The meal in [root], or null when it is not one. */
        fun fromJson(root: JsonObject): DiaryMeal? {
            return DiaryMeal(
                timestamp = root.value("timestamp")?.longOrNull ?: return null,
                dish = root.value("dish")?.contentOrNull ?: return null,
                note = root.value("note")?.contentOrNull.orEmpty(),
                carbs = root.value("carbs")?.intOrNull ?: return null,
                foods = (root["foods"] as? JsonArray).orEmpty().map { readFood(it as? JsonObject ?: return null) ?: return null },
                course = (root["course"] as? JsonObject)?.let { readCourse(it) }
            )
        }

        private fun readFood(food: JsonObject): DiaryFood? {
            return DiaryFood(
                name = food.value("name")?.contentOrNull ?: return null,
                portionGrams = food.value("portion")?.doubleOrNull ?: return null,
                carbs = food.value("carbs")?.doubleOrNull ?: return null
            )
        }

        private fun readCourse(course: JsonObject): MealCourse? {
            val readings = (course["bg"] as? JsonArray ?: return null).map { pair ->
                val values = pair as? JsonArray ?: return null
                BgReading(
                    timestamp = (values.getOrNull(0) as? JsonPrimitive)?.longOrNull ?: return null,
                    mgdl = (values.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
                )
            }
            return MealCourse(readings, course.value("carbsEntered")?.intOrNull ?: return null)
        }

        private fun JsonObject.value(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    }
}

@Immutable
data class DiaryFood(val name: String, val portionGrams: Double, val carbs: Double)

/** One BG value, always in mg/dl. */
@Immutable
data class BgReading(val timestamp: Long, val mgdl: Double)

/**
 * What happened from [DiaryMeal.courseStart] to [DiaryMeal.courseEnd].
 *
 * @param readings oldest first
 * @param carbsEntered all the carbs in the treatments in that time. Other than the carbs of the meal when
 *   something else was eaten too, or when the meal was not entered after all.
 */
@Immutable
data class MealCourse(val readings: List<BgReading>, val carbsEntered: Int)

/** The few values that tell a curve. [before] and [after] are null when there was no reading near that time. */
@Immutable
internal data class CourseSummary(
    val before: BgReading?,
    val highest: BgReading?,
    val lowest: BgReading?,
    val after: BgReading?
)

internal fun DiaryMeal.summary(): CourseSummary? {
    val readings = course?.readings.orEmpty()
    val sinceMeal = readings.filter { it.timestamp >= timestamp }
    if (readings.isEmpty()) return null
    fun near(time: Long) = readings.minBy { distance(it.timestamp, time) }.takeIf { distance(it.timestamp, time) <= MAX_READING_GAP }
    return CourseSummary(
        before = near(timestamp),
        highest = sinceMeal.maxByOrNull { it.mgdl },
        lowest = sinceMeal.minByOrNull { it.mgdl },
        after = near(courseEnd)
    )
}

private fun distance(a: Long, b: Long) = if (a > b) a - b else b - a

/** Case and spaces do not make another dish. */
internal fun dishKey(name: String): String = name.trim().lowercase().replace(spaces, " ")

private val spaces = Regex("\\s+")

internal const val AFTER_MEAL_HOURS = 4

/** Readings further apart than this have a gap between them, and no line is drawn there. */
internal val MAX_READING_GAP = T.mins(15).msecs()

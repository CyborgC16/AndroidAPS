package app.aaps.ui.compose.mealPhoto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The text that goes to the Claude app with a photo, and the reading of the answer the user copies back.
 *
 * It goes through the Claude app and the account of the user, and not through the Claude API, because
 * the API is paid for apart from a subscription, and a subscription may not be used by another app.
 *
 * The estimate can end up as insulin, so an answer that is not whole and plausible is
 * [MealEstimateError.BAD_ANSWER], never a repaired number.
 */
internal object MealPhotoAnswer {

    /** The largest portion of one food, in grams, that is read as an answer and not as a mistake. */
    const val MAX_PORTION_GRAMS = 3000.0

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @param mealCode comes back in the answer. It ties the answer to this photo: without it, an answer
     *   copied for an earlier meal would be taken for this one.
     * @param note what the user wrote about the meal, or empty
     * @param languageTag the language for the food names, as a BCP 47 tag
     */
    fun request(mealCode: String, note: String, languageTag: String): String = buildString {
        append(INSTRUCTIONS)
        append("\n\nWrite the food names and the question in the language with the tag ").append(languageTag).append('.')
        if (note.isNotBlank()) append("\n\nWhat the person eating says about the meal: ").append(note.trim())
        // Not valid JSON on purpose: this text, copied by mistake, must not be read as an answer.
        append("\n\nAnswer with one code block and nothing else. In it, one JSON object of this form:\n")
        append("{\"meal\": \"").append(mealCode).append("\", \"foods\": [{\"name\": <text>, \"portion_g\": <number>, ")
        append("\"carbs_g\": <number>, \"carbs_low_g\": <number>, \"carbs_high_g\": <number>}], \"question\": <text>}")
    }

    /** Reads [answer], which may have other text around the JSON object. */
    fun read(answer: String, mealCode: String): MealEstimateResult {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end < start) return failure(MealEstimateError.BAD_ANSWER)
        val root = try {
            json.parseToJsonElement(answer.substring(start, end + 1)) as? JsonObject
        } catch (_: IllegalArgumentException) {
            // SerializationException is one of these.
            null
        } ?: return failure(MealEstimateError.BAD_ANSWER)

        val code = root.text("meal") ?: return failure(MealEstimateError.BAD_ANSWER)
        if (code != mealCode) return failure(MealEstimateError.OTHER_MEAL)
        val listed = root["foods"] as? JsonArray ?: return failure(MealEstimateError.BAD_ANSWER)
        // One food that cannot be read makes the whole answer bad: leaving it out would lower the sum.
        val foods = listed.map { element -> (element as? JsonObject)?.let { readFood(it) } ?: return failure(MealEstimateError.BAD_ANSWER) }
        if (foods.isEmpty()) return failure(MealEstimateError.NO_FOOD)
        return MealEstimateResult.Success(MealEstimate(foods = foods, question = root.text("question").orEmpty().trim()))
    }

    private fun readFood(food: JsonObject): EstimatedFood? {
        val name = food.text("name")?.trim().orEmpty()
        val portion = food.number("portion_g") ?: return null
        val carbs = food.number("carbs_g") ?: return null
        val low = food.number("carbs_low_g") ?: return null
        val high = food.number("carbs_high_g") ?: return null
        val plausible = name.isNotEmpty() && portion > 0.0 && portion <= MAX_PORTION_GRAMS &&
            low >= 0.0 && low <= carbs && carbs <= high && carbs <= portion
        return if (plausible) EstimatedFood(name, portion, carbs, low, high) else null
    }

    private fun failure(error: MealEstimateError) = MealEstimateResult.Failure(error)

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

    private val INSTRUCTIONS = """
        Estimate the carbohydrates of the meal in the photo, for a person with type 1 diabetes who counts carbs.
        The person checks and corrects your numbers before using them.

        List every food and drink that contains carbs, each with the weight of the portion as eaten. Include sauces, bread, sugar and drinks you can see. Count available carbs, without fibre, as on European food labels. Use plates, cutlery and hands in the photo to judge the size.

        A weight or a label the person gives counts more than what you see. If they give a dry or raw weight, use it for the carbs and still report the weight as eaten.

        Give your best estimate, not a cautious one: too high and too low are both harmful. Show how unsure you are with the low and high values, and make the range wide when the size or the ingredients are hard to see. In "question", put the one question whose answer would improve the estimate most, or an empty text. Leave the list of foods empty if the photo shows no food with carbs. Do not give advice about insulin.
    """.trimIndent()
}

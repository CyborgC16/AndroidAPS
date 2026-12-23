package app.aaps.ui.compose.mealPhoto

/**
 * One food the AI recognised in the photo.
 *
 * @param portionGrams the weight of the portion as eaten
 * @param carbs the carbs of the portion in grams, without fibre
 * @param carbsLow the low end of what is plausible
 * @param carbsHigh the high end of what is plausible
 */
data class EstimatedFood(
    val name: String,
    val portionGrams: Double,
    val carbs: Double,
    val carbsLow: Double,
    val carbsHigh: Double
)

/**
 * The answer to one photo.
 *
 * @param question what the AI would need to know for a better estimate, or empty
 */
data class MealEstimate(
    val foods: List<EstimatedFood>,
    val question: String
)

/** Why there is no estimate. The user can always type the carbs in the calculator instead. */
enum class MealEstimateError {

    /** The Claude app is not on this phone, or it did not take the photo. */
    NO_APP,

    /** Nothing is copied. */
    NO_ANSWER,

    /** The answer is for an earlier photo or question. */
    OTHER_MEAL,

    /** The AI sees no food with carbs in the photo. */
    NO_FOOD,

    /** An answer that cannot be trusted: not the asked form, cut off, or with impossible numbers. */
    BAD_ANSWER
}

sealed interface MealEstimateResult {

    data class Success(val estimate: MealEstimate) : MealEstimateResult
    data class Failure(val error: MealEstimateError) : MealEstimateResult
}

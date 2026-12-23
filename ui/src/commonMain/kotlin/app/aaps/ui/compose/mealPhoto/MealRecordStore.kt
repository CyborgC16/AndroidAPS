package app.aaps.ui.compose.mealPhoto

/**
 * Keeps what was estimated and what the user made of it, one line of text for each meal.
 *
 * It is a file of its own and not a table in the AAPS database, on purpose: a table would need a new
 * database version, which clashes with the versions of later AAPS releases, and going back to an
 * older version drops the whole database.
 */
interface MealRecordStore {

    /** Adds [line], which has no line break in it. Returns false when it could not be written. */
    fun append(line: String): Boolean
}

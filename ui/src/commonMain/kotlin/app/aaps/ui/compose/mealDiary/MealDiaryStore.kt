package app.aaps.ui.compose.mealDiary

import androidx.compose.ui.graphics.ImageBitmap

/**
 * The files of the meal diary: a text and a photo for each meal, named by the time of the meal.
 *
 * Files and not a table in the AAPS database, for the reason in
 * [app.aaps.ui.compose.mealPhoto.MealRecordStore]. One file for each meal, so a damaged one costs one
 * meal and not the diary.
 */
interface MealDiaryStore {

    /** The texts of all meals, in no order. */
    fun readAll(): List<String>

    /** The text of one meal, or null when there is none. */
    fun read(id: Long): String?

    /** Writes the text of a meal, whole or not at all. Returns false when that failed. */
    fun write(id: Long, text: String): Boolean

    /** Keeps a smaller copy of [jpeg]. Returns false when that failed. */
    fun writePhoto(id: Long, jpeg: ByteArray): Boolean

    /** The photo of a meal, about [edge] pixels long, or null when there is none. */
    fun photo(id: Long, edge: Int): ImageBitmap?

    /** Removes the text and the photo of a meal. */
    fun delete(id: Long)
}

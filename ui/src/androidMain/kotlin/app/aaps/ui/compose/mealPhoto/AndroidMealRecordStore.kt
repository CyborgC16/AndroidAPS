package app.aaps.ui.compose.mealPhoto

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.File
import java.io.IOException

/** The meals in a file in the private folder of the app. */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidMealRecordStore(private val context: Context) : MealRecordStore {

    override fun append(line: String): Boolean =
        try {
            File(context.filesDir, FILE_NAME).appendText(line + "\n")
            true
        } catch (_: IOException) {
            false
        }

    private companion object {

        const val FILE_NAME = "meal_photo_records.jsonl"
    }
}

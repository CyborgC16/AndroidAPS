package app.aaps.ui.compose.mealDiary

import androidx.compose.ui.graphics.ImageBitmap
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.concurrent.aapsIoDispatcher
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.utils.DateUtil
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

/**
 * The confirmed meals with their photo, and what BG did in the hours after each one.
 *
 * It only looks back. It reads BG and carbs from the database, writes nothing there, and nothing in the
 * calculator or the loop reads the diary.
 */
@SingleIn(AppScope::class)
@Inject
class MealDiary(
    private val store: MealDiaryStore,
    private val persistenceLayer: PersistenceLayer,
    private val dateUtil: DateUtil,
    private val aapsLogger: AAPSLogger
) {

    /** A change reads the file, changes it and writes it. Two at once would lose one of them. */
    private val mutex = Mutex()

    /** Adds a meal. The meal stays without a photo when there is none or it cannot be kept. */
    suspend fun add(meal: DiaryMeal, photo: ByteArray?): Boolean = withContext(aapsIoDispatcher) {
        mutex.withLock {
            val added = store.write(meal.timestamp, meal.toJson())
            if (added && photo != null && !store.writePhoto(meal.timestamp, photo))
                aapsLogger.error(LTag.UI, "Meal diary: the photo could not be kept")
            added
        }
    }

    /**
     * All meals, the last one first, each with its course as far as it is known.
     *
     * The database forgets BG after some months. So the course of a meal that is long over goes into the
     * diary here, and is read from there from then on.
     */
    suspend fun meals(): List<DiaryMeal> = withContext(aapsIoDispatcher) {
        val stored = mutex.withLock { store.readAll().mapNotNull { read(it) } }
        stored.sortedByDescending { it.timestamp }.map { meal ->
            if (meal.course != null) return@map meal
            val course = readCourse(meal)
            if (dateUtil.now() >= meal.courseEnd + SETTLED_AFTER) change(meal.timestamp) { it.copy(course = course) }
            meal.copy(course = course)
        }
    }

    suspend fun rename(id: Long, dish: String): Boolean = withContext(aapsIoDispatcher) {
        change(id) { it.copy(dish = dish.trim()) }
    }

    suspend fun delete(id: Long) = withContext(aapsIoDispatcher) {
        mutex.withLock { store.delete(id) }
    }

    suspend fun photo(id: Long, edge: Int): ImageBitmap? = withContext(aapsIoDispatcher) { store.photo(id, edge) }

    /** Changes the meal as it is in its file now. Does nothing when it was removed meanwhile. */
    private suspend fun change(id: Long, change: (DiaryMeal) -> DiaryMeal): Boolean = mutex.withLock {
        val meal = store.read(id)?.let { read(it) } ?: return false
        store.write(id, change(meal).toJson())
    }

    private suspend fun readCourse(meal: DiaryMeal): MealCourse {
        val readings = persistenceLayer.getBgReadingsDataFromTimeToTime(meal.courseStart, meal.courseEnd, ascending = true)
        val carbs = persistenceLayer.getCarbsFromTimeToTimeExpanded(meal.courseStart, meal.courseEnd, ascending = true)
        return MealCourse(
            readings = readings.map { BgReading(it.timestamp, it.value) },
            carbsEntered = carbs.sumOf { it.amount }.roundToInt()
        )
    }

    /** A text that cannot be read is left out and its file is kept: a later version may read it. */
    private fun read(text: String): DiaryMeal? {
        val meal = try {
            (Json.parseToJsonElement(text) as? JsonObject)?.let { DiaryMeal.fromJson(it) }
        } catch (_: IllegalArgumentException) {
            // SerializationException is one of these.
            null
        }
        if (meal == null) aapsLogger.error(LTag.UI, "Meal diary: a meal could not be read")
        return meal
    }

    private companion object {

        /** Readings can come late, for example after the phone was away from the sensor. */
        val SETTLED_AFTER = T.days(1).msecs()
    }
}

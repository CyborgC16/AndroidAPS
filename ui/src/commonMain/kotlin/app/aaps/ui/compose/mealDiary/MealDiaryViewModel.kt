package app.aaps.ui.compose.mealDiary

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.core.keys.interfaces.Preferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The meal diary: the list of meals, and one meal with the other times of the same dish. */
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
@ViewModelKey
@Inject
class MealDiaryViewModel(
    private val diary: MealDiary,
    private val profileUtil: ProfileUtil,
    private val preferences: Preferences,
    private val aapsLogger: AAPSLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(MealDiaryUiState(range = readRange()))
    val uiState: StateFlow<MealDiaryUiState> = _uiState.asStateFlow()

    /** Reads the diary again. The curve of a meal that is not over grows meanwhile. */
    fun load() {
        viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        val meals = diary.meals()
        _uiState.update { it.copy(meals = meals, range = readRange()) }
    }

    fun search(query: String) = _uiState.update { it.copy(query = query) }

    fun open(id: Long) = _uiState.update { it.copy(openIds = it.openIds + id) }

    /** Back to the meal before, or to the list. */
    fun closeMeal() = _uiState.update { it.copy(openIds = it.openIds.dropLast(1)) }

    fun rename(id: Long, dish: String) {
        if (dish.isBlank()) return
        viewModelScope.launch {
            if (!diary.rename(id, dish)) aapsLogger.error(LTag.UI, "Meal diary: the dish could not be renamed")
            reload()
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            diary.delete(id)
            _uiState.update { state -> state.copy(openIds = state.openIds.filter { it != id }) }
            reload()
        }
    }

    suspend fun photo(id: Long, edge: Int): ImageBitmap? = diary.photo(id, edge)

    private fun readRange(): ClosedFloatingPointRange<Double> {
        val low = profileUtil.convertToMgdl(preferences.get(UnitDoubleKey.OverviewLowMark), profileUtil.units)
        val high = profileUtil.convertToMgdl(preferences.get(UnitDoubleKey.OverviewHighMark), profileUtil.units)
        return low..high
    }
}

/**
 * @param meals the last one first, or null until they are read
 * @param openIds the meals opened one from another, the shown one last. Empty for the list.
 * @param range the low and the high mark of the overview, in mg/dl
 */
@Immutable
data class MealDiaryUiState(
    val meals: List<DiaryMeal>? = null,
    val query: String = "",
    val openIds: List<Long> = emptyList(),
    val range: ClosedFloatingPointRange<Double>
) {

    val found: List<DiaryMeal>
        get() = meals.orEmpty().filter { meal ->
            query.isBlank() || meal.dish.contains(query.trim(), ignoreCase = true) ||
                meal.foods.any { it.name.contains(query.trim(), ignoreCase = true) }
        }

    val openMeal: DiaryMeal? get() = openIds.lastOrNull()?.let { id -> meals?.find { it.timestamp == id } }

    /** The other times of the dish that is open. */
    val otherTimes: List<DiaryMeal>
        get() = openMeal?.let { open -> meals.orEmpty().filter { it.timestamp != open.timestamp && it.isSameDish(open) } }.orEmpty()

    /** The dishes in the diary, to pick a name instead of writing it a little differently each time. */
    val dishes: List<String> get() = meals.orEmpty().map { it.dish }.filter { it.isNotBlank() }.distinctBy { dishKey(it) }
}

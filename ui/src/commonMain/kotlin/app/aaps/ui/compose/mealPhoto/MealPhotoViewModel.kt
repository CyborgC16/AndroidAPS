package app.aaps.ui.compose.mealPhoto

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import app.aaps.core.interfaces.concurrent.aapsIoDispatcher
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.resources.TextRefValueRegistry
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.ui.compose.mealDiary.DiaryFood
import app.aaps.ui.compose.mealDiary.DiaryMeal
import app.aaps.ui.compose.mealDiary.MealDiary
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The carbs of a meal from its photo: photo, estimate by the Claude app, corrections, and then the
 * bolus calculator.
 *
 * It never gives insulin and never stores carbs in the treatments. The only way out is [confirm],
 * which the user has to press after seeing every food.
 */
@AssistedInject
class MealPhotoViewModel(
    @Assisted private val savedStateHandle: SavedStateHandle,
    private val photoShare: MealPhotoShare,
    private val recordStore: MealRecordStore,
    private val diary: MealDiary,
    private val constraintChecker: ConstraintsChecker,
    private val dateUtil: DateUtil,
    private val aapsLogger: AAPSLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        // The system may close AAPS while the user is in the Claude app. The answer must still fit then.
        MealPhotoUiState(
            step = if (savedStateHandle.get<String>(KEY_MEAL_CODE) == null) MealPhotoStep.CAMERA else MealPhotoStep.ASKED,
            note = savedStateHandle[KEY_NOTE] ?: ""
        )
    )
    val uiState: StateFlow<MealPhotoUiState> = _uiState.asStateFlow()

    private var estimate: MealEstimate? = null
    private var nextFoodId = 0

    init {
        viewModelScope.launch {
            val maxCarbs = constraintChecker.getMaxCarbsAllowed().value()
            _uiState.update { it.copy(maxCarbs = maxCarbs) }
        }
    }

    fun onPhoto(jpeg: ByteArray) {
        viewModelScope.launch {
            val saved = withContext(aapsIoDispatcher) { photoShare.savePhoto(jpeg) }
            if (!saved) aapsLogger.error(LTag.UI, "Meal photo: the photo could not be saved")
            _uiState.update { it.copy(step = MealPhotoStep.NOTE, error = null) }
        }
    }

    fun newPhoto() {
        photoShare.deletePhoto()
        savedStateHandle.remove<String>(KEY_MEAL_CODE)
        savedStateHandle.remove<String>(KEY_NOTE)
        estimate = null
        _uiState.update { MealPhotoUiState(maxCarbs = it.maxCarbs) }
    }

    fun updateNote(note: String) {
        val kept = note.take(MAX_NOTE_LENGTH)
        savedStateHandle[KEY_NOTE] = kept
        _uiState.update { it.copy(note = kept) }
    }

    /** Opens the Claude app. Asking again gets a new code, so the answer before does not fit any more. */
    fun askClaude() {
        val mealCode = Random.nextInt(MIN_MEAL_CODE, MAX_MEAL_CODE).toString()
        if (photoShare.openClaude(MealPhotoAnswer.request(mealCode, _uiState.value.note, appLanguage()))) {
            savedStateHandle[KEY_MEAL_CODE] = mealCode
            estimate = null
            _uiState.update { it.copy(step = MealPhotoStep.ASKED, foods = emptyList(), question = "", error = null) }
        } else _uiState.update { it.copy(error = MealEstimateError.NO_APP) }
    }

    fun pasteAnswer() {
        val mealCode = savedStateHandle.get<String>(KEY_MEAL_CODE) ?: return
        val answer = photoShare.copiedText()
        val result = if (answer == null) MealEstimateResult.Failure(MealEstimateError.NO_ANSWER) else MealPhotoAnswer.read(answer, mealCode)
        when (result) {
            is MealEstimateResult.Success -> show(result.estimate)

            is MealEstimateResult.Failure -> {
                aapsLogger.warn(LTag.UI, "Meal photo: no estimate, ${result.error}")
                _uiState.update { it.copy(error = result.error) }
            }
        }
    }

    private fun show(result: MealEstimate) {
        estimate = result
        val foods = result.foods.mapIndexed { index, food ->
            MealFood(
                id = nextFoodId++, estimatedIndex = index, name = food.name, portionGrams = food.portionGrams,
                carbs = food.carbs, carbsLow = food.carbsLow, carbsHigh = food.carbsHigh, estimated = food
            )
        }
        _uiState.update { it.copy(step = MealPhotoStep.RESULT, foods = foods, question = result.question, error = null) }
    }

    fun updateName(id: Int, name: String) = updateFood(id) { it.copy(name = name) }

    /** A portion twice as large has twice the carbs. A food the user added has no estimate to scale. */
    fun updatePortion(id: Int, grams: Double) = updateFood(id) { food ->
        val estimated = food.estimated ?: return@updateFood food.copy(portionGrams = grams)
        val factor = grams / estimated.portionGrams
        food.copy(portionGrams = grams, carbs = estimated.carbs * factor, carbsLow = estimated.carbsLow * factor, carbsHigh = estimated.carbsHigh * factor)
    }

    /** Carbs the user knows. The range was about the estimate, so it is gone. */
    fun updateCarbs(id: Int, carbs: Double) = updateFood(id) { it.copy(carbs = carbs, carbsLow = carbs, carbsHigh = carbs) }

    fun removeFood(id: Int) = _uiState.update { state -> state.copy(foods = state.foods.filter { it.id != id }) }

    fun addFood() = _uiState.update { state -> state.copy(foods = state.foods + MealFood(id = nextFoodId++)) }

    private fun updateFood(id: Int, change: (MealFood) -> MealFood) =
        _uiState.update { state -> state.copy(foods = state.foods.map { if (it.id == id) change(it) else it }) }

    /**
     * Keeps the meal in the diary and for the learning that comes later, and hands the carbs to [open], which opens the
     * bolus calculator. Does nothing while [MealPhotoUiState.canConfirm] is false.
     */
    fun confirm(open: (carbs: Int, notes: String) -> Unit) {
        val state = _uiState.value
        val estimate = estimate ?: return
        if (!state.canConfirm) return
        val record = MealRecord(dateUtil.now(), state.note.trim(), estimate, state.foods, state.totalCarbs)
        viewModelScope.launch {
            // The meal goes on without its record: only the learning misses it.
            if (!withContext(aapsIoDispatcher) { recordStore.append(record.toJsonLine()) })
                aapsLogger.error(LTag.UI, "Meal photo: the meal could not be recorded")
            if (!diary.add(diaryMeal(record), withContext(aapsIoDispatcher) { photoShare.photo() }))
                aapsLogger.error(LTag.UI, "Meal photo: the meal could not be added to the diary")
            photoShare.deletePhoto()
            open(state.totalCarbs, notesFor(state.foods))
        }
    }

    private fun diaryMeal(record: MealRecord): DiaryMeal {
        val foods = record.confirmed.map { DiaryFood(it.name.trim(), it.portionGrams, it.carbs) }
        return DiaryMeal(
            timestamp = record.timestamp,
            dish = foods.map { it.name }.filter { it.isNotEmpty() }.joinToString(", "),
            note = record.note,
            carbs = record.confirmedCarbs,
            foods = foods
        )
    }

    /**
     * The food names for the notes of the treatment. They become a part of a navigation route, where
     * a `&` or a `%` would cut them, so only letters, digits and spaces are kept.
     */
    private fun notesFor(foods: List<MealFood>): String =
        foods.map { food -> food.name.filter { it.isLetterOrDigit() || it == ' ' }.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
            .take(MAX_NOTES_LENGTH)

    /** See `WikiSearchRepository.appLanguage`: only iOS and desktop keep the language in the registry. */
    private fun appLanguage(): String = TextRefValueRegistry.locale ?: Locale.current.toLanguageTag()

    private companion object {

        const val KEY_MEAL_CODE = "mealCode"
        const val KEY_NOTE = "note"
        const val MIN_MEAL_CODE = 100_000
        const val MAX_MEAL_CODE = 1_000_000
        const val MAX_NOTE_LENGTH = 500
        const val MAX_NOTES_LENGTH = 100
    }

    /** See the factory of [app.aaps.ui.compose.wizardDialog.WizardDialogViewModel]. */
    @ContributesIntoMap(AppScope::class, binding = binding<ViewModelAssistedFactory>())
    @ViewModelAssistedFactoryKey(MealPhotoViewModel::class)
    @AssistedFactory
    fun interface Factory : ViewModelAssistedFactory {

        override fun create(extras: CreationExtras): MealPhotoViewModel = create(extras.createSavedStateHandle())

        fun create(@Assisted savedStateHandle: SavedStateHandle): MealPhotoViewModel
    }
}

/** [ASKED]: the Claude app was opened, and the answer is not pasted yet. */
enum class MealPhotoStep { CAMERA, NOTE, ASKED, RESULT }

/**
 * One line of the meal, as the user sees and corrects it.
 *
 * @param estimatedIndex the place of the food in the answer of the AI, or null for one the user added
 * @param estimated what the AI said about it, which a change of the portion is scaled from
 */
@Immutable
data class MealFood(
    val id: Int,
    val estimatedIndex: Int? = null,
    val name: String = "",
    val portionGrams: Double = 0.0,
    val carbs: Double = 0.0,
    val carbsLow: Double = 0.0,
    val carbsHigh: Double = 0.0,
    val estimated: EstimatedFood? = null
)

@Immutable
data class MealPhotoUiState(
    val step: MealPhotoStep = MealPhotoStep.CAMERA,
    val note: String = "",
    val foods: List<MealFood> = emptyList(),
    val question: String = "",
    val error: MealEstimateError? = null,
    /** The largest amount the safety settings allow. 0 until it is read, and nothing can be confirmed then. */
    val maxCarbs: Int = 0
) {

    val totalCarbs: Int get() = foods.sumOf { it.carbs }.roundToInt()
    val totalLow: Int get() = foods.sumOf { it.carbsLow }.roundToInt()
    val totalHigh: Int get() = foods.sumOf { it.carbsHigh }.roundToInt()

    /**
     * More than the calculator would take. It is not cut to the maximum here: the user would then
     * confirm an amount that is not what they eat.
     */
    val isOverMax: Boolean get() = maxCarbs in 1..<totalCarbs
    val canConfirm: Boolean get() = step == MealPhotoStep.RESULT && totalCarbs in 1..maxCarbs
}

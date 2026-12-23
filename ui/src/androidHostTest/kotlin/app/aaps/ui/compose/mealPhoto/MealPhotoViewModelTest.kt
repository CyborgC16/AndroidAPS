package app.aaps.ui.compose.mealPhoto

import androidx.lifecycle.SavedStateHandle
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.ui.compose.mealDiary.FakeMealDiaryStore
import app.aaps.ui.compose.mealDiary.MealDiary
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.whenever
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
internal class MealPhotoViewModelTest {

    @Mock private lateinit var constraintChecker: ConstraintsChecker
    @Mock private lateinit var maxCarbs: Constraint<Int>
    @Mock private lateinit var dateUtil: DateUtil
    @Mock private lateinit var aapsLogger: AAPSLogger
    @Mock private lateinit var persistenceLayer: PersistenceLayer

    private val share = FakeShare()
    private val records = mutableListOf<String>()
    private var recordWorks = true
    private val recordStore = object : MealRecordStore {
        override fun append(line: String): Boolean {
            if (recordWorks) records += line
            return recordWorks
        }
    }
    private val diaryStore = FakeMealDiaryStore()
    private val savedState = SavedStateHandle()

    private class FakeShare : MealPhotoShare {

        var installed = true
        var copied: String? = null
        var request = ""
        var photo: ByteArray? = byteArrayOf(1, 2, 3)

        /** The code in the last request. */
        val mealCode get() = request.substringAfter("{\"meal\": \"").substringBefore('"')

        override fun savePhoto(jpeg: ByteArray): Boolean = true
        override fun photo(): ByteArray? = photo
        override fun deletePhoto() {
            photo = null
        }

        override fun openClaude(request: String): Boolean {
            if (installed) this.request = request
            return installed
        }

        override fun copiedText(): String? = copied
    }

    @BeforeEach
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        Dispatchers.setMain(UnconfinedTestDispatcher())
        whenever(constraintChecker.getMaxCarbsAllowed()).thenReturn(maxCarbs)
        whenever(maxCarbs.value()).thenReturn(100)
        whenever(dateUtil.now()).thenReturn(1_000L)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun createSut() = MealPhotoViewModel(savedState, share, recordStore, MealDiary(diaryStore, persistenceLayer, dateUtil, aapsLogger), constraintChecker, dateUtil, aapsLogger)

    private fun answer(code: String = share.mealCode) =
        """{"meal": "$code", "foods": [
            {"name": "Pasta & sugo", "portion_g": 200, "carbs_g": 60, "carbs_low_g": 50, "carbs_high_g": 70},
            {"name": "Pane", "portion_g": 40, "carbs_g": 20, "carbs_low_g": 18, "carbs_high_g": 22}], "question": ""}"""

    private fun sutWithResult(): MealPhotoViewModel = createSut().also {
        it.askClaude()
        share.copied = answer()
        it.pasteAnswer()
    }

    /** Waits for the hand-over, which comes after a write on another thread. Null when it does not come. */
    private fun MealPhotoViewModel.confirmed(): Pair<Int, String>? {
        val done = CountDownLatch(1)
        var result: Pair<Int, String>? = null
        confirm { carbs, notes ->
            result = carbs to notes
            done.countDown()
        }
        done.await(if (uiState.value.canConfirm) 5_000 else 200, TimeUnit.MILLISECONDS)
        return result
    }

    @Test
    fun `a pasted answer is shown and nothing is handed over by itself`() {
        val state = sutWithResult().uiState.value

        assertThat(state.step).isEqualTo(MealPhotoStep.RESULT)
        assertThat(state.totalCarbs).isEqualTo(80)
        assertThat(state.totalLow).isEqualTo(68)
        assertThat(state.totalHigh).isEqualTo(92)
        assertThat(records).isEmpty()
    }

    @Test
    fun `without the Claude app the photo stays and an error is shown`() {
        share.installed = false
        val sut = createSut()

        sut.askClaude()

        assertThat(sut.uiState.value.error).isEqualTo(MealEstimateError.NO_APP)
        assertThat(sut.uiState.value.step).isNotEqualTo(MealPhotoStep.ASKED)
    }

    @Test
    fun `the answer before does not fit after asking again`() {
        val sut = sutWithResult()

        sut.askClaude()
        sut.pasteAnswer()

        assertThat(sut.uiState.value.error).isEqualTo(MealEstimateError.OTHER_MEAL)
        assertThat(sut.uiState.value.canConfirm).isFalse()
    }

    @Test
    fun `the answer still fits when the system closed the app meanwhile`() {
        createSut().askClaude()
        share.copied = answer()

        val restored = createSut()
        assertThat(restored.uiState.value.step).isEqualTo(MealPhotoStep.ASKED)
        restored.pasteAnswer()

        assertThat(restored.uiState.value.totalCarbs).isEqualTo(80)
    }

    @Test
    fun `half the portion has half the carbs, also after passing zero`() {
        val sut = sutWithResult()
        val pasta = sut.uiState.value.foods.first()

        sut.updatePortion(pasta.id, 0.0)
        sut.updatePortion(pasta.id, 100.0)

        val changed = sut.uiState.value.foods.first()
        assertThat(changed.carbs).isEqualTo(30.0)
        assertThat(changed.carbsLow).isEqualTo(25.0)
        assertThat(changed.carbsHigh).isEqualTo(35.0)
    }

    @Test
    fun `corrected carbs have no range`() {
        val sut = sutWithResult()

        sut.updateCarbs(sut.uiState.value.foods.first().id, 45.0)

        assertThat(sut.uiState.value.totalCarbs).isEqualTo(65)
        assertThat(sut.uiState.value.totalLow).isEqualTo(63)
    }

    @Test
    fun `more than the maximum is not handed over and not cut`() {
        whenever(maxCarbs.value()).thenReturn(48)
        val sut = sutWithResult()

        assertThat(sut.uiState.value.isOverMax).isTrue()
        assertThat(sut.uiState.value.totalCarbs).isEqualTo(80)
        assertThat(sut.confirmed()).isNull()
        assertThat(records).isEmpty()
    }

    @Test
    fun `confirm hands over the corrected carbs with safe notes and records the meal`() {
        val sut = sutWithResult()
        sut.removeFood(sut.uiState.value.foods.last().id)

        assertThat(sut.confirmed()).isEqualTo(60 to "Pasta  sugo")

        assertThat(records).hasSize(1)
        assertThat(records.single()).doesNotContain("\n")
        assertThat(records.single()).contains("\"confirmedCarbs\":60")
        assertThat(records.single()).contains("\"Pane\"")
    }

    @Test
    fun `the meal goes on when it cannot be recorded`() {
        recordWorks = false
        diaryStore.works = false

        assertThat(sutWithResult().confirmed()?.first).isEqualTo(80)
    }

    @Test
    fun `confirm adds the meal as corrected to the diary, with the photo`() {
        val sut = sutWithResult()
        sut.updateCarbs(sut.uiState.value.foods.last().id, 15.0)

        sut.confirmed()

        val text = diaryStore.texts.getValue(1_000L)
        assertThat(text).contains("\"dish\":\"Pasta & sugo, Pane\"")
        assertThat(text).contains("\"carbs\":75")
        assertThat(diaryStore.photos.getValue(1_000L)).isEqualTo(byteArrayOf(1, 2, 3))
        assertThat(share.photo).isNull()
    }
}

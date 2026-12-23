package app.aaps.ui.compose.mealDiary

import app.aaps.core.data.model.CA
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.utils.DateUtil
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

internal class MealDiaryTest {

    private val store = FakeMealDiaryStore()
    private val persistenceLayer: PersistenceLayer = mock()
    private val dateUtil: DateUtil = mock()
    private val aapsLogger: AAPSLogger = mock()
    private val sut = MealDiary(store, persistenceLayer, dateUtil, aapsLogger)

    private val mealTime = T.days(1000).msecs()
    private val pasta = DiaryMeal(mealTime, "Pasta, \"pesto\"", "80 g dry", 62, listOf(DiaryFood("Pasta", 210.0, 62.0)))
    private var readings = listOf(gv(0, 110.0), gv(60, 180.0), gv(120, 65.0), gv(240, 120.0))

    private fun gv(minutes: Long, mgdl: Double) = GV(
        timestamp = mealTime + T.mins(minutes).msecs(), raw = null, value = mgdl, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.UNKNOWN
    )

    @BeforeEach
    fun setUp() = runTest {
        whenever(dateUtil.now()).thenReturn(mealTime + T.hours(5).msecs())
        whenever(persistenceLayer.getBgReadingsDataFromTimeToTime(any(), any(), any())).thenAnswer { call ->
            readings.filter { it.timestamp in (call.arguments[0] as Long)..(call.arguments[1] as Long) }
        }
        whenever(persistenceLayer.getCarbsFromTimeToTimeExpanded(any(), any(), any()))
            .thenReturn(listOf(CA(timestamp = mealTime, duration = 0, amount = 60.0), CA(timestamp = mealTime + 1, duration = 0, amount = 12.0)))
    }

    @Test
    fun `a meal comes back as it was added, with its curve`() = runTest {
        sut.add(pasta, byteArrayOf(1))

        val meal = sut.meals().single()

        assertThat(meal.copy(course = null)).isEqualTo(pasta)
        assertThat(meal.course!!.readings.map { it.mgdl }).containsExactly(110.0, 180.0, 65.0, 120.0).inOrder()
        assertThat(meal.course.carbsEntered).isEqualTo(72)
        assertThat(store.photos).containsKey(mealTime)
    }

    @Test
    fun `the last meal is first`() = runTest {
        sut.add(pasta, null)
        sut.add(pasta.copy(timestamp = mealTime + 1), null)

        assertThat(sut.meals().map { it.timestamp }).containsExactly(mealTime + 1, mealTime).inOrder()
    }

    @Test
    fun `readings that come late are still taken`() = runTest {
        sut.add(pasta, null)
        sut.meals()

        readings = readings + gv(230, 125.0)

        assertThat(sut.meals().single().course!!.readings).hasSize(5)
    }

    @Test
    fun `the curve stays when the database has forgotten it`() = runTest {
        sut.add(pasta, null)
        whenever(dateUtil.now()).thenReturn(mealTime + T.days(2).msecs())
        val before = sut.meals()

        readings = emptyList()

        assertThat(sut.meals()).isEqualTo(before)
        assertThat(sut.meals().single().course!!.readings).hasSize(4)
    }

    @Test
    fun `a new name keeps the rest of the meal`() = runTest {
        sut.add(pasta, null)

        assertThat(sut.rename(mealTime, " Trofie ")).isTrue()

        assertThat(sut.meals().single().copy(course = null)).isEqualTo(pasta.copy(dish = "Trofie"))
    }

    @Test
    fun `a removed meal is not written again`() = runTest {
        sut.add(pasta, byteArrayOf(1))
        sut.delete(mealTime)

        assertThat(sut.rename(mealTime, "Trofie")).isFalse()
        assertThat(store.texts).isEmpty()
        assertThat(store.photos).isEmpty()
    }

    @Test
    fun `a damaged meal costs only itself and is not removed`() = runTest {
        sut.add(pasta, null)
        store.texts[1] = "{\"v\":1,\"timest"
        store.texts[2] = "{\"v\":1,\"timestamp\":\"x\"}"

        assertThat(sut.meals()).hasSize(1)
        assertThat(store.texts).hasSize(3)
    }

    @Test
    fun `the summary takes the meal and what comes after it`() = runTest {
        readings = listOf(gv(-30, 250.0), gv(-5, 112.0)) + readings.drop(1)
        sut.add(pasta, null)

        val summary = sut.meals().single().summary()!!

        assertThat(summary.before!!.mgdl).isEqualTo(112.0)
        assertThat(summary.highest!!.mgdl).isEqualTo(180.0)
        assertThat(summary.lowest!!.mgdl).isEqualTo(65.0)
        assertThat(summary.after!!.mgdl).isEqualTo(120.0)
    }

    @Test
    fun `a value is missing in the summary when nothing was measured near it`() = runTest {
        readings = listOf(gv(60, 180.0))
        sut.add(pasta, null)

        val summary = sut.meals().single().summary()!!

        assertThat(summary.before).isNull()
        assertThat(summary.after).isNull()
        assertThat(pasta.summary()).isNull()
    }

    @Test
    fun `the curve is cut where readings are missing`() {
        val lines = unbroken(listOf(0L, 5L, 10L, 40L, 45L).map { BgReading(T.mins(it).msecs(), 100.0) })

        assertThat(lines.map { it.size }).containsExactly(3, 2).inOrder()
    }

    @Test
    fun `the same dish is found in spite of case and spaces`() {
        val state = MealDiaryUiState(
            meals = listOf(pasta.copy(timestamp = 3, dish = "Pizza"), pasta.copy(timestamp = 2, dish = "pasta  al pesto"), pasta.copy(timestamp = 1, dish = "Pasta al pesto "), pasta.copy(timestamp = 0, dish = "")),
            openIds = listOf(1),
            range = 70.0..180.0
        )

        assertThat(state.otherTimes.map { it.timestamp }).containsExactly(2L)
        assertThat(state.dishes).containsExactly("Pizza", "pasta  al pesto").inOrder()
        assertThat(state.copy(openIds = listOf(0)).otherTimes).isEmpty()
        assertThat(state.copy(query = "PIZ").found.map { it.timestamp }).containsExactly(3L)
    }
}

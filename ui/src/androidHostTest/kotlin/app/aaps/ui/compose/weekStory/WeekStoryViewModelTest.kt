package app.aaps.ui.compose.weekStory

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.time.SystemTimeZone
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.interfaces.Preferences
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
internal class WeekStoryViewModelTest {

    private val persistenceLayer: PersistenceLayer = mock()
    private val preferences: Preferences = mock()
    private val dateUtil: DateUtil = mock()
    private val aapsLogger: AAPSLogger = mock()
    private val seen = MutableStateFlow(0L)

    private val sunday = time("2026-12-13T09:00")

    private fun time(text: String): Long = LocalDateTime.parse(text).toInstant(SystemTimeZone.current()).toEpochMilliseconds()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        whenever(preferences.observe(LongNonKey.WeekStorySeen)).thenReturn(seen)
        whenever(preferences.get(LongNonKey.WeekStorySeen)).thenAnswer { seen.value }
        whenever(preferences.put(any<LongNonKey>(), any<Long>())).thenAnswer { seen.value = it.getArgument(1); Unit }
        whenever(dateUtil.now()).thenReturn(sunday)
        givenReadings { from, to -> (from until to step T.mins(5).msecs()).map(::reading) }
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun reading(timestamp: Long) =
        GV(timestamp = timestamp, raw = 120.0, value = 120.0, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.UNKNOWN)

    private fun givenReadings(readings: (Long, Long) -> List<GV>) = runBlocking<Unit> {
        whenever(persistenceLayer.getBgReadingsDataFromTimeToTime(any(), any(), any()))
            .thenAnswer { readings(it.getArgument(0), it.getArgument(1)) }
    }

    private fun viewModel() = WeekStoryViewModel(persistenceLayer, preferences, dateUtil, aapsLogger)

    private fun WeekStoryViewModel.loaded(): WeekStoryUiState = runBlocking { withTimeout(10_000) { uiState.first { !it.loading } } }

    @Test
    fun `the story is announced on Sunday until it is closed`() {
        val sut = viewModel()
        sut.checkAnnouncement()
        assertThat(sut.loaded().announced).isTrue()

        sut.markSeen()

        assertThat(sut.uiState.value.announced).isFalse()
        sut.checkAnnouncement()
        assertThat(sut.uiState.value.announced).isFalse()
    }

    @Test
    fun `opening the story on its screen removes the card of the overview`() {
        val overview = viewModel()
        overview.checkAnnouncement()
        assertThat(overview.loaded().announced).isTrue()

        val screen = viewModel()
        screen.open()

        assertThat(screen.loaded().story).isNotNull()
        assertThat(overview.uiState.value.announced).isFalse()
    }

    @Test
    fun `the next week is announced again`() {
        viewModel().markSeen()
        whenever(dateUtil.now()).thenReturn(time("2026-12-20T09:00"))

        val sut = viewModel()
        sut.checkAnnouncement()

        assertThat(sut.loaded().announced).isTrue()
    }

    @Test
    fun `on other days nothing is read for the card`() {
        whenever(dateUtil.now()).thenReturn(time("2026-12-16T09:00"))

        val sut = viewModel()
        sut.checkAnnouncement()

        assertThat(sut.uiState.value.announced).isFalse()
        verifyBlocking(persistenceLayer, never()) { getBgReadingsDataFromTimeToTime(any(), any(), any()) }
    }

    @Test
    fun `a week without enough readings is not announced`() {
        givenReadings { _, _ -> emptyList() }

        val sut = viewModel()
        sut.checkAnnouncement()

        assertThat(sut.loaded().announced).isFalse()
    }

    @Test
    fun `a database error shows no story instead of a crash`() {
        givenReadings { _, _ -> error("database") }

        val sut = viewModel()
        sut.open()

        assertThat(sut.loaded().story).isNull()
    }
}

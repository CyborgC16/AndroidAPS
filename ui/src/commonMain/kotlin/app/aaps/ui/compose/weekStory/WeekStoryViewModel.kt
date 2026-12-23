package app.aaps.ui.compose.weekStory

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaps.core.data.time.SystemTimeZone
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.concurrent.aapsIoDispatcher
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.interfaces.Preferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * The kitten's story of the last week, and the card on the overview that announces it on Sunday.
 *
 * It only reads glucose values from the database of this phone. Nothing is sent anywhere.
 */
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
@ViewModelKey
@Stable
@Inject
class WeekStoryViewModel(
    private val persistenceLayer: PersistenceLayer,
    private val preferences: Preferences,
    private val dateUtil: DateUtil,
    private val aapsLogger: AAPSLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeekStoryUiState())
    internal val uiState: StateFlow<WeekStoryUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        // The story is opened on its own screen, with its own view model, and the card must go away then too
        preferences.observe(LongNonKey.WeekStorySeen)
            .onEach { _uiState.update { it.copy(announced = it.announced && !isSeen(it.week)) } }
            .launchIn(viewModelScope)
    }

    /** Shows the card when there is a new story. Reads the database only on the days of the story. */
    fun checkAnnouncement() {
        val now = dateUtil.now()
        val zone = SystemTimeZone.current()
        if (isStoryDay(now, zone) && !isSeen(lastStoryWeek(now, zone))) load(announce = true)
        else _uiState.update { it.copy(announced = false) }
    }

    /** The story is on the screen, so the card is not needed any more. */
    fun open() {
        load(announce = false)
        markSeen()
    }

    /** The user closed the card, or read the story. */
    fun markSeen() {
        preferences.put(LongNonKey.WeekStorySeen, lastStoryWeek(dateUtil.now(), SystemTimeZone.current()).to)
        _uiState.update { it.copy(announced = false) }
    }

    private fun load(announce: Boolean) {
        val zone = SystemTimeZone.current()
        val week = lastStoryWeek(dateUtil.now(), zone)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val story = withContext(aapsIoDispatcher) {
                try {
                    weekStory(persistenceLayer.getBgReadingsDataFromTimeToTime(weekBefore(week, zone).from, week.to, true), week, zone)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    aapsLogger.error(LTag.UI, "The story of the week could not be read", exception)
                    null
                }
            }
            _uiState.update { WeekStoryUiState(loading = false, week = week, story = story, announced = announce && story != null && !isSeen(week)) }
        }
    }

    /** Not an exact match: after a change of the time zone the same week ends some hours earlier or later. */
    private fun isSeen(week: StoryWeek?): Boolean =
        week != null && abs(preferences.get(LongNonKey.WeekStorySeen) - week.to) <= T.days(1).msecs()
}

/**
 * @property story Null while [loading], and when the week has too few readings
 * @property announced The overview shows the card
 */
@Immutable
internal data class WeekStoryUiState(
    val loading: Boolean = true,
    val week: StoryWeek? = null,
    val story: WeekStory? = null,
    val announced: Boolean = false
)

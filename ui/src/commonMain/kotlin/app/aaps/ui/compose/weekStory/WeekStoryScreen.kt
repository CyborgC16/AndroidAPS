package app.aaps.ui.compose.weekStory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.time.T
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.AapsTopAppBar
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.LocalDateUtil
import app.aaps.core.ui.compose.LocalProfileUtil
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import app.aaps.ui.compose.overview.KoalaMood
import app.aaps.ui.compose.overview.KoalaPortrait
import app.aaps.ui.compose.overview.KoalaScene
import app.aaps.ui.compose.overview.SCENE_RATIO
import app.aaps.ui.compose.overview.rememberSceneClock
import kotlin.math.roundToInt

/** The koala tells how the last week went: the time in range, and the moments that went well. */
@Composable
fun WeekStoryScreen(viewModel: WeekStoryViewModel, onNavigateBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.open() }
    WeekStoryContent(state = state, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeekStoryContent(state: WeekStoryUiState, onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = {
            AapsTopAppBar(
                title = { Text(stringResource(UiStrings.week_story_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreUiStrings.back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(AapsSpacing.large),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AapsSpacing.medium)
        ) {
            val story = state.story
            when {
                // Reading one week takes a moment only, so there is nothing to show meanwhile
                state.loading -> Unit
                story == null -> KoalaSays(text = stringResource(UiStrings.week_story_not_enough), mood = KoalaMood.ASLEEP)
                else          -> Story(story)
            }
        }
    }
}

@Composable
private fun Story(story: WeekStory) {
    WeekCard(story)
    KoalaSays(
        text = stringResource(
            when (story.tone) {
                WeekTone.CALM  -> UiStrings.week_story_calm
                WeekTone.MIXED -> UiStrings.week_story_mixed
                WeekTone.HARD  -> UiStrings.week_story_hard
            }
        ),
        mood = KoalaMood.IN_RANGE
    )
    Text(
        text = stringResource(UiStrings.week_story_moments),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier
            .padding(start = AapsSpacing.medium, top = AapsSpacing.medium)
            .semantics { heading() }
    )
    if (story.moments.isEmpty()) Text(
        text = stringResource(UiStrings.week_story_no_moments),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(horizontal = AapsSpacing.medium)
    )
    story.moments.forEach { Moment(it) }
    val profileUtil = LocalProfileUtil.current
    Text(
        text = stringResource(
            UiStrings.week_story_note,
            stringResource(
                UiStrings.week_story_range,
                profileUtil.fromMgdlToStringInUnits(Constants.STATS_RANGE_LOW_MMOL * Constants.MMOLL_TO_MGDL),
                profileUtil.fromMgdlToStringInUnits(Constants.STATS_RANGE_HIGH_MMOL * Constants.MMOLL_TO_MGDL),
                stringResource(if (profileUtil.units == GlucoseUnit.MMOL) CoreUiStrings.mmol else CoreUiStrings.mgdl)
            )
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(AapsSpacing.medium)
    )
}

/** The time in range of the week, on a hill made of its glucose values. */
@Composable
private fun WeekCard(story: WeekStory) {
    val colors = OverviewFills.bgInRange
    val dateUtil = LocalDateUtil.current
    val clock = rememberSceneClock(running = true)
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.container, contentColor = colors.content, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
            Column(modifier = Modifier.padding(start = AapsSpacing.extraLarge, end = AapsSpacing.extraLarge, top = AapsSpacing.extraLarge)) {
                Text(
                    text = stringResource(UiStrings.week_story_dates, dateUtil.dateStringShort(story.week.from), dateUtil.dateStringShort(story.week.lastDay)),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(text = percent(story.shares.inRange), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraBold)
                Text(text = stringResource(UiStrings.week_story_time_in_range), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(UiStrings.week_story_below_above, percent(story.shares.below), percent(story.shares.above)),
                    style = MaterialTheme.typography.bodyMedium
                )
                story.previousInRange?.let {
                    Text(text = stringResource(UiStrings.week_story_previous, percent(it)), style = MaterialTheme.typography.bodyMedium)
                }
                if (story.measured < NEARLY_ALL) Text(
                    text = stringResource(UiStrings.week_story_measured, percent(story.measured)),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            KoalaScene(
                curve = story.curve,
                mood = KoalaMood.IN_RANGE,
                colors = colors,
                seconds = { clock.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(SCENE_RATIO)
            )
        }
    }
}

@Composable
private fun KoalaSays(text: String, mood: KoalaMood) {
    val clock = rememberSceneClock(running = mood != KoalaMood.ASLEEP)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
        KoalaPortrait(mood = mood, seconds = { clock.value }, modifier = Modifier.size(AapsSpacing.koalaPortraitSize))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
            Text(text = text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(AapsSpacing.extraLarge))
        }
    }
}

@Composable
private fun Moment(moment: WeekMoment) {
    val dateUtil = LocalDateUtil.current
    when (moment) {
        is WeekMoment.BestDay         -> MomentRow(
            icon = Icons.Default.Star,
            colors = OverviewFills.cob,
            title = stringResource(UiStrings.week_story_best_day),
            text = stringResource(UiStrings.week_story_day_in_range, dateUtil.dayNameString(moment.day, FULL_DAY), percent(moment.inRange))
        )

        is WeekMoment.CalmNights      -> MomentRow(
            icon = Icons.Default.Bedtime,
            colors = OverviewFills.sensitivity,
            title = stringResource(UiStrings.week_story_nights),
            text = stringResource(UiStrings.week_story_nights_detail, moment.nights, moment.measured)
        )

        is WeekMoment.LongestInRange  -> MomentRow(
            icon = Icons.Default.Pets,
            colors = OverviewFills.bgInRange,
            title = stringResource(UiStrings.week_story_longest),
            text = stringResource(
                UiStrings.week_story_longest_detail,
                stringResource(CoreUiStrings.format_hours_only, T.msecs(moment.end - moment.start).hours().toInt()),
                stringResource(UiStrings.week_story_day_and_time, dateUtil.dayNameString(moment.start), dateUtil.timeString(moment.start)),
                stringResource(UiStrings.week_story_day_and_time, dateUtil.dayNameString(moment.end), dateUtil.timeString(moment.end))
            )
        )

        is WeekMoment.BestPartOfDay   -> MomentRow(
            icon = Icons.Default.WbSunny,
            colors = OverviewFills.bgHigh,
            title = stringResource(UiStrings.week_story_part),
            text = stringResource(UiStrings.week_story_day_in_range, stringResource(moment.part.label()), percent(moment.inRange))
        )

        is WeekMoment.DaysWithoutLows -> MomentRow(
            icon = Icons.Default.Favorite,
            colors = OverviewFills.iob,
            title = stringResource(UiStrings.week_story_no_lows),
            text = stringResource(UiStrings.week_story_no_lows_detail, moment.days, moment.measured)
        )
    }
}

@Composable
private fun MomentRow(icon: ImageVector, colors: FilledColors, title: String, text: String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AapsSpacing.large),
            modifier = Modifier
                .semantics(mergeDescendants = true) {}
                .padding(AapsSpacing.large)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = colors.container, contentColor = colors.content) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(AapsSpacing.iconBoxSize)) {
                    Icon(imageVector = icon, contentDescription = null)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun DayPart.label(): TextRef = when (this) {
    DayPart.MORNING   -> UiStrings.week_story_morning
    DayPart.AFTERNOON -> UiStrings.week_story_afternoon
    DayPart.EVENING   -> UiStrings.week_story_evening
}

@Composable
private fun percent(share: Double): String = stringResource(CoreUiStrings.units_format_percent_value, percentNumber(share))

/** Never 0 for a little, and never 100 when something is missing: a short low must not vanish by rounding. */
internal fun percentNumber(share: Double): String {
    val rounded = (share * 100).roundToInt()
    return when {
        rounded == 0 && share > 0.0   -> LESS_THAN_ONE
        rounded == 100 && share < 1.0 -> "99"
        else                          -> rounded.toString()
    }
}

private const val LESS_THAN_ONE = "<1"

/** Pattern of `DateUtil.dayNameString` for the whole name of the day. */
private const val FULL_DAY = "EEEE"

/** From this part of the week with readings on, the few missing ones are not worth a line. */
private const val NEARLY_ALL = 0.9

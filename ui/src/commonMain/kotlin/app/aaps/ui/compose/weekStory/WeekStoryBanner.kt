package app.aaps.ui.compose.weekStory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaps.core.data.time.T
import app.aaps.core.objects.extensions.tickerFlow
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import app.aaps.ui.compose.overview.KoalaMood
import app.aaps.ui.compose.overview.KoalaPortrait
import app.aaps.ui.compose.overview.rememberSceneClock

/** The card on the overview that says that the story of the week is ready. It is there on Sunday and Monday, until opened or closed. */
@Composable
fun WeekStoryBanner(viewModel: WeekStoryViewModel, onOpen: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Again from time to time, for a phone that shows the overview when Sunday begins
            tickerFlow(CHECK_EVERY).collect { viewModel.checkAnnouncement() }
        }
    }
    AnimatedVisibility(
        visible = state.announced,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        WeekStoryBannerContent(onOpen = onOpen, onClose = viewModel::markSeen)
    }
}

@Composable
internal fun WeekStoryBannerContent(onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = OverviewFills.iob
    val clock = rememberSceneClock(running = true)
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.container,
        contentColor = colors.content,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AapsSpacing.medium, vertical = AapsSpacing.small)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium),
            modifier = Modifier.padding(start = AapsSpacing.large, top = AapsSpacing.medium, bottom = AapsSpacing.medium)
        ) {
            KoalaPortrait(mood = KoalaMood.IN_RANGE, seconds = { clock.value }, modifier = Modifier.size(AapsSpacing.koalaPortraitSize))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(UiStrings.week_story_ready), style = MaterialTheme.typography.titleMedium)
                Text(text = stringResource(UiStrings.week_story_ready_desc), style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(CoreUiStrings.close))
            }
        }
    }
}

private val CHECK_EVERY = T.mins(10).msecs()

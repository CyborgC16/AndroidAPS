package app.aaps.ui.compose.overview

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MarqueeDefaults
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.navigation.icon
import app.aaps.core.ui.compose.stringResource
import app.aaps.core.ui.compose.stringResourceOrNull
import app.aaps.ui.compose.overview.chips.CobUiState
import app.aaps.ui.compose.overview.chips.IobUiState
import app.aaps.ui.compose.overview.chips.SensitivityUiState
import app.aaps.ui.compose.overview.chips.selectIsfArrow
import app.aaps.ui.compose.overview.chips.selectIsfArrowLabel
import app.aaps.ui.compose.overview.chips.selectSensIcon

/** IOB, COB and sensitivity on the phone overview, as three filled tiles in one row. */
@Composable
internal fun ValueTiles(
    iobUiState: IobUiState,
    cobUiState: CobUiState,
    sensitivityUiState: SensitivityUiState,
    onIobClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium),
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        val tile = Modifier
            .weight(1f)
            .fillMaxHeight()
        ValueTile(
            label = stringResource(CoreUiStrings.iob),
            value = iobUiState.text,
            colors = OverviewFills.iob,
            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onIobClick() },
            modifier = tile
        )
        ValueTile(
            label = stringResource(CoreUiStrings.cob),
            value = cobUiState.text,
            colors = OverviewFills.cob,
            carbsRequired = cobUiState.carbsReq > 0,
            modifier = tile
        )
        SensitivityDialogHost(state = sensitivityUiState) { showDetails ->
            SensitivityTile(state = sensitivityUiState, onClick = showDetails, modifier = tile)
        }
    }
}

/**
 * One tile. With [carbsRequired] a blinking carbs icon shows beside the label and the value scrolls without
 * end, so the required amount at its end can always be read, as in `CobChip`.
 */
@Composable
private fun ValueTile(
    label: String,
    value: String,
    colors: FilledColors,
    modifier: Modifier = Modifier,
    carbsRequired: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    TileSurface(colors = colors, onClick = onClick, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TileLabel(text = label, modifier = Modifier.weight(1f))
            if (carbsRequired) BlinkingIcon(ElementType.COB.icon())
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.basicMarquee(iterations = if (carbsRequired) Int.MAX_VALUE else MarqueeDefaults.Iterations)
        )
    }
}

/** Sensitivity in percent, and below it how the ISF changed. The icon has an X while autosens is off. */
@Composable
private fun SensitivityTile(
    state: SensitivityUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val autosensOff = stringResource(CoreUiStrings.autosens_state_off)
    TileSurface(
        colors = OverviewFills.sensitivity,
        onClick = onClick,
        modifier = if (state.isEnabled) modifier else modifier.semantics { stateDescription = autosensOff }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TileLabel(text = stringResource(CoreUiStrings.sensitivity), modifier = Modifier.weight(1f))
            Icon(
                imageVector = selectSensIcon(ratio = state.ratio, isEnabled = state.isEnabled),
                // The label beside it names the tile, and "off" is said as the state
                contentDescription = null,
                modifier = Modifier.size(AapsSpacing.extraLarge)
            )
        }
        if (state.asText.isNotEmpty()) {
            Text(
                text = state.asText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.basicMarquee()
            )
        }
        if (state.isfFrom.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.basicMarquee()) {
                Text(text = state.isfFrom, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Icon(
                    imageVector = selectIsfArrow(state.isfStep),
                    contentDescription = stringResourceOrNull(selectIsfArrowLabel(state.isfStep)),
                    modifier = Modifier.size(AapsSpacing.large)
                )
                Text(text = state.isfTo, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TileSurface(
    colors: FilledColors,
    onClick: (() -> Unit)?,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = AapsSpacing.large, vertical = AapsSpacing.medium)) { content() }
    }
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = colors.container, contentColor = colors.content, modifier = modifier, content = body)
    } else {
        // Not clickable, so it does not merge on its own: without this the label and the value are read apart
        Surface(
            shape = shape, color = colors.container, contentColor = colors.content,
            modifier = modifier.semantics(mergeDescendants = true) {}, content = body
        )
    }
}

@Composable
private fun TileLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun BlinkingIcon(icon: ImageVector) {
    val transition = rememberInfiniteTransition(label = "cobBlink")
    val alpha = transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 800), repeatMode = RepeatMode.Reverse),
        label = "cobAlpha"
    )
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier
            .size(AapsSpacing.extraLarge)
            .graphicsLayer { this.alpha = alpha.value }
    )
}

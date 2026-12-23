package app.aaps.ui.compose.mealPhoto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.AapsTopAppBar
import app.aaps.core.ui.compose.NumberInputRow
import app.aaps.core.ui.compose.clearFocusOnTap
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import kotlin.math.roundToInt

/** What the user can do on the screen. One object, so [MealPhotoContent] can be drawn without a view model. */
internal class MealPhotoActions(
    val onPhoto: (ByteArray) -> Unit = {},
    val onNewPhoto: () -> Unit = {},
    val onNoteChange: (String) -> Unit = {},
    val onAskClaude: () -> Unit = {},
    val onPaste: () -> Unit = {},
    val onNameChange: (Int, String) -> Unit = { _, _ -> },
    val onPortionChange: (Int, Double) -> Unit = { _, _ -> },
    val onCarbsChange: (Int, Double) -> Unit = { _, _ -> },
    val onRemoveFood: (Int) -> Unit = {},
    val onAddFood: () -> Unit = {},
    val onConfirm: () -> Unit = {}
)

/** @param onNavigateToWizard opens the bolus calculator with the confirmed carbs */
@Composable
fun MealPhotoScreen(
    viewModel: MealPhotoViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToWizard: (carbs: Int, notes: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onNavigateToWizard) {
        MealPhotoActions(
            onPhoto = viewModel::onPhoto,
            onNewPhoto = viewModel::newPhoto,
            onNoteChange = { viewModel.updateNote(it) },
            onAskClaude = viewModel::askClaude,
            onPaste = viewModel::pasteAnswer,
            onNameChange = { id, name -> viewModel.updateName(id, name) },
            onPortionChange = { id, grams -> viewModel.updatePortion(id, grams) },
            onCarbsChange = { id, carbs -> viewModel.updateCarbs(id, carbs) },
            onRemoveFood = { viewModel.removeFood(it) },
            onAddFood = { viewModel.addFood() },
            onConfirm = { viewModel.confirm(onNavigateToWizard) }
        )
    }

    MealPhotoContent(state = state, actions = actions, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MealPhotoContent(state: MealPhotoUiState, actions: MealPhotoActions, onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = {
            AapsTopAppBar(
                title = { Text(stringResource(CoreUiStrings.meal_photo)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreUiStrings.back))
                    }
                }
            )
        }
    ) { padding ->
        val focusManager = LocalFocusManager.current
        val area = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.step == MealPhotoStep.CAMERA -> Column(modifier = area) {
                Text(
                    text = stringResource(UiStrings.meal_photo_privacy),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(AapsSpacing.extraLarge)
                )
                MealCamera(
                    onPhoto = actions.onPhoto,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            else                               -> Column(
                modifier = area
                    .clearFocusOnTap(focusManager)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(AapsSpacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(AapsSpacing.large)
            ) {
                if (state.step == MealPhotoStep.RESULT) Foods(state, actions)
                AskAndPaste(state, actions)
            }
        }
    }
}

@Composable
private fun Foods(state: MealPhotoUiState, actions: MealPhotoActions) {
    Text(stringResource(UiStrings.meal_photo_check), style = MaterialTheme.typography.bodyMedium)
    state.foods.forEach { food -> key(food.id) { FoodCard(food, actions) } }
    TextButton(onClick = actions.onAddFood) { Text(stringResource(CoreUiStrings.add_food)) }

    Text(stringResource(UiStrings.meal_photo_total, state.totalCarbs), style = MaterialTheme.typography.headlineSmall)
    if (state.totalLow < state.totalHigh)
        Text(stringResource(UiStrings.meal_photo_total_range, state.totalLow, state.totalHigh), style = MaterialTheme.typography.bodyMedium)
    if (state.isOverMax)
        Text(stringResource(UiStrings.meal_photo_over_max, state.totalCarbs, state.maxCarbs), color = MaterialTheme.colorScheme.error)
    Button(onClick = actions.onConfirm, enabled = state.canConfirm, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(UiStrings.meal_photo_use, state.totalCarbs))
    }
}

@Composable
private fun FoodCard(food: MealFood, actions: MealPhotoActions) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(AapsSpacing.large), verticalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = food.name,
                    onValueChange = { actions.onNameChange(food.id, it) },
                    label = { Text(stringResource(UiStrings.meal_photo_food)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { actions.onRemoveFood(food.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(CoreUiStrings.remove))
                }
            }
            NumberInputRow(
                labelRef = UiStrings.meal_photo_portion,
                value = food.portionGrams.roundToInt().toDouble(),
                onValueChange = { actions.onPortionChange(food.id, it) },
                valueRange = 0.0..MealPhotoAnswer.MAX_PORTION_GRAMS,
                step = 5.0,
                unitLabel = TextRef.Literal("g")
            )
            NumberInputRow(
                labelRef = InterfacesStrings.carbs,
                value = food.carbs.roundToInt().toDouble(),
                onValueChange = { actions.onCarbsChange(food.id, it) },
                valueRange = 0.0..MAX_FOOD_CARBS,
                step = 1.0,
                unitLabel = TextRef.Literal("g")
            )
            if (food.carbsLow < food.carbsHigh)
                Text(
                    text = stringResource(UiStrings.meal_photo_range, food.carbsLow.roundToInt(), food.carbsHigh.roundToInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
        }
    }
}

@Composable
private fun AskAndPaste(state: MealPhotoUiState, actions: MealPhotoActions) {
    val firstTime = state.step == MealPhotoStep.NOTE
    if (firstTime) Text(stringResource(UiStrings.meal_photo_ready), style = MaterialTheme.typography.bodyLarge)
    if (state.step == MealPhotoStep.ASKED) {
        Text(stringResource(UiStrings.meal_photo_steps), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = actions.onPaste, modifier = Modifier.fillMaxWidth()) { Text(stringResource(UiStrings.meal_photo_paste)) }
    }
    state.error?.let { Text(stringResource(it.text()), color = MaterialTheme.colorScheme.error) }
    if (state.question.isNotEmpty()) Text(state.question, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = state.note,
        onValueChange = actions.onNoteChange,
        label = { Text(stringResource(UiStrings.meal_photo_note)) },
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(AapsSpacing.large)) {
        OutlinedButton(onClick = actions.onNewPhoto) { Text(stringResource(UiStrings.meal_photo_new)) }
        if (firstTime) Button(onClick = actions.onAskClaude) { Text(stringResource(UiStrings.meal_photo_open_claude)) }
        else OutlinedButton(onClick = actions.onAskClaude) { Text(stringResource(UiStrings.meal_photo_ask_again)) }
    }
}

private fun MealEstimateError.text(): TextRef = when (this) {
    MealEstimateError.NO_APP     -> UiStrings.meal_photo_error_no_app
    MealEstimateError.NO_ANSWER  -> UiStrings.meal_photo_error_no_answer
    MealEstimateError.OTHER_MEAL -> UiStrings.meal_photo_error_other_meal
    MealEstimateError.NO_FOOD    -> UiStrings.meal_photo_error_no_food
    MealEstimateError.BAD_ANSWER -> UiStrings.meal_photo_error_bad_answer
}

/** The largest amount one carbs entry can have (see [app.aaps.core.data.model.CA]). */
private const val MAX_FOOD_CARBS = 400.0

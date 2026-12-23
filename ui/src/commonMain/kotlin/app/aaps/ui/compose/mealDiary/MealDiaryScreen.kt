package app.aaps.ui.compose.mealDiary

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsCard
import app.aaps.core.ui.compose.AapsSearchField
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.AapsTopAppBar
import app.aaps.core.ui.compose.LocalDateUtil
import app.aaps.core.ui.compose.LocalProfileUtil
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.dialogs.OkCancelDialog
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import kotlin.math.roundToInt

/** What the user can do on the screen. One object, so [MealDiaryContent] can be drawn without a view model. */
internal class MealDiaryActions(
    val onSearch: (String) -> Unit = {},
    val onOpen: (Long) -> Unit = {},
    val onRename: (Long, String) -> Unit = { _, _ -> },
    val onDelete: (Long) -> Unit = {},
    val onBack: () -> Unit = {},
    val loadPhoto: suspend (id: Long, edge: Int) -> ImageBitmap? = { _, _ -> null }
)

/** The meals of the past with photo, carbs and what BG did after them. It only shows; nothing here gives insulin or enters carbs. */
@Composable
fun MealDiaryScreen(viewModel: MealDiaryViewModel, onNavigateBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    val mealIsOpen = state.openMeal != null
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = mealIsOpen,
        onBackCompleted = viewModel::closeMeal
    )
    val actions = remember(viewModel, mealIsOpen, onNavigateBack) {
        MealDiaryActions(
            onSearch = { viewModel.search(it) },
            onOpen = { viewModel.open(it) },
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onBack = { if (mealIsOpen) viewModel.closeMeal() else onNavigateBack() },
            loadPhoto = viewModel::photo
        )
    }
    MealDiaryContent(state, actions)
}

@Composable
internal fun MealDiaryContent(state: MealDiaryUiState, actions: MealDiaryActions) {
    val meal = state.openMeal
    if (meal == null) MealList(state, actions)
    else key(meal.timestamp) { MealDetail(meal, state, actions) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealList(state: MealDiaryUiState, actions: MealDiaryActions) {
    Scaffold(
        topBar = {
            AapsTopAppBar(
                title = { Text(stringResource(CoreUiStrings.meal_diary)) },
                navigationIcon = { BackButton(actions.onBack) }
            )
        }
    ) { padding ->
        val area = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.meals == null     -> Box(area)

            state.meals.isEmpty()   -> Message(stringResource(UiStrings.meal_diary_empty), area)

            else                    -> Column(area) {
                AapsSearchField(
                    query = state.query,
                    onQueryChange = actions.onSearch,
                    placeholder = stringResource(UiStrings.meal_diary_search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AapsSpacing.extraLarge, vertical = AapsSpacing.medium)
                )
                val found = state.found
                if (found.isEmpty()) Message(stringResource(UiStrings.meal_diary_not_found), Modifier.fillMaxSize())
                else LazyColumn(
                    contentPadding = PaddingValues(AapsSpacing.extraLarge),
                    verticalArrangement = Arrangement.spacedBy(AapsSpacing.large)
                ) {
                    items(found, key = { it.timestamp }) { MealRow(it, showDish = true, state = state, actions = actions) }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier) {
    Box(modifier = modifier.padding(AapsSpacing.xxLarge), contentAlignment = Alignment.Center) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** @param showDish false below a meal of the same dish, where the day says more than the name */
@Composable
private fun MealRow(meal: DiaryMeal, showDish: Boolean, state: MealDiaryUiState, actions: MealDiaryActions) {
    AapsCard(onClick = { actions.onOpen(meal.timestamp) }) {
        Row(
            modifier = Modifier.padding(AapsSpacing.large),
            horizontalArrangement = Arrangement.spacedBy(AapsSpacing.large),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MealImage(
                id = meal.timestamp,
                edge = ROW_PHOTO_PIXELS,
                loadPhoto = actions.loadPhoto,
                modifier = Modifier
                    .size(ROW_PHOTO_SIZE)
                    .clip(MaterialTheme.shapes.small)
            )
            Column(modifier = Modifier.weight(1f)) {
                val time = LocalDateUtil.current.dateAndTimeString(meal.timestamp)
                Text(
                    text = if (showDish) meal.title() else time,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (showDish) Text(text = time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = stringResource(InterfacesStrings.format_carbs, meal.carbs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
            if (!meal.course?.readings.isNullOrEmpty()) Surface(
                color = OverviewFills.bgInRange.container,
                shape = MaterialTheme.shapes.extraSmall
            ) {
                MealCurve(
                    meal = meal,
                    range = state.range,
                    colors = OverviewFills.bgInRange,
                    labels = null,
                    modifier = Modifier.size(width = ROW_CURVE_WIDTH, height = ROW_CURVE_HEIGHT)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealDetail(meal: DiaryMeal, state: MealDiaryUiState, actions: MealDiaryActions) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AapsTopAppBar(
                title = { Text(text = meal.title(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(actions.onBack) },
                actions = {
                    IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(UiStrings.meal_diary_rename)) }
                    IconButton(onClick = { deleting = true }) { Icon(Icons.Filled.Delete, contentDescription = stringResource(CoreUiStrings.delete)) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AapsSpacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(AapsSpacing.large)
        ) {
            MealImage(
                id = meal.timestamp,
                edge = LARGE_PHOTO_PIXELS,
                loadPhoto = actions.loadPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(PHOTO_SHAPE)
                    .clip(MaterialTheme.shapes.large)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = LocalDateUtil.current.dateAndTimeString(meal.timestamp),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(text = stringResource(InterfacesStrings.format_carbs, meal.carbs), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Course(meal, state)
            Foods(meal)
            if (state.otherTimes.isNotEmpty()) {
                Title(UiStrings.meal_diary_other_times)
                state.otherTimes.forEach { other -> key(other.timestamp) { MealRow(other, showDish = false, state = state, actions = actions) } }
            }
        }
    }

    if (renaming) RenameDialog(
        meal = meal,
        dishes = state.dishes,
        onRename = {
            renaming = false
            actions.onRename(meal.timestamp, it)
        },
        onDismiss = { renaming = false }
    )
    if (deleting) OkCancelDialog(
        title = stringResource(CoreUiStrings.delete),
        message = stringResource(UiStrings.meal_diary_delete_message),
        onConfirm = {
            deleting = false
            actions.onDelete(meal.timestamp)
        },
        onDismiss = { deleting = false }
    )
}

@Composable
private fun Course(meal: DiaryMeal, state: MealDiaryUiState) {
    val colors = OverviewFills.bgInRange
    val summary = remember(meal) { meal.summary() }
    Surface(color = colors.container, contentColor = colors.content, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(AapsSpacing.extraLarge), verticalArrangement = Arrangement.spacedBy(AapsSpacing.large)) {
            Text(stringResource(UiStrings.meal_diary_curve, AFTER_MEAL_HOURS), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (summary == null) Text(stringResource(UiStrings.meal_diary_no_readings), style = MaterialTheme.typography.bodyMedium)
            else {
                MealCurve(
                    meal = meal,
                    range = state.range,
                    colors = colors,
                    labels = MaterialTheme.typography.labelMedium.copy(color = colors.content),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CURVE_HEIGHT)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
                    CourseValue(UiStrings.meal_diary_before, summary.before, Modifier.weight(1f))
                    CourseValue(UiStrings.meal_diary_highest, summary.highest, Modifier.weight(1f))
                    CourseValue(UiStrings.meal_diary_lowest, summary.lowest, Modifier.weight(1f))
                    CourseValue(UiStrings.meal_diary_end, summary.after, Modifier.weight(1f))
                }
            }
            meal.course?.let { Text(stringResource(UiStrings.meal_diary_carbs_entered, it.carbsEntered), style = MaterialTheme.typography.bodyMedium) }
            Text(stringResource(UiStrings.meal_diary_other_reasons), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CourseValue(label: TextRef, reading: BgReading?, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) { }) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Text(
            text = if (reading == null) NO_VALUE else LocalProfileUtil.current.fromMgdlToStringInUnits(reading.mgdl),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        if (reading != null) Text(LocalDateUtil.current.timeString(reading.timestamp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Foods(meal: DiaryMeal) {
    if (meal.foods.isEmpty() && meal.note.isEmpty()) return
    AapsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(AapsSpacing.extraLarge), verticalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
            Title(UiStrings.meal_diary_foods)
            meal.foods.forEach { food ->
                Row(horizontalArrangement = Arrangement.spacedBy(AapsSpacing.large)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(food.name, style = MaterialTheme.typography.bodyLarge)
                        if (food.portionGrams > 0.0) Text(
                            text = stringResource(UiStrings.meal_diary_portion, food.portionGrams.roundToInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(stringResource(InterfacesStrings.format_carbs, food.carbs.roundToInt()), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (meal.note.isNotEmpty()) Text(meal.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Title(text: TextRef) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun RenameDialog(meal: DiaryMeal, dishes: List<String>, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(meal.dish) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiStrings.meal_diary_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AapsSpacing.medium)) {
                Text(stringResource(UiStrings.meal_diary_rename_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(value = name, onValueChange = { name = it.take(MAX_DISH_LENGTH) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val others = dishes.filter { dishKey(it) != dishKey(meal.dish) }.take(MAX_SUGGESTIONS)
                if (others.isNotEmpty()) Row(
                    horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    others.forEach { dish -> SuggestionChip(onClick = { name = dish }, label = { Text(dish) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text(stringResource(CoreUiStrings.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreUiStrings.cancel)) } }
    )
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreUiStrings.back))
    }
}

@Composable
private fun DiaryMeal.title(): String = dish.ifBlank { stringResource(CoreUiStrings.meal_photo) }

/** The photo, or a plate where there is none. */
@Composable
private fun MealImage(id: Long, edge: Int, loadPhoto: suspend (Long, Int) -> ImageBitmap?, modifier: Modifier) {
    val photo by produceState<ImageBitmap?>(initialValue = null, id, edge) { value = loadPhoto(id, edge) }
    val shown = photo
    if (shown == null) Box(modifier = modifier.background(OverviewFills.cob.container), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Restaurant, contentDescription = null, tint = OverviewFills.cob.content)
    } else Image(bitmap = shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

private val ROW_PHOTO_SIZE = 72.dp
private val ROW_CURVE_WIDTH = 88.dp
private val ROW_CURVE_HEIGHT = 48.dp
private val CURVE_HEIGHT = 190.dp

/** Width to height of the large photo. */
private const val PHOTO_SHAPE = 4f / 3f
private const val ROW_PHOTO_PIXELS = 256
private const val LARGE_PHOTO_PIXELS = 1080
private const val MAX_DISH_LENGTH = 80
private const val MAX_SUGGESTIONS = 12
private const val NO_VALUE = "–"

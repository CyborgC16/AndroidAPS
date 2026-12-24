package app.aaps.ui.compose.treatmentsSheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.keys.interfaces.ElementVisibility
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.FilledColors
import app.aaps.core.ui.compose.LocalClientRole
import app.aaps.core.ui.compose.MasterOfflineBanner
import app.aaps.core.ui.compose.OverviewFills
import app.aaps.core.ui.compose.consumeOverscroll
import app.aaps.core.ui.compose.icons.IcBolus
import app.aaps.core.ui.compose.icons.IcCarbs
import app.aaps.core.ui.compose.masterEditingEnabled
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.core.ui.compose.navigation.color
import app.aaps.core.ui.compose.navigation.description
import app.aaps.core.ui.compose.navigation.icon
import app.aaps.core.ui.compose.navigation.label
import app.aaps.core.ui.compose.preference.PreferenceSheetContent
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.core.ui.compose.stringResource
import app.aaps.core.ui.compose.stringResourceOrNull
import app.aaps.ui.compose.main.QuickWizardItem
import app.aaps.ui.compose.mealPhoto.mealPhotoAvailable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentBottomSheet(
    onDismiss: () -> Unit,
    // Visibility flags
    showCgm: Boolean,
    showCalibration: Boolean,
    showTreatment: Boolean,
    showInsulin: Boolean,
    showCarbs: Boolean,
    showCalculator: Boolean,
    isDexcomSource: Boolean,
    showSettingsIcon: Boolean,
    // QuickWizard
    quickWizardItems: List<QuickWizardItem>,
    // Callbacks
    onNavigate: (NavigationRequest) -> Unit,
    // For settings screen
    treatmentButtonsDef: PreferenceSubScreenDef? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSettings by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        if (showSettings && treatmentButtonsDef != null) {
            TreatmentSettingsContent(
                settingsDef = treatmentButtonsDef,
                onBack = { showSettings = false }
            )
        } else {
            TreatmentSelectionContent(
                onDismiss = onDismiss,
                onNavigate = onNavigate,
                quickWizardItems = quickWizardItems,
                showCgm = showCgm,
                showCalibration = showCalibration,
                showTreatment = showTreatment,
                showInsulin = showInsulin,
                showCarbs = showCarbs,
                showCalculator = showCalculator,
                isDexcomSource = isDexcomSource,
                showSettingsIcon = showSettingsIcon,
                onSettingsClick = { showSettings = true }
            )
        }
    }
}

/**
 * @see TreatmentBottomSheetPreview
 */
@Composable
internal fun TreatmentSelectionContent(
    onDismiss: () -> Unit,
    onNavigate: (NavigationRequest) -> Unit,
    quickWizardItems: List<QuickWizardItem>,
    showCgm: Boolean,
    showCalibration: Boolean,
    showTreatment: Boolean,
    showInsulin: Boolean,
    showCarbs: Boolean,
    showCalculator: Boolean,
    isDexcomSource: Boolean,
    showSettingsIcon: Boolean,
    onSettingsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .consumeOverscroll()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(CoreUiStrings.treatments),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (showSettingsIcon) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(CoreUiStrings.settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // True on a master / reachable client; false when the client's master is unreachable or has control disabled.
        // Drives the banner + disables the relayed treatment buttons (Insulin/Carbs/Wizard/Treatment/QuickWizard);
        // local CGM / Calibration stay enabled.
        val editingEnabled = masterEditingEnabled()
        // Explains offline vs. control-disabled; renders nothing when editing is enabled.
        MasterOfflineBanner(editingEnabled = editingEnabled)

        Column(
            verticalArrangement = Arrangement.spacedBy(AapsSpacing.medium),
            modifier = Modifier.padding(horizontal = AapsSpacing.extraLarge)
        ) {
            if (showCalculator) {
                CalculatorTile(
                    onClick = {
                        onDismiss()
                        onNavigate(NavigationRequest.Element(ElementType.BOLUS_WIZARD))
                    }
                )
            }

            // Not offered to a client whose role cannot use it: the master would refuse it.
            val role = LocalClientRole.current
            val elements = buildList {
                // It leads to the calculator, so it follows the calculator's switch.
                if (showCalculator && mealPhotoAvailable) add(ElementType.MEAL_PHOTO)
                if (mealPhotoAvailable) add(ElementType.MEAL_DIARY)
                if (showInsulin) add(ElementType.INSULIN)
                if (showCarbs) add(ElementType.CARBS)
                if (showTreatment) add(ElementType.TREATMENT)
                if (showCalibration) add(ElementType.CALIBRATION)
                if (showCgm) add(if (isDexcomSource) ElementType.CGM_DEX else ElementType.CGM_XDRIP)
            }.filter { role.allows(it.role) }
            if (elements.isNotEmpty()) {
                RowGroup {
                    elements.forEachIndexed { index, elementType ->
                        if (index > 0) RowDivider()
                        SheetRow(
                            title = stringResourceOrNull(elementType.label()) ?: "",
                            supportingText = stringResourceOrNull(elementType.description()),
                            icon = elementType.icon(),
                            iconColors = OverviewFills.sensitivity,
                            enabled = elementType.isUsable(),
                            onClick = {
                                onDismiss()
                                onNavigate(NavigationRequest.Element(elementType))
                            }
                        )
                    }
                }
            }

            // QuickWizard entries (left out, with their title, for a role below meal assistant)
            val quickWizardShown = if (role.allows(ElementType.QUICK_WIZARD.role)) quickWizardItems else emptyList()
            if (quickWizardShown.isNotEmpty()) {
                Text(
                    text = stringResource(CoreUiStrings.quickwizard_managemnt),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(start = AapsSpacing.medium, top = AapsSpacing.medium)
                        .semantics { heading() }
                )
                RowGroup {
                    quickWizardShown.forEachIndexed { index, item ->
                        if (index > 0) RowDivider()
                        val itemEnabled = item.isEnabled && editingEnabled
                        SheetRow(
                            title = item.buttonText,
                            supportingText = if (itemEnabled) item.detail
                            else item.disabledReason?.let { reason ->
                                if (item.detail != null) "${item.detail} — $reason" else reason
                            } ?: item.detail,
                            icon = when (item.mode) {
                                1    -> IcBolus    // INSULIN
                                2    -> IcCarbs    // CARBS
                                else -> ElementType.QUICK_WIZARD.icon() // WIZARD
                            },
                            iconColors = when (item.mode) {
                                1    -> OverviewFills.iob
                                else -> OverviewFills.cob
                            },
                            enabled = itemEnabled,
                            onClick = {
                                onDismiss()
                                onNavigate(NavigationRequest.QuickWizard(item.guid))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TreatmentSettingsContent(
    settingsDef: PreferenceSubScreenDef,
    onBack: () -> Unit
) {
    // It scrolls itself, so the back button goes in its header rather than a scrolling column around it.
    PreferenceSheetContent(
        settingsDef = settingsDef,
        modifier = Modifier.padding(bottom = 24.dp),
        header = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(CoreUiStrings.back)
                    )
                }
            }
        }
    )
}

/**
 * True when the action can be used now. A relayed action (visible only to master/paired-client) is disabled
 * when the master is unreachable or has remote control off. Local items (CGM, Calibration) stay enabled.
 */
@Composable
private fun ElementType.isUsable(): Boolean =
    masterEditingEnabled() || visibility != ElementVisibility.MASTER_OR_PAIRED_CLIENT

/** The calculator, as one large filled button above the other actions. */
@Composable
private fun CalculatorTile(onClick: () -> Unit) {
    val elementType = ElementType.BOLUS_WIZARD
    // Not offered to a client whose role cannot use it: the master would refuse it.
    if (!LocalClientRole.current.allows(elementType.role)) return
    val enabled = elementType.isUsable()
    val colors = OverviewFills.calculator
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = if (enabled) colors.container else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (enabled) colors.content else MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AapsSpacing.sheetTileMinHeight)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(AapsSpacing.extraLarge)
        ) {
            Icon(imageVector = elementType.icon(), contentDescription = null)
            Column(modifier = Modifier.padding(top = AapsSpacing.large)) {
                Text(
                    text = stringResourceOrNull(elementType.label()) ?: "",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                stringResourceOrNull(elementType.description())?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Rounded card that holds a list of [SheetRow]. */
@Composable
private fun RowGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = AapsSpacing.extraLarge)
    )
}

@Composable
private fun SheetRow(
    title: String,
    supportingText: String?,
    icon: ImageVector,
    iconColors: FilledColors,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = DISABLED_ALPHA)
            )
        },
        supportingContent = supportingText?.let {
            {
                Text(
                    text = it,
                    color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA)
                )
            }
        },
        leadingContent = {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (enabled) iconColors.container else scheme.surfaceVariant,
                contentColor = if (enabled) iconColors.content else scheme.onSurface.copy(alpha = DISABLED_ALPHA),
                modifier = Modifier.size(AapsSpacing.iconBoxSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(AapsSpacing.chipIconSize))
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (enabled) Modifier.clickable(onClick = onClick) else Modifier
    )
}

private const val DISABLED_ALPHA = 0.38f

package app.aaps.ui.compose.treatmentsSheet

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.ui.compose.LocalConfig
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.ui.compose.main.QuickWizardItem
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.aaps.core.interfaces.configuration.Config as AppConfig
import app.aaps.core.ui.R as CoreUiR

/** Robolectric composable test for [TreatmentSelectionContent]: header renders (all action buttons enabled) + settings fires. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TreatmentSelectionContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val config: AppConfig = mock()

    private lateinit var treatmentsLabel: String
    private lateinit var settingsLabel: String

    @Before
    fun setUp() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        treatmentsLabel = ctx.getString(CoreUiR.string.treatments)
        settingsLabel = ctx.getString(CoreUiR.string.settings)
    }

    @Test
    fun rendersHeaderAndFiresSettings() {
        var settingsClicked = false
        compose.setContent {
            CompositionLocalProvider(LocalConfig provides config) {
                MaterialTheme {
                TreatmentSelectionContent(
                    onDismiss = {},
                    onNavigate = {},
                    quickWizardItems = emptyList(),
                    showCgm = true,
                    showCalibration = true,
                    showTreatment = true,
                    showInsulin = true,
                    showCarbs = true,
                    showCalculator = true,
                    isDexcomSource = false,
                    showSettingsIcon = true,
                    onSettingsClick = { settingsClicked = true }
                )
                }
            }
        }
        compose.onNodeWithText(treatmentsLabel).assertIsDisplayed()
        compose.onNodeWithContentDescription(settingsLabel).performClick()
        assertThat(settingsClicked).isTrue()
    }

    /** The large button and the rows below it open what they name, and a preset that cannot run does nothing. */
    @Test
    fun actionsOpenWhatTheyName() {
        val opened = mutableListOf<NavigationRequest>()
        compose.setContent {
            CompositionLocalProvider(LocalConfig provides config) {
                MaterialTheme {
                    TreatmentSelectionContent(
                        onDismiss = {},
                        onNavigate = { opened.add(it) },
                        quickWizardItems = listOf(
                            QuickWizardItem(guid = "1", buttonText = "Meal", isEnabled = true),
                            QuickWizardItem(guid = "2", buttonText = "Snack", disabledReason = "No insulin required")
                        ),
                        showCgm = false,
                        showCalibration = true,
                        showTreatment = false,
                        showInsulin = false,
                        showCarbs = false,
                        showCalculator = true,
                        isDexcomSource = false,
                        showSettingsIcon = false,
                        onSettingsClick = {}
                    )
                }
            }
        }
        val ctx: Context = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(ctx.getString(CoreUiR.string.quickwizard_managemnt)).assertExists()
        compose.onNodeWithText(ctx.getString(CoreUiR.string.boluswizard)).performClick()
        compose.onNodeWithText(ctx.getString(CoreUiR.string.meal_photo)).performClick()
        compose.onNodeWithText(ctx.getString(CoreUiR.string.meal_diary)).performClick()
        compose.onNodeWithText("Meal").performScrollTo().performClick()
        compose.onNodeWithText("Snack").performScrollTo().performClick()
        assertThat(opened).containsExactly(
            NavigationRequest.Element(ElementType.BOLUS_WIZARD),
            NavigationRequest.Element(ElementType.MEAL_PHOTO),
            NavigationRequest.Element(ElementType.MEAL_DIARY),
            NavigationRequest.QuickWizard("1")
        ).inOrder()
    }
}

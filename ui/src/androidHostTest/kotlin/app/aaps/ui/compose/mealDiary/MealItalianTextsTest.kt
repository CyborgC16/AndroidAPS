package app.aaps.ui.compose.mealDiary

import android.content.Context
import android.content.res.Configuration
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale
import app.aaps.core.ui.R as CoreUiR
import app.aaps.ui.R as UiR

/** The Italian texts of the meal screens are written here and not in Crowdin, so nothing else sees a missing one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MealItalianTextsTest {

    private val app: Context = RuntimeEnvironment.getApplication()

    private fun texts(locale: Locale): Context =
        app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(locale) })

    @Test
    fun everyMealTextIsInItalianWithTheSamePlaceholders() {
        val english = texts(Locale.US)
        val italian = texts(Locale.ITALY)
        val placeholder = Regex("%\\d\\\$[ds]")
        val ids = listOf(UiR.string::class.java, CoreUiR.string::class.java)
            .flatMap { it.fields.toList() }
            .filter { it.name.startsWith("meal_photo") || it.name.startsWith("meal_diary_") }
            .associate { it.name to it.getInt(null) }
        assertThat(ids.size).isAtLeast(40)

        ids.forEach { (name, id) ->
            assertWithMessage(name).that(italian.getString(id)).isNotEqualTo(english.getString(id))
            assertWithMessage(name).that(placeholder.findAll(italian.getString(id)).map { it.value }.toList())
                .containsExactlyElementsIn(placeholder.findAll(english.getString(id)).map { it.value }.toList())
        }
    }
}

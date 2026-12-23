package app.aaps.core.ui.compose

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The look of this app: deep green, pink and warm yellow on a soft grey green, with large round corners.
// It is kept in one file, apart from AapsTheme, so an update from the main project is easy to merge.

/** Material colors in light mode. */
internal val LightAppColorScheme = lightColorScheme(
    primary = Color(0xFF0F4A41),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E8E1),
    onPrimaryContainer = Color(0xFF0A2F29),
    inversePrimary = Color(0xFF8FD3C2),
    secondary = Color(0xFF8E2F57),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFC6DD),
    onSecondaryContainer = Color(0xFF3B0A20),
    tertiary = Color(0xFF6B5200),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD86B),
    onTertiaryContainer = Color(0xFF2A1F00),
    background = Color(0xFFF1F4F0),
    onBackground = Color(0xFF14231F),
    surface = Color(0xFFF1F4F0),
    onSurface = Color(0xFF14231F),
    surfaceVariant = Color(0xFFDCE6E1),
    onSurfaceVariant = Color(0xFF4A5A55),
    surfaceTint = Color(0xFF0F4A41),
    inverseSurface = Color(0xFF24332E),
    inverseOnSurface = Color(0xFFEAF3EF),
    outline = Color(0xFF6F7F79),
    outlineVariant = Color(0xFFC3D0CA),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFD4DDD8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9F6),
    surfaceContainer = Color(0xFFEAF0EC),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE1EAE5),
)

/** Material colors in dark mode. */
internal val DarkAppColorScheme = darkColorScheme(
    primary = Color(0xFF8FD3C2),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF0F4A41),
    onPrimaryContainer = Color(0xFFCFEFE6),
    inversePrimary = Color(0xFF0F4A41),
    secondary = Color(0xFFFFB0CF),
    onSecondary = Color(0xFF4F1030),
    secondaryContainer = Color(0xFF5C2440),
    onSecondaryContainer = Color(0xFFFFD9E6),
    tertiary = Color(0xFFFFD86B),
    onTertiary = Color(0xFF3B2F00),
    tertiaryContainer = Color(0xFF5A4700),
    onTertiaryContainer = Color(0xFFFFE9A8),
    background = Color(0xFF0D1613),
    onBackground = Color(0xFFEAF3EF),
    surface = Color(0xFF0D1613),
    onSurface = Color(0xFFEAF3EF),
    surfaceVariant = Color(0xFF2C3A35),
    onSurfaceVariant = Color(0xFFA9BDB5),
    surfaceTint = Color(0xFF8FD3C2),
    inverseSurface = Color(0xFFEAF3EF),
    inverseOnSurface = Color(0xFF14231F),
    outline = Color(0xFF879A92),
    outlineVariant = Color(0xFF3C4C46),
    surfaceBright = Color(0xFF2F3F39),
    surfaceDim = Color(0xFF0D1613),
    surfaceContainerLowest = Color(0xFF08100E),
    surfaceContainerLow = Color(0xFF131D1A),
    surfaceContainer = Color(0xFF172320),
    surfaceContainerHigh = Color(0xFF1A2723),
    surfaceContainerHighest = Color(0xFF24332E),
)

/** Corner sizes, larger than the Material ones. */
internal val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/**
 * Colors of a filled area on the overview.
 *
 * @property container Fill of the area
 * @property content Text and icons on it
 * @property accent Strong color: the BG line and the label with the range
 * @property track Soft color between the two: the hill below the BG line, the wave in a tile
 */
data class FilledColors(
    val container: Color,
    val content: Color,
    val accent: Color = content,
    val track: Color = container
)

/**
 * Fills of the BG card and the value tiles on the overview, also used for insulin, carbs and neutral areas
 * on the treatment screens. They are the same in light and dark mode:
 * each one brings its own text color, so it reads the same on both backgrounds.
 *
 * The BG fills are close in lightness, so the card also writes the range as a word.
 */
object OverviewFills {

    private val ink = Color(0xFF14231F)

    val bgInRange = FilledColors(container = Color(0xFFDFF5EA), content = ink, accent = Color(0xFF17806F), track = Color(0xFFA9DFC9))
    val bgHigh = FilledColors(container = Color(0xFFFFECCB), content = ink, accent = Color(0xFF9A5600), track = Color(0xFFFFD08A))
    val bgLow = FilledColors(container = Color(0xFFFFE1E4), content = ink, accent = Color(0xFFC41F34), track = Color(0xFFF7B9C0))
    val bgOld = FilledColors(container = Color(0xFFE9EEEB), content = ink, accent = Color(0xFF5C6B66), track = Color(0xFFCBD5D0))
    val iob = FilledColors(container = Color(0xFFFFC6DD), content = ink, track = Color(0xFFFFADCD))
    val cob = FilledColors(container = Color(0xFFFFD86B), content = ink, track = Color(0xFFFFC93A))
    val sensitivity = FilledColors(container = Color(0xFFD5E8E1), content = ink)
}

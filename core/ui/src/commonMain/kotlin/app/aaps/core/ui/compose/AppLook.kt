package app.aaps.core.ui.compose

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The look of this app: the forest, with military green, moss, bark and honey, with large round corners.
// It is kept in one file, apart from AapsTheme, so an update from the main project is easy to merge.

/** Material colors in light mode. */
internal val LightAppColorScheme = lightColorScheme(
    primary = Color(0xFF4B5A32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFD9AC),
    onPrimaryContainer = Color(0xFF1D2610),
    inversePrimary = Color(0xFFB9C98A),
    secondary = Color(0xFF74492B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC3CF9D),
    onSecondaryContainer = Color(0xFF20281A),
    tertiary = Color(0xFF6B5200),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEFD79C),
    onTertiaryContainer = Color(0xFF2A1F00),
    background = Color(0xFFDFE3CD),
    onBackground = Color(0xFF20281A),
    surface = Color(0xFFDFE3CD),
    onSurface = Color(0xFF20281A),
    surfaceVariant = Color(0xFFD3D9BE),
    onSurfaceVariant = Color(0xFF4C553E),
    surfaceTint = Color(0xFF4B5A32),
    inverseSurface = Color(0xFF2A331D),
    inverseOnSurface = Color(0xFFF1F4E2),
    outline = Color(0xFF6E775C),
    outlineVariant = Color(0xFFC0C7A9),
    surfaceBright = Color(0xFFFDFDF6),
    surfaceDim = Color(0xFFCBD0B7),
    surfaceContainerLowest = Color(0xFFFDFDF6),
    surfaceContainerLow = Color(0xFFF0F2E3),
    surfaceContainer = Color(0xFFE7EAD7),
    surfaceContainerHigh = Color(0xFFF8F8EE),
    surfaceContainerHighest = Color(0xFFD9DEC6),
)

/** Material colors in dark mode. */
internal val DarkAppColorScheme = darkColorScheme(
    primary = Color(0xFFB9C98A),
    onPrimary = Color(0xFF242E11),
    primaryContainer = Color(0xFF3F4D28),
    onPrimaryContainer = Color(0xFFDCE8B4),
    inversePrimary = Color(0xFF4B5A32),
    secondary = Color(0xFFE0BE9A),
    onSecondary = Color(0xFF41270F),
    secondaryContainer = Color(0xFF4C5A33),
    onSecondaryContainer = Color(0xFFE6EED0),
    tertiary = Color(0xFFEFD79C),
    onTertiary = Color(0xFF3B2F00),
    tertiaryContainer = Color(0xFF5A4700),
    onTertiaryContainer = Color(0xFFFFE9A8),
    background = Color(0xFF12170C),
    onBackground = Color(0xFFEDF0DE),
    surface = Color(0xFF12170C),
    onSurface = Color(0xFFEDF0DE),
    surfaceVariant = Color(0xFF353D28),
    onSurfaceVariant = Color(0xFFB7BFA2),
    surfaceTint = Color(0xFFB9C98A),
    inverseSurface = Color(0xFFEDF0DE),
    inverseOnSurface = Color(0xFF20281A),
    outline = Color(0xFF8D967A),
    outlineVariant = Color(0xFF454E36),
    surfaceBright = Color(0xFF384029),
    surfaceDim = Color(0xFF12170C),
    surfaceContainerLowest = Color(0xFF0B0F07),
    surfaceContainerLow = Color(0xFF181E11),
    surfaceContainer = Color(0xFF1C2314),
    surfaceContainerHigh = Color(0xFF212918),
    surfaceContainerHighest = Color(0xFF2C3520),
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
 * @property accent Strong color: the label with the range, the predictions
 * @property track Soft color between the two: the far trees behind the koala, the wave in a tile
 * @property shade A little stronger than [track]: the near trees
 * @property leaf The leaves on the branch
 */
data class FilledColors(
    val container: Color,
    val content: Color,
    val accent: Color = content,
    val track: Color = container,
    val shade: Color = track,
    val leaf: Color = accent
)

/**
 * Fills of the BG card and the value tiles on the overview, also used for insulin, carbs and neutral areas
 * on the treatment screens. They are the same in light and dark mode:
 * each one brings its own text color, so it reads the same on both backgrounds.
 *
 * The BG fills are close in lightness, so the card also writes the range as a word.
 */
object OverviewFills {

    private val ink = Color(0xFF20281A)

    val bgInRange = FilledColors(container = Color(0xFFE6ECD0), content = ink, accent = Color(0xFF4B5A32), track = Color(0xFFC6D2A0), shade = Color(0xFFA4B577), leaf = Color(0xFF6D8040))
    val bgHigh = FilledColors(container = Color(0xFFFAE6BD), content = ink, accent = Color(0xFF8A4B12), track = Color(0xFFEFCB85), shade = Color(0xFFDCA552), leaf = Color(0xFFC8772A))
    val bgLow = FilledColors(container = Color(0xFFF6DCD3), content = ink, accent = Color(0xFFA3271B), track = Color(0xFFE8B5A6), shade = Color(0xFFD98C7A), leaf = Color(0xFFB8402F))
    val bgOld = FilledColors(container = Color(0xFFE4E5DC), content = ink, accent = Color(0xFF5E6355), track = Color(0xFFCFD1C4), shade = Color(0xFFB5B8A8), leaf = Color(0xFF8D917F))
    val iob = FilledColors(container = Color(0xFFC3CF9D), content = ink, track = Color(0xFFA9B97B))
    val cob = FilledColors(container = Color(0xFFEFD79C), content = ink, track = Color(0xFFDFB75C))
    val sensitivity = FilledColors(container = Color(0xFFDCCBB2), content = ink)

    /** The bolus calculator: its tile in the treatments sheet and its result. */
    val calculator = FilledColors(container = Color(0xFF4B5A32), content = Color(0xFFF6F7EA))
}

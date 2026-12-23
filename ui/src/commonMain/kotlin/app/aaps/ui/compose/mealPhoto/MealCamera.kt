package app.aaps.ui.compose.mealPhoto

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * True where this platform can take the photo of a meal. Every way into the screen is gated on it, so
 * the feature is not there at all on a platform that answers false.
 */
expect val mealPhotoAvailable: Boolean

/**
 * The camera picture with a button to take the photo.
 *
 * @param onPhoto gets the photo as a JPEG: upright, made small enough to send, and without the place
 *   and time a camera writes into its files
 */
@Composable
internal expect fun MealCamera(onPhoto: (ByteArray) -> Unit, modifier: Modifier = Modifier)

package app.aaps.ui.compose.mealPhoto

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** There is no meal photo on iOS yet, so nothing below is ever used. It is here because the target has to compile. */
actual val mealPhotoAvailable: Boolean = false

@Composable
internal actual fun MealCamera(onPhoto: (ByteArray) -> Unit, modifier: Modifier) {
    Box(modifier)
}

@ContributesBinding(AppScope::class)
@Inject
class IosMealRecordStore : MealRecordStore {

    override fun append(line: String): Boolean = false
}

@ContributesBinding(AppScope::class)
@Inject
class IosMealPhotoShare : MealPhotoShare {

    override fun savePhoto(jpeg: ByteArray): Boolean = false
    override fun deletePhoto() = Unit
    override fun openClaude(request: String): Boolean = false
    override fun copiedText(): String? = null
}

package app.aaps.ui.compose.mealPhoto

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import app.aaps.ui.compose.mealDiary.MealDiaryStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** There is no meal photo on the desktop yet, so nothing below is ever used. It is here because the target has to compile. */
actual val mealPhotoAvailable: Boolean = false

@Composable
internal actual fun MealCamera(onPhoto: (ByteArray) -> Unit, modifier: Modifier) {
    Box(modifier)
}

@ContributesBinding(AppScope::class)
@Inject
class DesktopMealRecordStore : MealRecordStore {

    override fun append(line: String): Boolean = false
}

@ContributesBinding(AppScope::class)
@Inject
class DesktopMealPhotoShare : MealPhotoShare {

    override fun savePhoto(jpeg: ByteArray): Boolean = false
    override fun photo(): ByteArray? = null
    override fun deletePhoto() = Unit
    override fun openClaude(request: String): Boolean = false
    override fun copiedText(): String? = null
}

@ContributesBinding(AppScope::class)
@Inject
class DesktopMealDiaryStore : MealDiaryStore {

    override fun readAll(): List<String> = emptyList()
    override fun read(id: Long): String? = null
    override fun write(id: Long, text: String): Boolean = false
    override fun writePhoto(id: Long, jpeg: ByteArray): Boolean = false
    override fun photo(id: Long, edge: Int): ImageBitmap? = null
    override fun delete(id: Long) = Unit
}

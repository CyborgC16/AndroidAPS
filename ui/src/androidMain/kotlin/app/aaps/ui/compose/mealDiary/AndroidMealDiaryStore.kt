package app.aaps.ui.compose.mealDiary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** The diary in the private folder of the app, which an update of the app leaves as it is. */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidMealDiaryStore(private val context: Context) : MealDiaryStore {

    private val folder get() = File(context.filesDir, FOLDER)

    override fun readAll(): List<String> =
        folder.listFiles { file -> file.name.endsWith(TEXT) }.orEmpty().mapNotNull { it.readOrNull() }

    override fun read(id: Long): String? = file(id, TEXT).readOrNull()

    override fun write(id: Long, text: String): Boolean = writeWhole(file(id, TEXT), text.encodeToByteArray())

    override fun writePhoto(id: Long, jpeg: ByteArray): Boolean {
        val small = try {
            shrink(jpeg)
        } catch (_: OutOfMemoryError) {
            null
        }
        return small != null && writeWhole(file(id, PHOTO), small)
    }

    override fun photo(id: Long, edge: Int): ImageBitmap? {
        val path = file(id, PHOTO).path
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        if (size.outWidth <= 0 || size.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            // Android reads every second, fourth, ... pixel. Never smaller than asked.
            inSampleSize = Integer.highestOneBit(max(1, max(size.outWidth, size.outHeight) / edge))
        }
        return try {
            BitmapFactory.decodeFile(path, options)?.asImageBitmap()
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    override fun delete(id: Long) {
        file(id, TEXT).delete()
        file(id, PHOTO).delete()
    }

    private fun file(id: Long, ending: String) = File(folder, "$id$ending")

    private fun File.readOrNull(): String? =
        try {
            readText()
        } catch (_: IOException) {
            null
        }

    /** Into another file first, so the phone going off meanwhile leaves the old text and not half of the new one. */
    private fun writeWhole(target: File, bytes: ByteArray): Boolean =
        try {
            folder.mkdirs()
            val part = File(folder, target.name + PART)
            part.writeBytes(bytes)
            part.renameTo(target)
        } catch (_: IOException) {
            false
        }

    private fun shrink(jpeg: ByteArray): ByteArray? {
        val full = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
        val factor = MAX_EDGE.toFloat() / max(full.width, full.height)
        val small = if (factor < 1f) full.scale((full.width * factor).roundToInt(), (full.height * factor).roundToInt()) else full
        return ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
    }

    private companion object {

        const val FOLDER = "meal_diary"
        const val TEXT = ".json"
        const val PHOTO = ".jpg"
        const val PART = ".part"

        /** Sharp on a phone screen, and small enough for years of meals. */
        const val MAX_EDGE = 1080
        const val JPEG_QUALITY = 80
    }
}

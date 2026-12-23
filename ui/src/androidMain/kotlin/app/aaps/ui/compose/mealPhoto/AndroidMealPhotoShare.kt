package app.aaps.ui.compose.mealPhoto

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.File
import java.io.IOException

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidMealPhotoShare(private val context: Context) : MealPhotoShare {

    private val photoFile get() = File(context.cacheDir, FILE_NAME)
    private val clipboard get() = context.getSystemService(ClipboardManager::class.java)

    override fun savePhoto(jpeg: ByteArray): Boolean =
        try {
            photoFile.writeBytes(jpeg)
            true
        } catch (_: IOException) {
            false
        }

    override fun photo(): ByteArray? =
        try {
            photoFile.takeIf { it.exists() }?.readBytes()
        } catch (_: IOException) {
            null
        }

    override fun deletePhoto() {
        photoFile.delete()
    }

    override fun openClaude(request: String): Boolean {
        if (!photoFile.exists()) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        // Only the Claude app, not a list of apps: the photo must go where the screen says it goes.
        val intent = Intent(Intent.ACTION_SEND)
            .setType("image/jpeg")
            .setPackage(CLAUDE_PACKAGE)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, request)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.clipData = ClipData.newRawUri(null, uri)
        return try {
            context.startActivity(intent)
            // An app may take the photo and leave the text out. Then the user can paste it.
            clipboard.setPrimaryClip(ClipData.newPlainText(null, request))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    override fun copiedText(): String? =
        clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.ifBlank { null }

    private companion object {

        const val CLAUDE_PACKAGE = "com.anthropic.claude"
        const val FILE_NAME = "meal_photo.jpg"
    }
}

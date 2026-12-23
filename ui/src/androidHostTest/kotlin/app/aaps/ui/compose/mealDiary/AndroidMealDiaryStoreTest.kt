package app.aaps.ui.compose.mealDiary

import android.content.Context
import android.graphics.Bitmap
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AndroidMealDiaryStoreTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val sut = AndroidMealDiaryStore(context)

    private fun jpeg(width: Int, height: Int): ByteArray =
        ByteArrayOutputStream().also { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    @Test
    fun textsAreKeptChangedAndRemoved() {
        assertThat(sut.readAll()).isEmpty()
        assertThat(sut.write(1, "one")).isTrue()
        assertThat(sut.write(2, "two")).isTrue()
        assertThat(sut.write(1, "changed")).isTrue()

        // Another object, as after a start of the app
        assertThat(AndroidMealDiaryStore(context).readAll()).containsExactly("changed", "two")
        assertThat(sut.read(1)).isEqualTo("changed")

        sut.delete(1)
        assertThat(sut.read(1)).isNull()
        assertThat(File(context.filesDir, "meal_diary").list()).asList().containsExactly("2.json")
    }

    @Test
    fun photosAreKeptSmaller() {
        assertThat(sut.writePhoto(1, jpeg(1500, 1000))).isTrue()

        val large = sut.photo(1, 1080)!!
        assertThat(large.width to large.height).isEqualTo(1080 to 720)
        assertThat(sut.photo(1, 256)!!.width).isIn(256..512)
        // A photo alone is not a meal
        assertThat(sut.readAll()).isEmpty()
    }

    @Test
    fun whatIsNotAPhotoIsRefused() {
        assertThat(sut.writePhoto(1, byteArrayOf(1, 2, 3))).isFalse()
        assertThat(sut.photo(1, 256)).isNull()
    }
}

package app.aaps.ui.compose.mealDiary

import androidx.compose.ui.graphics.ImageBitmap

/** The diary in memory. */
internal class FakeMealDiaryStore : MealDiaryStore {

    val texts = mutableMapOf<Long, String>()
    val photos = mutableMapOf<Long, ByteArray>()
    var works = true

    override fun readAll(): List<String> = texts.values.toList()
    override fun read(id: Long): String? = texts[id]
    override fun write(id: Long, text: String): Boolean {
        if (works) texts[id] = text
        return works
    }

    override fun writePhoto(id: Long, jpeg: ByteArray): Boolean {
        if (works) photos[id] = jpeg
        return works
    }

    override fun photo(id: Long, edge: Int): ImageBitmap? = null
    override fun delete(id: Long) {
        texts.remove(id)
        photos.remove(id)
    }
}

package app.aaps.ui.compose.mealPhoto

/** The way to the Claude app on this phone and back. */
interface MealPhotoShare {

    /** Keeps [jpeg] until the next photo, also when the system closes AAPS while the Claude app is open. */
    fun savePhoto(jpeg: ByteArray): Boolean

    /** Removes the kept photo. */
    fun deletePhoto()

    /** Opens the Claude app with the kept photo and [request]. Returns false when that is not possible. */
    fun openClaude(request: String): Boolean

    /** The copied text, or null when there is none. */
    fun copiedText(): String?
}

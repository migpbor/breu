package dev.migpbor.breu.data

/** What a source keeps of the choices of the user, all at once, as the text that is in its file. */
interface SavedChoices {
    /** The defaults when nothing was saved yet. Invalid when the file is damaged or cannot be read. */
    suspend fun saved(): DataResult<String>

    /** Whether [replace] can read [saved]. */
    fun isValid(saved: String): Boolean

    /**
     * Puts [saved], as [saved] gave it now or in an earlier version, in the place of everything, in one save. Returns
     * false when it is not valid or could not be saved, and then nothing changed.
     */
    suspend fun replace(saved: String): Boolean
}

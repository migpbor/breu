package dev.migpbor.breu.data.folders

/** Android's own files. */
internal const val STORAGE_AUTHORITY = "com.android.externalstorage.documents"

/** How the ids of documents in the internal storage start. */
private const val INTERNAL = "primary"

/** Some Android versions list the folder Documents apart. */
private const val DOCUMENTS = "home"

/**
 * The path, from the root of the internal storage, of the document [id] of [STORAGE_AUTHORITY]. Null when the document
 * is somewhere else, such as on a memory card.
 */
internal fun pathInStorage(id: String): String? {
    val path = id.substringAfter(':')
    return when (id.substringBefore(':')) {
        INTERNAL -> path
        DOCUMENTS -> "Documents/$path"
        else -> null
    }
}

/** The id of the document at [path], from the root of the internal storage. */
internal fun documentId(path: String): String = "$INTERNAL:$path"

package dev.migpbor.breu.data.folders

import android.net.Uri
import dev.migpbor.breu.data.books.FileVersion

/** The folders that every reading module uses, as Android's folder picker gave them. */
data class Folders(val koreader: Uri, val books: List<Uri>) {
    internal val all: List<Uri>
        get() = books + koreader
}

/** What a folder has in it: a file or another folder. */
class FolderEntry internal constructor(
    /** The same address that [FoldersSource.find] gives. */
    val uri: Uri,
    val name: String,
    /** Its path from the chosen folder. */
    val inside: String,
    val isFolder: Boolean,
    /** The MIME type. */
    val type: String,
    internal val version: FileVersion
)

/** What the user picks a folder for. */
enum class FolderUse { Koreader, Books }

enum class FolderState {
    Ready,

    /** Nothing in it comes from KOReader. */
    NotKoreader,

    /** It is on a memory card, or belongs to another app, such as a cloud drive. */
    NotInternal,

    /** It was deleted, renamed or moved. */
    Gone,

    /** Access was removed, or Android could not read it. */
    Unreadable
}

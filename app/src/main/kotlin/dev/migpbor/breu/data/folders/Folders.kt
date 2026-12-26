package dev.migpbor.breu.data.folders

import android.net.Uri

/** The folders that every reading module uses, as Android's folder picker gave them. */
data class Folders(val koreader: Uri, val books: List<Uri>) {
    internal val all: List<Uri>
        get() = books + koreader
}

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

package dev.migpbor.breu.data.koreader

import android.graphics.Bitmap
import android.net.Uri

/** A book that was opened in KOReader. [uri] and [type] are what [KoreaderApp.open] needs. */
data class KoreaderBook(
    val uri: Uri,
    /** The MIME type. */
    val type: String,
    /** The file name when the book does not tell its title, is not an EPUB or cannot be read by Breu. */
    val title: String,
    val author: String?,
    /** A small copy, in its own colors. */
    val cover: Bitmap?,
    val progress: BookProgress
)

/** The current book in one line. [title] is the one of its [KoreaderBook]. */
data class CurrentSummary(val title: String, val progress: BookProgress)

/** How many books a list of recent ones has, and the [KoreaderBook.title] of the first one. */
data class RecentSummary(val count: Int, val latestTitle: String)

/** What KOReader saved about the reading of a book, or why there is nothing. */
sealed interface BookProgress {
    data class Known(
        /** From 0 to 1. Null when KOReader only saved the status. */
        val fraction: Double?,
        /** Set by the reader in KOReader. The last page alone does not finish a book. */
        val status: BookStatus
    ) : BookProgress

    /** KOReader has saved nothing for this book yet. */
    data object NotSaved : BookProgress

    /** KOReader is set to keep the progress of every book in one folder of its own, which Breu does not support. */
    data object InCentralFolder : BookProgress

    /** The progress file is damaged or cannot be opened. */
    data object Unreadable : BookProgress
}

enum class BookStatus { Reading, OnHold, Finished }

package dev.migpbor.breu.data.library

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.books.FileVersion
import dev.migpbor.breu.data.books.versionOf
import dev.migpbor.breu.data.folders.FolderEntry
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.editedFileOf
import dev.migpbor.breu.data.koreader.progressFileOf
import java.io.File
import java.text.Collator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Every book of the folders that the user chose, with the progress that KOReader saved. Only reads them, on
 * [dispatcher], and keeps what it read in [folder], a private folder that only this source uses, so that a file is
 * opened again only when it changes. Create only one.
 */
class LibrarySource(
    context: Context,
    private val folders: FoldersSource,
    private val koreader: KoreaderBooksSource,
    private val epubs: EpubSource,
    folder: File,
    private val dispatcher: CoroutineDispatcher
) {
    private val resolver = context.contentResolver
    private val cache = LibraryCache(folder)

    /** One file at a time, so that two modules never open the same one twice. */
    private val reading = Mutex()

    /**
     * The books, the last opened first and then the others by title. While there are books that were never read, it gives
     * the list with their file names first and then again as they are read, in the same order, which changes only at the
     * end.
     *
     * Read each time someone starts to collect, and when the user chooses other folders. Nothing is watched, so collect
     * only while the screen is visible. Stops between two files when nobody collects any more, and goes on from there.
     *
     * Missing when no folder was chosen or there is no book. Invalid when there is no book because a folder cannot be
     * read.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val library: Flow<DataResult<Library>> = folders.chosen.transformLatest { chosen ->
        when (chosen) {
            is DataResult.Ok -> read(chosen.value)
            DataResult.Missing -> emit(DataResult.Missing)
            DataResult.Invalid -> emit(DataResult.Invalid)
        }
    }.distinctUntilChanged().flowOn(dispatcher)

    /** How many books [library] has. Opens none. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val count: Flow<DataResult<Int>> = folders.chosen.transformLatest { chosen ->
        when (chosen) {
            is DataResult.Ok -> when (val files = list(chosen.value).asResult()) {
                is DataResult.Ok -> emit(DataResult.Ok(files.value.size))
                DataResult.Missing -> emit(DataResult.Missing)
                DataResult.Invalid -> emit(DataResult.Invalid)
            }

            DataResult.Missing -> emit(DataResult.Missing)

            DataResult.Invalid -> emit(DataResult.Invalid)
        }
    }.flowOn(dispatcher)

    /** The cover if it is in memory, so that a list can draw it at once. */
    fun coverInMemory(cover: LibraryCover.Saved): Bitmap? = cache.coverInMemory(cover.id)

    /** A small copy, in its own colors. Null when it is gone from the cache, until the next read. */
    suspend fun cover(cover: LibraryCover.Saved): Bitmap? =
        coverInMemory(cover) ?: withContext(dispatcher) { cache.cover(cover.id) }

    /** Does [work] where the covers are read, for what a theme makes of one. */
    suspend fun inBackground(work: () -> Unit) = withContext(dispatcher) { work() }

    /**
     * @param progress the file where KOReader keeps the progress of the book, or null when there is no folder for it.
     * @param edited the same for what the user changed about the book.
     */
    private class BookFile(val entry: FolderEntry, val path: File, val progress: Uri?, val edited: Uri?) {
        val isEpub = entry.name.endsWith(".epub", ignoreCase = true)
    }

    /** @param complete whether every folder could be read. */
    private class Listing(val files: List<BookFile>, val complete: Boolean) {
        fun asResult(): DataResult<List<BookFile>> = when {
            files.isNotEmpty() -> DataResult.Ok(files)
            complete -> DataResult.Missing
            else -> DataResult.Invalid
        }
    }

    private suspend fun list(chosen: Folders): Listing {
        // By path, because one of the chosen folders can be inside another.
        val files = linkedMapOf<File, BookFile>()
        val seen = mutableSetOf<File>()
        var complete = true
        for (folder in chosen.books) {
            val waiting = ArrayDeque(listOf(""))
            while (waiting.isNotEmpty()) {
                val inside = waiting.removeFirst()
                val path = folders.pathOf(folder, inside)
                if (path == null || !seen.add(path)) continue
                val entries = when (val listed = folders.list(folder, inside)) {
                    is DataResult.Ok -> listed.value

                    // One that is inside was deleted in the meantime, while a chosen one may have only been moved.
                    DataResult.Missing -> {
                        if (inside.isEmpty()) complete = false
                        continue
                    }

                    DataResult.Invalid -> {
                        complete = false
                        continue
                    }
                }
                val names = entries.filter { it.isFolder }.map { it.name }.toSet()
                entries.filterNot { it.name.startsWith(".") }.forEach { entry ->
                    when {
                        entry.isFolder -> if (!entry.name.endsWith(PROGRESS_FOLDER)) waiting += entry.inside

                        entry.name.substringAfterLast('.', "").lowercase() in BOOK_TYPES -> {
                            val file = path.resolve(entry.name)
                            if (file !in files) {
                                val beside = { inside: String -> besideBook(folder, inside, names) }
                                files[file] = BookFile(
                                    entry,
                                    file,
                                    progress = beside(progressFileOf(entry.inside)),
                                    edited = beside(editedFileOf(entry.inside))
                                )
                            }
                        }
                    }
                }
            }
        }
        return Listing(files.values.toList(), complete)
    }

    /** The [file] of KOReader, or null when its folder is not among the [foldersBeside] the book. */
    private fun besideBook(folder: Uri, file: String, foldersBeside: Set<String>): Uri? {
        val beside = file.substringBeforeLast('/').substringAfterLast('/')
        return if (beside in foldersBeside) folders.documentIn(folder, file) else null
    }

    private suspend fun FlowCollector<DataResult<Library>>.read(chosen: Folders) {
        val listing = list(chosen)
        val files = when (val listed = listing.asResult()) {
            is DataResult.Ok -> listed.value
            DataResult.Missing -> return emit(DataResult.Missing)
            DataResult.Invalid -> return emit(DataResult.Invalid)
        }
        val order = koreader.readingOrder()
        val places = order.paths.map(folders::realPath).distinct().withIndex().associate { (place, path) ->
            path to
                place
        }
        val nothingSaved =
            if (order.keepsProgressInCentralFolder) BookProgress.InCentralFolder else BookProgress.NotSaved
        // Also has what the cache could not keep.
        val books = files.associateWith { cache.book(it.entry.uri, it.entry.version) }.toMutableMap()
        // What was true on the last visit, until the files say what is true now.
        val progress = files.associateWith { it.progress?.let(cache::lastProgress) }.toMutableMap()
        val edited = files.associateWith { it.edited?.let(cache::lastEdited)?.tags }.toMutableMap()

        // Only KOReader knows the tags of a file that is not an EPUB. The cache has one of these two when it was read.
        val unread = files.filter {
            !it.isEpub && it.edited?.let(cache::lastEdited) == null && it.edited != null && progress[it] == null
        }.toMutableSet()

        fun shown(file: BookFile) = file.toBook(
            books[file],
            progress[file].orWhenNotSaved(nothingSaved),
            edited[file],
            isUnread = file in unread
        )
        fun sorted() = files.map { it to shown(it) }.sortedWith(
            compareBy<Pair<BookFile, LibraryBook>> { (file, _) -> places[file.path] ?: Int.MAX_VALUE }
                .thenBy(Collator.getInstance()) { (_, book) -> book.title }
                .thenBy { (file, _) -> file.path }
        ).map { (file, _) -> file }

        val inOrder = sorted()
        suspend fun show(files: List<BookFile>) = emit(DataResult.Ok(Library(files.map(::shown))))
        try {
            show(inOrder)
            inOrder.forEach {
                progress[it] = readProgress(it)
                edited[it] = readEditedTags(it)
            }
            unread.clear()
            show(inOrder)
            var read = 0
            for (file in inOrder.filter { it.isEpub && books[it]?.tags == null }) {
                books[file] = readBook(file)
                if (++read % BOOKS_AT_ONCE == 0) {
                    cache.save()
                    show(inOrder)
                }
            }
            if (listing.complete) {
                cache.keepOnly(
                    books = files.map { it.entry.uri }.toSet(),
                    progress = files.mapNotNull { it.progress }.toSet(),
                    edited = files.mapNotNull { it.edited }.toSet()
                )
            }
        } finally {
            // Also when the user leaves before the end.
            cache.save()
        }
        show(sorted())
    }

    private fun BookProgress?.orWhenNotSaved(nothingSaved: BookProgress) =
        if (this == null || this == BookProgress.NotSaved) nothingSaved else this

    /** @param isUnread whether nothing is known yet about the tags of a file that is not an EPUB. */
    private fun BookFile.toBook(read: SavedBook?, progress: BookProgress, edited: List<String>?, isUnread: Boolean) =
        LibraryBook(
            uri = entry.uri,
            type = entry.type,
            title = read?.title ?: if (read == null && isEpub) entry.name.substringBeforeLast('.') else entry.name,
            author = read?.author,
            cover = when {
                read?.cover != null -> LibraryCover.Saved(read.cover)
                read == null && isEpub -> LibraryCover.NotRead
                else -> LibraryCover.None
            },
            progress = progress,
            tags = edited ?: if (isEpub) read?.tags else emptyList<String>().takeUnless { isUnread }
        )

    /** A book that cannot be opened now is shown as a damaged one, and the next visit tries again. */
    private suspend fun readBook(file: BookFile): SavedBook = reading.withLock {
        currentCoroutineContext().ensureActive()
        val (uri, version) = file.entry.uri to file.entry.version
        cache.book(uri, version)?.takeIf { it.tags != null }?.let { return it }
        // Finished also when the user leaves, or the same file would be opened again on the next visit.
        withContext(NonCancellable) { read(uri, version) }
    }

    private suspend fun read(uri: Uri, version: FileVersion): SavedBook =
        when (val book = epubs.bookForList(uri, COVER_WIDTH, COVER_HEIGHT)) {
            is DataResult.Ok -> cache.put(uri, version, book.value)

            DataResult.Missing, DataResult.Invalid -> SavedBook(
                version,
                title = null,
                author = null,
                cover = null,
                tags = emptyList()
            )
        }

    /** Null when KOReader saved nothing. */
    private suspend fun readProgress(file: BookFile): BookProgress? = reading.withLock {
        currentCoroutineContext().ensureActive()
        val uri = file.progress ?: return null
        val version = when (val found = versionOf(uri)) {
            is DataResult.Ok -> found.value
            DataResult.Missing -> return null
            DataResult.Invalid -> return BookProgress.Unreadable
        }
        cache.progress(uri, version)
            ?: withContext(NonCancellable) { koreader.savedProgress(uri).also { cache.put(uri, version, it) } }
    }

    /** Null when the user gave the book none in KOReader, and then the ones in the book count. */
    private suspend fun readEditedTags(file: BookFile): List<String>? = reading.withLock {
        currentCoroutineContext().ensureActive()
        val uri = file.edited ?: return null
        val version = (versionOf(uri) as? DataResult.Ok)?.value ?: return null
        val saved = cache.edited(uri, version) ?: withContext(NonCancellable) {
            SavedTags(version, koreader.editedTags(uri)).also { cache.put(uri, it) }
        }
        saved.tags
    }

    private suspend fun versionOf(uri: Uri): DataResult<FileVersion> = withContext(dispatcher) {
        try {
            resolver.versionOf(uri)?.let { DataResult.Ok(it) } ?: DataResult.Missing
        } catch (e: RuntimeException) {
            // Access was removed, or the app that owns the file failed.
            Log.w("Breu", "A file of KOReader could not be found", e)
            DataResult.Invalid
        }
    }

    private companion object {
        /** Where KOReader keeps the progress next to a book. */
        const val PROGRESS_FOLDER = ".sdr"

        /** What KOReader opens and is always a book, unlike a text or an HTML file. */
        val BOOK_TYPES =
            setOf("epub", "pdf", "djvu", "djv", "mobi", "azw", "azw3", "prc", "fb2", "cbz", "cbr", "cbt", "cb7")

        /** Of new books, before they are shown and saved. */
        const val BOOKS_AT_ONCE = 10

        /** The space for a cover, in pixels: a third of a page on a phone with three pixels per dp. */
        const val COVER_WIDTH = 240
        const val COVER_HEIGHT = 360
    }
}

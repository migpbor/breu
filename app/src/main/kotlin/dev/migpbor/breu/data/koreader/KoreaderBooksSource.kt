package dev.migpbor.breu.data.koreader

import android.content.Context
import android.net.Uri
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubBook
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.books.tagsIn
import dev.migpbor.breu.data.folders.FoldersSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The books that KOReader opened, with their progress. Reads on [dispatcher]. Create only one, so that every module
 * shares what was already read.
 */
class KoreaderBooksSource(
    context: Context,
    private val folders: FoldersSource,
    private val epubs: EpubSource,
    private val dispatcher: CoroutineDispatcher
) {
    private val resolver = context.contentResolver
    private val settings = LuaFileCache(resolver, ::settingsIn)
    private val history = LuaFileCache(resolver, ::pathsIn)
    private val progress = LuaFileCache(resolver, ::progressIn)

    /** One read at a time, so that two modules never parse the same file twice. */
    private val reading = Mutex()

    /**
     * The book that KOReader opened last. After KOReader's own guide, it is the newest book of the history.
     *
     * Read each time someone starts to collect, and when the user chooses other folders. Nothing is watched, so collect
     * only while the screen is visible, as `collectAsStateWithLifecycle` does: coming back then reads again, and opens
     * only the files that changed.
     *
     * Missing when no folder was chosen, KOReader opened no book yet, or the book was moved, deleted or is outside the
     * chosen folders, which [isCurrentOutside] tells apart. Invalid when KOReader's settings are damaged or a folder
     * cannot be read, and after the guide also when the history is damaged.
     */
    val current: Flow<DataResult<KoreaderBook>> =
        folders.chosen.map { reading.withLock { readCurrent(::read) } }.flowOn(dispatcher)

    /** The [current] book without its cover, which is not decoded. Read when it is, with the same results. */
    val currentSummary: Flow<DataResult<CurrentSummary>> =
        folders.chosen.map {
            reading.withLock {
                readCurrent { uri, path, settings ->
                    titleOf(uri, path).then { DataResult.Ok(CurrentSummary(it, progressOf(path, settings))) }
                }
            }
        }.flowOn(dispatcher)

    /** Whether KOReader opened a book last that is in none of the chosen folders. */
    suspend fun isCurrentOutside(): Boolean = withContext(dispatcher) {
        reading.withLock {
            val path = readSettings().then { currentPath(it) }
            path is DataResult.Ok && folders.isOutside(path.value)
        }
    }

    /** Whether KOReader's history has a book, besides the [current] one, that is in none of the chosen folders. */
    suspend fun isAnyRecentOutside(): Boolean = withContext(dispatcher) {
        reading.withLock {
            val current = (readSettings().then { currentPath(it) } as? DataResult.Ok)?.value
            (readHistory() as? DataResult.Ok)?.value.orEmpty().any { it != current && folders.isOutside(it) }
        }
    }

    /**
     * The last [count] books of KOReader's history, or fewer when it has no more, in KOReader's order: the newest first.
     * Without the [current] one and KOReader's own guide, and without those that were moved, deleted or are outside the
     * chosen folders.
     *
     * Read when [current] is. Missing when no book is left. Invalid when KOReader's settings or history are damaged, or
     * when no book is left because a folder cannot be read.
     */
    fun recent(count: Int): Flow<DataResult<List<KoreaderBook>>> =
        folders.chosen.map { readRecent(count, ::read) }.flowOn(dispatcher)

    /**
     * What [recent] has, without opening more than the latest book and without decoding a cover. Read when it is, with
     * the same results.
     */
    fun recentSummary(count: Int): Flow<DataResult<RecentSummary>> = folders.chosen.map {
        var latest: String? = null
        readRecent(count) { uri, path, _ ->
            if (latest != null) return@readRecent DataResult.Ok(Unit)
            titleOf(uri, path).then {
                latest = it
                DataResult.Ok(Unit)
            }
        }.then { DataResult.Ok(RecentSummary(it.size, latest.orEmpty())) }
    }.flowOn(dispatcher)

    /**
     * What KOReader knows about the order and the progress of its books. What cannot be read counts as empty, because a
     * list of files does not need it.
     */
    internal suspend fun readingOrder(): ReadingOrder = reading.withLock {
        val settings = (readSettings() as? DataResult.Ok)?.value
        val history = (readHistory() as? DataResult.Ok)?.value.orEmpty()
        val last = settings?.lastFile?.takeUnless(::isKoreaderGuide)
        ReadingOrder(listOfNotNull(last) + history, settings?.keepsProgressInCentralFolder == true)
    }

    /** What the [file] beside a book says, which the caller keeps: with many books they do not fit in [progress]. */
    internal suspend fun savedProgress(file: Uri): BookProgress = withContext(dispatcher) {
        when (val saved = LuaFileCache(resolver, ::progressIn).read(file)) {
            is DataResult.Ok -> saved.value
            DataResult.Missing -> BookProgress.NotSaved
            DataResult.Invalid -> BookProgress.Unreadable
        }
    }

    /**
     * The tags that the user gave a book in KOReader, from the [file] beside it. Null when there are none of them, and
     * empty when the user took all away. The caller keeps them.
     */
    internal suspend fun editedTags(file: Uri): List<String>? = withContext(dispatcher) {
        (LuaFileCache(resolver, ::editedTagsIn).read(file) as? DataResult.Ok)?.value
    }

    private suspend fun readSettings() = folders.findInKoreader(SETTINGS_FILE).then(settings::read)

    /** The paths of the books, without KOReader's own guide. */
    private suspend fun readHistory(): DataResult<List<String>> =
        folders.findInKoreader(HISTORY_FILE).then(history::read).then { paths ->
            DataResult.Ok(paths.filterNot(::isKoreaderGuide))
        }

    private suspend fun <T> readCurrent(read: ReadBook<T>): DataResult<T> = readSettings().then { settings ->
        currentPath(settings).then { path -> folders.find(path).then { read(it, path, settings) } }
    }

    private suspend fun currentPath(settings: ReaderSettings): DataResult<String> {
        val last = settings.lastFile ?: return DataResult.Missing
        // The history is only opened when it is needed.
        val books = if (isKoreaderGuide(last)) readHistory() else DataResult.Ok(listOf(last))
        return books.then { paths -> paths.firstOrNull()?.let { DataResult.Ok(it) } ?: DataResult.Missing }
    }

    /** Holds [reading] for one book at a time, so that the current book never waits for the whole list. */
    private suspend fun <T> readRecent(count: Int, read: ReadBook<T>): DataResult<List<T>> {
        val settings = when (val read = reading.withLock { readSettings() }) {
            is DataResult.Ok -> read.value
            DataResult.Missing -> ReaderSettings(lastFile = null, keepsProgressInCentralFolder = false)
            DataResult.Invalid -> return DataResult.Invalid
        }
        return reading.withLock { readHistory() }.then { paths ->
            // Compares documents, because one file can have two paths.
            val seen = mutableSetOf<Uri>()
            val current = settings.lastFile?.let { if (isKoreaderGuide(it)) paths.firstOrNull() else it }
            current?.let { (folders.find(it) as? DataResult.Ok)?.value }?.let(seen::add)
            val books = mutableListOf<T>()
            var unreadable = false
            for (path in paths) {
                if (books.size == count) break
                val book = folders.find(path).then { uri ->
                    if (seen.add(uri)) reading.withLock { read(uri, path, settings) } else DataResult.Missing
                }
                when (book) {
                    is DataResult.Ok -> books += book.value
                    DataResult.Missing -> Unit
                    DataResult.Invalid -> unreadable = true
                }
            }
            when {
                books.isNotEmpty() -> DataResult.Ok(books)
                unreadable -> DataResult.Invalid
                else -> DataResult.Missing
            }
        }
    }

    /** The book in the document [uri], which KOReader knows by its [path]. */
    private suspend fun read(uri: Uri, path: String, settings: ReaderSettings): DataResult<KoreaderBook> {
        val content = if (isEpub(path)) epubs.book(uri) else DataResult.Invalid
        // A book that Breu cannot read may still open in KOReader, so only one that is gone is left out.
        if (content == DataResult.Missing) return DataResult.Missing
        val epub: EpubBook? = (content as? DataResult.Ok)?.value
        return DataResult.Ok(
            KoreaderBook(
                uri = uri,
                type = resolver.getType(uri) ?: UNKNOWN_TYPE,
                title = epub?.title ?: fileNameOf(path),
                author = epub?.author,
                cover = epub?.cover,
                progress = progressOf(path, settings)
            )
        )
    }

    /** The title that [read] gives the same book. */
    private suspend fun titleOf(uri: Uri, path: String): DataResult<String> =
        when (val title = if (isEpub(path)) epubs.title(uri) else DataResult.Invalid) {
            is DataResult.Ok -> DataResult.Ok(title.value ?: fileNameOf(path))
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Ok(fileNameOf(path))
        }

    private fun isEpub(path: String) = path.endsWith(".epub", ignoreCase = true)

    private fun fileNameOf(path: String) = path.substringAfterLast('/')

    private suspend fun progressOf(path: String, settings: ReaderSettings): BookProgress =
        when (val saved = folders.find(progressFileOf(path)).then(progress::read)) {
            is DataResult.Ok -> saved.value

            // A file next to the book counts whatever the settings say, because KOReader removes it when it moves.
            DataResult.Missing ->
                if (settings.keepsProgressInCentralFolder) BookProgress.InCentralFolder else BookProgress.NotSaved

            DataResult.Invalid -> BookProgress.Unreadable
        }

    private companion object {
        const val SETTINGS_FILE = "settings.reader.lua"
        const val HISTORY_FILE = "history.lua"

        /** Android's own type for a file that it does not know. */
        const val UNKNOWN_TYPE = "application/octet-stream"
    }
}

/**
 * @param paths of the books that were opened, the last one first, as KOReader wrote them. One can be there twice.
 * @param keepsProgressInCentralFolder whether a book without a progress file may have its progress somewhere else.
 */
internal class ReadingOrder(val paths: List<String>, val keepsProgressInCentralFolder: Boolean)

/** Reads what is needed of the book in a document, which KOReader knows by its path. */
private typealias ReadBook<T> = suspend (uri: Uri, path: String, settings: ReaderSettings) -> DataResult<T>

private inline fun <T, R> DataResult<T>.then(read: (T) -> DataResult<R>): DataResult<R> = when (this) {
    is DataResult.Ok -> read(value)
    DataResult.Missing -> DataResult.Missing
    DataResult.Invalid -> DataResult.Invalid
}

private class ReaderSettings(val lastFile: String?, val keepsProgressInCentralFolder: Boolean)

private fun settingsIn(file: LuaData.Table): DataResult<ReaderSettings> = DataResult.Ok(
    ReaderSettings(
        lastFile = (file.fields["lastfile"] as? LuaData.Text)?.value,
        // `docsettings` and `hashdocsettings`. The third value, `doc`, is the folder of the book, as when none is set.
        keepsProgressInCentralFolder =
            (file.fields["document_metadata_folder"] as? LuaData.Text)?.value in setOf("dir", "hash")
    )
)

/** The path of each book, in order. An entry without one is left out. Invalid when no entry has one. */
private fun pathsIn(file: LuaData.Table): DataResult<List<String>> {
    val paths = file.items.mapNotNull { ((it as? LuaData.Table)?.fields?.get("file") as? LuaData.Text)?.value }
    return if (paths.isEmpty() && file.items.isNotEmpty()) DataResult.Invalid else DataResult.Ok(paths)
}

/**
 * Whether [path] is the guide that KOReader writes for itself and opens on its first start, in any language and version:
 * `koreader/help/quickstart-en-v2026.07.1.html`. Both the folder and the name must match, because an HTML file may be a
 * book of the user.
 */
internal fun isKoreaderGuide(path: String): Boolean = KOREADER_GUIDE.containsMatchIn(path)

private val KOREADER_GUIDE = Regex("""/koreader/help/quickstart-[^/]*\.html$""")

/** Missing when the file has neither a percentage nor a status. */
private fun progressIn(file: LuaData.Table): DataResult<BookProgress> {
    val fraction = (file.fields["percent_finished"] as? LuaData.Number)?.value?.takeIf { it.isFinite() }
    val status = ((file.fields["summary"] as? LuaData.Table)?.fields?.get("status") as? LuaData.Text)?.value
    if (fraction == null && status == null) return DataResult.Missing
    return DataResult.Ok(
        BookProgress.Known(
            fraction = fraction?.coerceIn(0.0, 1.0),
            status = when (status) {
                "complete" -> BookStatus.Finished
                "abandoned" -> BookStatus.OnHold
                else -> BookStatus.Reading
            }
        )
    )
}

/** Missing when the user changed something else of the book. KOReader puts each tag in a line of its own. */
private fun editedTagsIn(file: LuaData.Table): DataResult<List<String>> {
    val edited = (file.fields["custom_props"] as? LuaData.Table)?.fields?.get("keywords") as? LuaData.Text
    return if (edited == null) DataResult.Missing else DataResult.Ok(tagsIn(edited.value.lines()))
}

/** Where KOReader keeps the progress next to the book: `Name.sdr/metadata.epub.lua` for `Name.epub`. */
internal fun progressFileOf(book: String): String =
    "${book.substringBeforeLast('.')}.sdr/metadata.${book.substringAfterLast('.', missingDelimiterValue = "_")}.lua"

/** Where KOReader keeps what the user changed about the book, next to the progress. */
internal fun editedFileOf(book: String): String = "${progressFileOf(book).substringBeforeLast('/')}/custom_metadata.lua"

package dev.migpbor.breu.data.koreader

import android.content.Context
import android.net.Uri
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubBook
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.folders.FoldersSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
     * The book that KOReader opened last.
     *
     * Read each time someone starts to collect, and when the user chooses other folders. Nothing is watched, so collect
     * only while the screen is visible, as `collectAsStateWithLifecycle` does: coming back then reads again, and opens
     * only the files that changed.
     *
     * Missing when no folder was chosen, KOReader opened no book yet, or the book was moved, deleted or is outside the
     * chosen folders. Invalid when KOReader's settings are damaged or a folder cannot be read.
     */
    val current: Flow<DataResult<KoreaderBook>> =
        folders.chosen.map { reading.withLock { readCurrent() } }.flowOn(dispatcher)

    /**
     * The last [count] books of KOReader's history, or fewer when it has no more, in KOReader's order: the newest first.
     * Without the [current] one, and without those that were moved, deleted or are outside the chosen folders.
     *
     * Read when [current] is. Missing when no book is left. Invalid when KOReader's settings or history are damaged, or
     * when no book is left because a folder cannot be read.
     */
    fun recent(count: Int): Flow<DataResult<List<KoreaderBook>>> =
        folders.chosen.map { readRecent(count) }.flowOn(dispatcher)

    private suspend fun readSettings() = folders.findInKoreader(SETTINGS_FILE).then(settings::read)

    private suspend fun readCurrent(): DataResult<KoreaderBook> = readSettings().then { settings ->
        val path = settings.lastFile ?: return@then DataResult.Missing
        folders.find(path).then { read(it, path, settings) }
    }

    /** Holds [reading] for one book at a time, so that the current book never waits for the whole list. */
    private suspend fun readRecent(count: Int): DataResult<List<KoreaderBook>> {
        val settings = when (val read = reading.withLock { readSettings() }) {
            is DataResult.Ok -> read.value
            DataResult.Missing -> ReaderSettings(lastFile = null, keepsProgressInCentralFolder = false)
            DataResult.Invalid -> return DataResult.Invalid
        }
        return reading.withLock { folders.findInKoreader(HISTORY_FILE).then(history::read) }.then { paths ->
            // Compares documents, because one file can have two paths.
            val seen = mutableSetOf<Uri>()
            settings.lastFile?.let { (folders.find(it) as? DataResult.Ok)?.value }?.let(seen::add)
            val books = mutableListOf<KoreaderBook>()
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
        val content = if (path.endsWith(".epub", ignoreCase = true)) epubs.book(uri) else DataResult.Invalid
        // A book that Breu cannot read may still open in KOReader, so only one that is gone is left out.
        if (content == DataResult.Missing) return DataResult.Missing
        val epub: EpubBook? = (content as? DataResult.Ok)?.value
        return DataResult.Ok(
            KoreaderBook(
                uri = uri,
                type = resolver.getType(uri) ?: UNKNOWN_TYPE,
                title = epub?.title ?: path.substringAfterLast('/'),
                author = epub?.author,
                cover = epub?.cover,
                progress = progressOf(path, settings)
            )
        )
    }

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

/** Where KOReader keeps the progress next to the book: `Name.sdr/metadata.epub.lua` for `Name.epub`. */
internal fun progressFileOf(book: String): String =
    "${book.substringBeforeLast('.')}.sdr/metadata.${book.substringAfterLast('.', missingDelimiterValue = "_")}.lua"

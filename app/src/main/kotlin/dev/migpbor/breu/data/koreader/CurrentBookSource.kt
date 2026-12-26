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
 * The book that KOReader opened last, with its progress. Reads on [dispatcher]. Create only one, so that every module
 * shares what was already read.
 */
class CurrentBookSource(
    context: Context,
    private val folders: FoldersSource,
    private val epubs: EpubSource,
    dispatcher: CoroutineDispatcher
) {
    private val resolver = context.contentResolver
    private val settings = LuaFileCache(resolver, ::settingsIn)
    private val progress = LuaFileCache(resolver, ::progressIn)

    /** One read at a time, so that two modules never parse the same file twice. */
    private val reading = Mutex()

    /**
     * Read each time someone starts to collect, and when the user chooses other folders. Nothing is watched, so collect
     * only while the screen is visible, as `collectAsStateWithLifecycle` does: coming back then reads again, and opens
     * only the files that changed.
     *
     * Missing when no folder was chosen, KOReader opened no book yet, or the book was moved, deleted or is outside the
     * chosen folders. Invalid when KOReader's settings are damaged or a folder cannot be read.
     */
    val book: Flow<DataResult<CurrentBook>> = folders.chosen.map { reading.withLock { read() } }.flowOn(dispatcher)

    private suspend fun read(): DataResult<CurrentBook> =
        when (val found = folders.findInKoreader(SETTINGS_FILE).then(settings::read)) {
            is DataResult.Ok -> read(found.value)
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }

    private suspend fun read(settings: ReaderSettings): DataResult<CurrentBook> {
        val path = settings.lastFile ?: return DataResult.Missing
        return folders.find(path).then { uri ->
            val content = if (path.endsWith(".epub", ignoreCase = true)) epubs.book(uri) else DataResult.Invalid
            // A book that Breu cannot read may still open in KOReader, so only one that is gone is left out.
            if (content == DataResult.Missing) return@then DataResult.Missing
            val epub: EpubBook? = (content as? DataResult.Ok)?.value
            DataResult.Ok(
                CurrentBook(
                    uri = uri,
                    type = resolver.getType(uri) ?: UNKNOWN_TYPE,
                    title = epub?.title ?: path.substringAfterLast('/'),
                    author = epub?.author,
                    cover = epub?.cover,
                    progress = progressOf(path, settings)
                )
            )
        }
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

        /** Android's own type for a file that it does not know. */
        const val UNKNOWN_TYPE = "application/octet-stream"
    }
}

private suspend fun <T> DataResult<Uri>.then(read: suspend (Uri) -> DataResult<T>): DataResult<T> = when (this) {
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

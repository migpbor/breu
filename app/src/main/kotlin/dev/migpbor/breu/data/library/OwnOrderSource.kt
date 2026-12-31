package dev.migpbor.breu.data.library

import android.net.Uri
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** The books in the order of the user, by their [placeKey]. Also has books that are not in the folders now. */
data class BookPlaces(private val keys: List<String>) {
    private val places = keys.withIndex().associate { (place, key) -> key to place }

    /** Null for a book that has no place yet. */
    fun of(book: LibraryBook): Int? = places[book.uri.placeKey]
}

/**
 * The order in which the user puts the books, saved in [file]. Every library shows the same one, and it stays while
 * another order is chosen. Reads and writes in [scope]. Create only one per file.
 */
class OwnOrderSource(file: File, private val scope: CoroutineScope) : SavedChoices {
    private val file = JsonFile(file, scope, SavedOrder.serializer(), default = SavedOrder(), ifDamaged = Damaged)

    /** Saves the changes in the order the user made them. */
    private val changes = Mutex()

    /** Missing until the order is used for the first time. Invalid while the file is damaged, until the next [move]. */
    val places: Flow<DataResult<BookPlaces>> = this.file.results.map { saved ->
        when (saved) {
            is DataResult.Ok -> saved.value.books?.let { DataResult.Ok(BookPlaces(it)) } ?: DataResult.Missing
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }
    }.distinctUntilChanged()

    /**
     * Gives a place at the end to each of [books] that has none, in their order, which the first time is all of them. The
     * places of the books that are gone stay, up to [KEPT_PLACES], and then the first ones that left lose theirs.
     *
     * Only the user replaces a damaged file, so then this changes nothing.
     *
     * @param books the whole library.
     */
    suspend fun keepUp(books: List<LibraryBook>): Boolean = changes.withLock {
        file.update { saved -> if (saved === Damaged) saved else saved.keepingUp(books.map { it.uri.placeKey }) }
    }

    /**
     * Puts [book] where it is in [books]. Starts at once in the thread of the caller, so that the moves line up in the
     * order of the calls, and goes on when the screen is left. Gives false when it could not be saved.
     *
     * @param books the whole library, as it is after the move.
     */
    fun move(book: LibraryBook, books: List<LibraryBook>): Deferred<Boolean> =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            changes.withLock { file.update { it.moving(book.uri.placeKey, books.map { book -> book.uri.placeKey }) } }
        }

    /** With every move that was made before. */
    override suspend fun saved(): DataResult<String> = changes.withLock { file.saved() }

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = changes.withLock { file.replace(saved) }

    internal companion object {
        const val KEPT_PLACES = 1_000

        /** Told apart from an order that was never used, which is equal to it. */
        private val Damaged = SavedOrder()
    }
}

/**
 * The names never change once released.
 *
 * @param books null until the order is used for the first time.
 * @param gone those of [books] that were not in the folders the last time, the first one to leave first.
 */
@Serializable
private data class SavedOrder(val books: List<String>? = null, val gone: List<String> = emptyList()) {
    fun keepingUp(present: List<String>): SavedOrder {
        val all = withAll(present)
        val here = present.toSet()
        val left = (gone + all).distinct().filter { it !in here }
        val kept = left.takeLast(OwnOrderSource.KEPT_PLACES)
        val lost = left.dropLast(kept.size).toSet()
        val next = SavedOrder(all.filter { it !in lost }, kept)
        // The same object, so that nothing is saved.
        return if (next == this) this else next
    }

    /** The moved book stops right before the one below it, so a book that is gone stays after the one that was above it. */
    fun moving(key: String, present: List<String>): SavedOrder {
        val all = withAll(present)
        val others = all - key
        val place = present.indexOf(key)
        val above = others.indexOf(present.getOrNull(place - 1))
        val below = others.indexOf(present.getOrNull(place + 1))
        val to = if (below < 0) above + 1 else below
        val next = copy(books = others.toMutableList().apply { add(to, key) })
        return if (next == this) this else next
    }

    private fun withAll(present: List<String>): List<String> = (books.orEmpty() + present).distinct()
}

/**
 * The path of the book in the storage, without the chosen folder through which it was found, so that choosing the folder
 * above it changes no place.
 */
private val Uri.placeKey: String
    get() = pathSegments.takeIf { it.size == 4 && it[0] == "tree" && it[2] == "document" }?.get(3) ?: toString()

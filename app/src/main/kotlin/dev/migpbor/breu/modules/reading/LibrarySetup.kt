package dev.migpbor.breu.modules.reading

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.LongOrderedRows
import dev.migpbor.breu.core.edit.LongRow
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.library.BookOrganizer
import dev.migpbor.breu.data.library.BookPlaces
import dev.migpbor.breu.data.library.Library
import dev.migpbor.breu.data.library.OwnOrderSource
import kotlinx.coroutines.CompletableDeferred

/** The [folders], as in every reading module, and the screen where the user puts the books in order. */
internal class LibrarySetup(
    private val folders: FoldersSetup,
    private val states: LastKnown<ReadingState<Library>>,
    private val places: LastKnown<DataResult<BookPlaces>>,
    private val ownOrder: OwnOrderSource
) : ModuleSetup by folders {
    override fun titleOf(session: SetupSession): Int =
        if (session.changesOrder) R.string.library_change_order else folders.titleOf(session)

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) =
        if (session.changesOrder) Books(session.settings, modifier) else folders.Content(session, modifier)

    /** Every book, whatever the library leaves out. */
    @Composable
    private fun Books(settings: ModuleSettings, modifier: Modifier) {
        val state = states.value()
        val saved = places.value()
        if (state == null || saved == null) return Loading(modifier)
        if (state !is ReadingState.Ready) return SmallText(stringResource(R.string.library_none_here), modifier)
        val own = Organization.ownOrder(settings, saved)
        val books = remember(state, own) { BookOrganizer(state.value.books, own).inOwnOrder() }
        val rows = remember(books) {
            books.map { LongRow(it.uri.toString(), it.title, it.author?.takeIf(String::isNotBlank)) }
        }
        LongOrderedRows(
            rows = rows,
            hint = stringResource(R.string.library_change_order_hint),
            onMove = { id, ids ->
                val byId = books.associateBy { it.uri.toString() }
                // One that left the folders under the finger has nowhere to go.
                byId[id]?.let { ownOrder.move(it, ids.mapNotNull(byId::get)) } ?: CompletableDeferred(true)
            },
            modifier = modifier
        )
    }

    companion object {
        /** Only in the draft. There for the order of the books, and not for the folders. */
        private val orderAnswer = SetupAnswer(key = "order")

        val changeOrder =
            SetupEntry(R.string.library_change_order, draft = ModuleSettings().with(orderAnswer, ""))

        private val SetupSession.changesOrder
            get() = draft[orderAnswer] != null
    }
}

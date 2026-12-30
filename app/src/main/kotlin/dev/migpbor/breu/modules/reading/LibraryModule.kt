package dev.migpbor.breu.modules.reading

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalChangeSettings
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalStartSetupEntry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.library.BookOrder
import dev.migpbor.breu.data.library.BookOrganizer
import dev.migpbor.breu.data.library.LibraryBook
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.ui.settings.labelOf
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CoverWork
import dev.migpbor.breu.ui.theme.isBookRead
import dev.migpbor.breu.ui.theme.lineBelow
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.toPageEdges

/** Every book of the chosen folders, in covers or in a list. A tap opens one in KOReader, where the reader left it. */
class LibraryModule(
    folders: FoldersSource,
    private val library: LibrarySource,
    private val ownOrder: OwnOrderSource,
    private val koreader: KoreaderApp
) : BreuModule {
    override val id = "library"
    override val name = R.string.library
    override val description = R.string.library_description
    override val settings = listOf(view, Organization.bookOrder, Organization.separateBy, coverColor)

    /** The title, the filters and a row of covers. */
    override val sizes = ModuleSizes(minimum = ModuleSize(15), default = ModuleSize(PAGE_ROWS))

    /** A list that fills its page, as the app list. */
    override val neverCloses = true

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    private val states = LastKnown(readingStates(koreader, folders, library.library, isOutside = { true }))
    private val places = LastKnown(ownOrder.places)
    override val setup: ModuleSetup = LibrarySetup(FoldersSetup(folders), states, places, ownOrder)
    private val summaries = LastKnown(readingStates(koreader, folders, library.count, isOutside = { true }))

    private val coverWork = CoverWork(library::inBackground)

    /** It has every book of the folders, so without one the answer is always in them. */
    private val texts =
        ReadingTexts(unreadable = R.string.library_unreadable, notInFolders = R.string.library_empty)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val inList = settings[view] == LIST_ID
        val change = LocalChangeSettings.current
        val known = states.last
        val saved = Organization.of(settings)
        val knownPlaces = places.value()
        val own = Organization.ownOrder(settings, knownPlaces)
        val organizer =
            remember(known, own) { (known as? ReadingState.Ready)?.value?.let { BookOrganizer(it.books, own) } }
        val waitsForOrder = saved.order == BookOrder.Own && knownPlaces == null
        LaunchedEffect(organizer, saved.order, waitsForOrder) {
            if (saved.order == BookOrder.Own && !waitsForOrder) organizer?.let { ownOrder.keepUp(it.inOwnOrder()) }
        }
        val organization = saved.copy(filter = organizer?.filterInUse(saved.filter) ?: saved.filter)
        // Without books there is nothing to organize.
        val canOrganize = known == null || organizer != null
        val startAt = LocalStartSetupEntry.current
        var organizing by remember { mutableStateOf(false) }
        var titlePlace by remember { mutableStateOf(IntRect.Zero) }
        ReadingContent(
            states = states,
            koreader = koreader,
            texts = texts,
            // The title is there at once, also while the books are read.
            frame = { content ->
                Column(modifier.fillMaxHeight()) {
                    LibraryTitle(
                        inList,
                        onChangeView = { change { it.with(view, if (inList) COVERS_ID else LIST_ID) } },
                        filter = organization.filter.takeIf { canOrganize },
                        onOrganize = { organizing = true },
                        modifier = Modifier.onGloballyPositioned { titlePlace = it.boundsInWindow().roundToIntRect() }
                    )
                    content()
                    if (organizing && canOrganize) {
                        OrganizePanel(
                            organizer = organizer,
                            chosen = organization,
                            title = { titlePlace },
                            onChange = { choice -> change { choice(Organization.of(it)).saveIn(it) } },
                            onChangeOrder = {
                                organizing = false
                                startAt(LibrarySetup.changeOrder)
                            },
                            onClose = { organizing = false }
                        )
                    }
                }
            }
        ) { shown, _ ->
            // The other books can still open, so what went wrong with a tap does not take their place.
            var problem by remember { mutableStateOf<Int?>(null) }
            if (organizer == null || waitsForOrder) return@ReadingContent
            Books(
                books = shown.books,
                organizer = organizer,
                organization = organization,
                inList = inList,
                covers = Covers(library, coverPolicy(inColor = settings[coverColor]), coverWork),
                problem = problem,
                onOpen = { book ->
                    problem = when (koreader.open(book.uri, book.type)) {
                        is DataResult.Ok -> null
                        DataResult.Missing -> R.string.koreader_missing
                        DataResult.Invalid -> R.string.library_book_not_opened
                    }
                }
            )
        }
    }

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.library_covers_color, coverColor, settings)

    @Composable
    override fun valueOf(settings: ModuleSettings): String = view.labelOf(settings[view])

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = readingSummary(
        states = summaries,
        texts = texts
    ) { count -> ModuleSummary.Line(pluralStringResource(R.plurals.library_summary, count, count)) }

    companion object {
        private const val COVERS_ID = "covers"
        private const val LIST_ID = "list"

        /** Has battery impact because covers in color cost more on an OLED screen. */
        val view = Setting.Choice(
            key = "view",
            label = R.string.library_view,
            default = COVERS_ID,
            batteryImpact = true,
            options = listOf(
                Setting.Option(COVERS_ID, R.string.library_covers),
                Setting.Option(LIST_ID, R.string.library_list)
            ),
            note = R.string.library_view_note
        )

        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.covers_color, default = true, batteryImpact = true)
    }
}

/** What a book is for its reader. The [label] is the filter that shows only these, and their heading in the list. */
internal enum class ReadingStage(@param:StringRes val label: Int) {
    Reading(R.string.library_reading),
    NotRead(R.string.library_not_read),
    Read(R.string.library_read)
}

/** A book on hold is still being read, and so is one whose progress was saved but cannot be read. */
internal val BookProgress.stage: ReadingStage
    get() = when (this) {
        is BookProgress.Known ->
            if (isBookRead(fraction, status == BookStatus.Finished)) ReadingStage.Read else ReadingStage.Reading

        BookProgress.Unreadable -> ReadingStage.Reading

        BookProgress.NotSaved, BookProgress.InCentralFolder -> ReadingStage.NotRead
    }

/**
 * @param organization with the filter that is in use.
 * @param problem what went wrong with the last tap, or null.
 */
@Composable
private fun Books(
    books: List<LibraryBook>,
    organizer: BookOrganizer,
    organization: Organization,
    inList: Boolean,
    covers: Covers,
    @StringRes problem: Int?,
    onOpen: (LibraryBook) -> Unit
) = Column(
    // The list of slats begins at a line right below what is above it.
    verticalArrangement = Arrangement.spacedBy(if (modulesAreSlats) 0.dp else BreuTheme.spacing.small)
) {
    // Null shows every book.
    var stage by rememberSaveable { mutableStateOf<ReadingStage?>(null) }
    LibraryFilters(stage, onChoose = { stage = it })
    // Once for the whole library, because the reason is the same for every book.
    if (books.any { it.progress == BookProgress.InCentralFolder }) {
        SmallText(stringResource(R.string.progress_in_central_folder))
    }
    problem?.let {
        // The other one is about KOReader, and not about the folders.
        if (it == R.string.library_book_not_opened) SetupLine(stringResource(it)) else SmallText(stringResource(it))
    }
    if (modulesAreSlats) Spacer(Modifier.fillMaxWidth().height(BreuTheme.spacing.small).toPageEdges().lineBelow())
    val (order, separation, filter) = organization
    val shown = remember(organizer, books, stage, order, filter) {
        organizer.shown(if (stage == null) books else books.filter { it.progress.stage == stage }, order, filter)
    }
    val slats = modulesAreSlats
    val groups = remember(organizer, shown, separation, filter, stage, inList, slats) {
        val sections = organizer.sections(shown, separation, filter)
        when {
            sections.isNotEmpty() -> sections.toGroups(separation)

            stage != null || !inList -> shown.together()

            // The same order, but a heading would be a slat without a book.
            slats -> shown.sortedBy { it.progress.stage }.together()

            else -> shown.groupedByStage()
        }
    }
    // Each of them starts at the top.
    val view = "$stage $organization"
    when {
        shown.isEmpty() ->
            SmallText(stringResource(R.string.library_none_here), Modifier.padding(vertical = BreuTheme.spacing.small))

        inList && slats -> BookSlats(groups, view, covers, onOpen)

        inList -> BookList(groups, view, covers, onOpen)

        else -> CoverGrid(groups, view, covers, onOpen)
    }
}

@Composable
internal fun Modifier.opensBook(onOpen: () -> Unit) = combinedClickable(
    onClickLabel = stringResource(R.string.open_in_koreader),
    role = Role.Button,
    onLongClickLabel = stringResource(R.string.open_menu),
    // The books fill the page, whose long press they must not take.
    onLongClick = LocalPressMenu.current::open,
    onClick = onOpen
)

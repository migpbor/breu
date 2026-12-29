package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.canDelete
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.core.module.reorderingPages
import dev.migpbor.breu.core.module.startingAt
import dev.migpbor.breu.core.nav.automaticLabel
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.OpenEntryHeight
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * The pages of the layout: their list, the screen of one page with what can be done with it, and the question before
 * deleting it.
 *
 * @param back the name of the screen that [onClose] goes to.
 * @param openPageId the page whose screen is open, or null for the list.
 * @param onOpenPage opens the screen of a page, or the list with null.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 * @param onDeletePage deletes a page and offers to undo it.
 * @param onEditPage opens the editor of a page.
 */
@Composable
fun PagesScreen(
    layout: Layout,
    registry: ModuleRegistry,
    back: String,
    openPageId: String?,
    onOpenPage: (pageId: String?) -> Unit,
    saveFailures: Int,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onDeletePage: (pageId: String) -> Unit,
    onEditPage: (pageId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) = ScreenFrame(saveFailures, modifier) {
    // Kept here, so that leaving a page returns to its row.
    val scroll = rememberScrollState()
    val index = layout.pages.indexOfFirst { it.id == openPageId }
    val page = layout.pages.getOrNull(index)
    if (page == null) {
        // Only in the list: opening a page before the new one is saved cancels that it opens.
        val newPage = rememberNewPage(layout, onChange, onEditPage)
        ScreenColumn(scroll) {
            BackHandler(onBack = onClose)
            PageList(
                layout = layout,
                back = back,
                onBack = onClose,
                onReorder = { ids, onFailed -> onChange({ it.reorderingPages(ids) }, onFailed) },
                onOpen = onOpenPage,
                onAdd = newPage,
                onNavigationChange = { style -> onChange({ it.copy(navigation = style) }, {}) }
            )
        }
    } else {
        key(page.id) {
            PageSteps(
                layout = layout,
                registry = registry,
                index = index,
                onChange = onChange,
                onDelete = {
                    onOpenPage(null)
                    onDeletePage(page.id)
                },
                onEdit = { onEditPage(page.id) },
                onBack = { onOpenPage(null) }
            )
        }
    }
}

private enum class PageStep { Page, Name, Delete }

/** The screen of one page, and the ones for its name and for the question before deleting it. */
@Composable
private fun PageSteps(
    layout: Layout,
    registry: ModuleRegistry,
    index: Int,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit
) {
    val page = layout.pages[index]
    var step by rememberSaveable { mutableStateOf(PageStep.Page) }
    val toThePage = { step = PageStep.Page }
    when (step) {
        PageStep.Page -> ScreenColumn {
            BackHandler(onBack = onBack)
            PageOverview(
                page = page,
                index = index,
                modules = registry.resolve(page).map { stringResource(it.module.name) },
                isStart = index == layout.startIndex,
                onEdit = onEdit,
                onRename = { step = PageStep.Name },
                onStart = { onChange({ it.startingAt(page.id) }, {}) },
                onDelete = when {
                    !layout.canDelete(page.id) -> null
                    page.modules.isEmpty() -> onDelete
                    else -> ({ step = PageStep.Delete })
                },
                onBack = onBack
            )
        }

        PageStep.Name -> ScreenColumn {
            BackHandler(onBack = toThePage)
            PageNameForm(
                page = page,
                index = index,
                onRename = { name -> onChange({ it.renaming(page.id, name) }, {}) },
                onDone = toThePage
            )
        }

        PageStep.Delete -> ScreenColumn {
            BackHandler(onBack = toThePage)
            DeletePageQuestion(
                page = page,
                index = index,
                unknownModules = page.modules.count { registry.find(it.moduleId) == null },
                onDelete = onDelete,
                onCancel = toThePage
            )
        }
    }
}

/**
 * Every page, in order, and how the user goes from one to another.
 *
 * @param onReorder saves the order, and calls the second argument if it could not be saved.
 */
@Composable
private fun PageList(
    layout: Layout,
    back: String,
    onBack: () -> Unit,
    onReorder: (ids: List<String>, onFailed: () -> Unit) -> Unit,
    onOpen: (pageId: String) -> Unit,
    onAdd: () -> Unit,
    onNavigationChange: (NavigationStyle) -> Unit
) {
    val saved = layout.pages.map { it.id }
    // Keeps the new order on screen after a move, until the saved one replaces it.
    val state = remember(saved) { ReorderState(saved, heights = emptyMap()) }
    val byId = layout.pages.associateBy { it.id }
    val startId = layout.pages.getOrNull(layout.startIndex)?.id
    ScreenHeader(stringResource(R.string.pages), back, onBack)
    Column {
        state.order.forEachIndexed { index, id ->
            val page = byId.getValue(id)
            val count = page.modules.size
            val modules = pluralStringResource(R.plurals.page_modules, count, count)
            key(id) {
                EditRow(
                    name = page.label(index),
                    note = if (id == startId) stringResource(R.string.modules_and_start_page, modules) else modules,
                    steps = listOf(-1, 1).filter { index + it in saved.indices },
                    onMove = {
                        state.move(id, it)
                        if (state.changed) onReorder(state.order, state::reset)
                    },
                    removeLabel = null,
                    onRemove = {},
                    clickLabel = stringResource(R.string.change_page),
                    onClick = { onOpen(id) },
                    modifier = Modifier.mattersNow(MattersNow.Focus.takeIf { id == startId }),
                    role = Role.Button,
                    nameMaxLines = 1
                )
            }
        }
        Entry(stringResource(R.string.new_page), onAdd, strong = true)
    }
    Column {
        GroupTitle(stringResource(R.string.navigation))
        Column(Modifier.selectableGroup()) {
            NavigationStyle.entries.forEach { style ->
                Option(
                    label = stringResource(style.label),
                    selected = style == layout.navigation,
                    onSelect = { onNavigationChange(style) }
                )
            }
        }
    }
}

private val NavigationStyle.label: Int
    get() = when (this) {
        NavigationStyle.Pages -> R.string.navigation_pages
        NavigationStyle.Tabs -> R.string.navigation_tabs
    }

/**
 * Asks before deleting a page with modules, which can be undone only for a few seconds.
 *
 * @param unknownModules how many of the modules this version does not have. The user never saw them on the page.
 */
@Composable
private fun DeletePageQuestion(
    page: Page,
    index: Int,
    unknownModules: Int,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    val count = page.modules.size
    ScreenTitle(stringResource(R.string.delete_page_question, page.label(index)))
    Column {
        Text(
            text = pluralStringResource(R.plurals.delete_page_modules, count, count),
            style = BreuTheme.typography.body
        )
        if (unknownModules > 0) Note(stringResource(R.string.modules_of_later_version, unknownModules))
    }
    Column {
        BreuButton(onClick = onDelete) { Text(stringResource(R.string.delete_page)) }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/**
 * What can be done with one page. Each change is saved at once.
 *
 * @param modules the names of the ones on the page.
 * @param onStart makes this the start page.
 * @param onDelete null for the only page, which has to stay.
 */
@Composable
private fun PageOverview(
    page: Page,
    index: Int,
    modules: List<String>,
    isStart: Boolean,
    onEdit: () -> Unit,
    onRename: () -> Unit,
    onStart: () -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit
) {
    val name = page.label(index)
    ScreenHeader(name, back = stringResource(R.string.pages), onBack, maxLines = 2)
    Column {
        OpenEntry(
            label = stringResource(R.string.edit_modules),
            value = modules.joinToString().ifEmpty { stringResource(R.string.edit_empty_page) },
            onClick = onEdit,
            modifier = Modifier.mattersNow(MattersNow.Focus)
        )
        OpenEntry(stringResource(R.string.name_of_page), name, onRename)
        // There is always one, so it changes only by choosing another page.
        Toggle(
            label = stringResource(R.string.start_page),
            checked = isStart,
            onChange = { onStart() },
            modifier = Modifier.heightIn(min = OpenEntryHeight),
            note = stringResource(if (isStart) R.string.is_start_page else R.string.start_page_note),
            enabled = !isStart
        )
    }
    if (onDelete == null) {
        Note(stringResource(R.string.last_page))
    } else {
        Column {
            Entry(stringResource(R.string.delete_page), onDelete)
            Note(stringResource(R.string.delete_page_note))
        }
    }
}

/**
 * The name of one page, with the keyboard ready.
 *
 * @param onRename receives the text as typed, which can be blank.
 */
@Composable
private fun PageNameForm(page: Page, index: Int, onRename: (String) -> Unit, onDone: () -> Unit) {
    Title(stringResource(R.string.page_name), onDone = onDone)
    NameField(
        name = page.name.orEmpty(),
        automaticName = page.automaticLabel(index),
        description = stringResource(R.string.page_name),
        startsFocused = true,
        onRename = onRename,
        onDone = onDone
    )
    Note(stringResource(R.string.page_name_hint))
}

@Composable
internal fun Title(text: String, maxLines: Int = Int.MAX_VALUE, onDone: () -> Unit) =
    ScreenTitle(text, maxLines) { Entry(stringResource(R.string.done), onDone, fillsWidth = false) }

package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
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
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.canDelete
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.core.module.reorderingPages
import dev.migpbor.breu.core.module.startingAt
import dev.migpbor.breu.core.nav.automaticLabel
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/** The pages of the layout, from the settings of Breu. Edit mode has the same [PageSteps]. */
@Composable
fun PagesScreen(
    layout: Layout,
    registry: ModuleRegistry,
    saveFailures: Int,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onDeletePage: (pageId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) = ScreenFrame(saveFailures, modifier) {
    PageSteps(layout, registry, back = stringResource(R.string.settings), onChange, onDeletePage, onClose)
}

/**
 * The list of pages, the form of one page and the question before deleting it, inside a [ScreenFrame].
 *
 * @param back the name of the screen that [onBack] goes to.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 * @param onDelete deletes a page and offers to undo it.
 */
@Composable
internal fun PageSteps(
    layout: Layout,
    registry: ModuleRegistry,
    back: String,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onDelete: (pageId: String) -> Unit,
    onBack: () -> Unit
) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // Kept here, so that leaving a page returns to its row.
    val scroll = rememberScrollState()
    val index = layout.pages.indexOfFirst { it.id == openId }
    val page = layout.pages.getOrNull(index)
    val delete = { id: String ->
        openId = null
        deleting = false
        onDelete(id)
    }
    when {
        page == null -> ScreenColumn(scroll) {
            BackHandler(onBack = onBack)
            PageList(
                layout = layout,
                back = back,
                onBack = onBack,
                onReorder = { ids, onFailed -> onChange({ it.reorderingPages(ids) }, onFailed) },
                onOpen = { openId = it },
                onAdd = { onChange({ it.addingPage() }, {}) },
                onNavigationChange = { style -> onChange({ it.copy(navigation = style) }, {}) }
            )
        }

        deleting -> {
            ScreenColumn {
                BackHandler { deleting = false }
                DeletePageQuestion(
                    page = page,
                    index = index,
                    unknownModules = page.modules.count { registry.find(it.moduleId) == null },
                    onDelete = { delete(page.id) },
                    onCancel = { deleting = false }
                )
            }
        }

        else -> {
            ScreenColumn {
                BackHandler { openId = null }
                PageForm(
                    page = page,
                    index = index,
                    onRename = { name -> onChange({ it.renaming(page.id, name) }, {}) },
                    onStart = if (index == layout.startIndex) {
                        null
                    } else {
                        { onChange({ it.startingAt(page.id) }, {}) }
                    },
                    onDelete = when {
                        !layout.canDelete(page.id) -> null
                        page.modules.isEmpty() -> ({ delete(page.id) })
                        else -> ({ deleting = true })
                    },
                    onDone = { openId = null }
                )
            }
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
 * The name of one page, whether Home opens it, and the way to delete it. As everywhere in edit mode, each change is
 * saved at once, so leaving in any way keeps it.
 *
 * @param onRename receives the text as typed, which can be blank.
 * @param onStart makes this the start page, or null when it already is.
 * @param onDelete null for the only page, which has to stay.
 */
@Composable
private fun PageForm(
    page: Page,
    index: Int,
    onRename: (String) -> Unit,
    onStart: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDone: () -> Unit
) {
    Title(stringResource(R.string.rename_page), onDone = onDone)
    NameField(
        name = page.name.orEmpty(),
        automaticName = page.automaticLabel(index),
        description = stringResource(R.string.page_name),
        startsFocused = true,
        onRename = onRename,
        onDone = onDone
    )
    Note(stringResource(R.string.page_name_hint))
    if (onStart == null) {
        Note(stringResource(R.string.is_start_page))
    } else {
        Entry(stringResource(R.string.make_start_page), onStart)
    }
    if (onDelete == null) {
        Note(stringResource(R.string.last_page))
    } else {
        Entry(stringResource(R.string.delete_page), onDelete)
    }
}

@Composable
internal fun Title(text: String, maxLines: Int = Int.MAX_VALUE, onDone: () -> Unit) =
    ScreenTitle(text, maxLines) { Entry(stringResource(R.string.done), onDone, fillsWidth = false) }

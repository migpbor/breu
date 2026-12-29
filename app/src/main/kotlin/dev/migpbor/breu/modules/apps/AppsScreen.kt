package dev.migpbor.breu.modules.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.settings.ChoiceColumn
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.SettingOptions
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.settings.labelOf
import dev.migpbor.breu.ui.settings.placesOf
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/** What the user chose about the search. */
class SearchChoices(val suggestsApps: Boolean, val searchesWeb: Boolean, val canSearchWeb: Boolean)

/**
 * What the settings of Breu say about apps: the favorites, how apps look, the letters and the search. The style of each
 * module and the marker are the same saved answers as in the settings of the modules.
 *
 * @param onChange saves a change to the layout.
 * @param onOpenFavorites starts the setup that puts the favorites and the folders in order.
 */
@Composable
fun AppsScreen(
    layout: Layout,
    favorites: FavoritesSource,
    search: SearchChoices,
    onChange: (change: (Layout) -> Layout) -> Unit,
    onOpenFavorites: () -> Unit,
    onSuggestAppsChange: (Boolean) -> Unit,
    onSearchWebChange: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // The id of the module whose style is being chosen, or the name of a [SharedChoice].
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val pinned by favorites.entries.collectAsStateWithLifecycle(initialValue = null)
    val styled = layout.styledModules()
    val chosenModule = styled.find { it.instance.id == choosing }
    val back = stringResource(R.string.apps)
    val leave = { choosing = null }
    ScreenFrame(saveFailures, modifier) {
        when {
            chosenModule != null -> {
                ChoiceColumn(stringResource(chosenModule.label), back, leave) {
                    val id = chosenModule.instance.id
                    if (chosenModule.decides) Note(stringResource(R.string.style_decides))
                    SettingOptions(AppStyle.setting, chosenModule.instance.settings[AppStyle.setting]) { style ->
                        onChange { it.configuring(id) { settings -> settings.with(AppStyle.setting, style) } }
                    }
                }
            }

            choosing == SharedChoice.Marker.name -> {
                val setting = AppMarkerChoice.setting
                ChoiceColumn(stringResource(setting.label), back, leave) {
                    SettingOptions(setting, layout.shared[setting]) { marker ->
                        onChange { it.copy(shared = it.shared.with(setting, marker)) }
                    }
                }
            }

            choosing == SharedChoice.Letters.name -> {
                ChoiceColumn(stringResource(R.string.letters_on_edge), back, leave) {
                    Note(stringResource(R.string.alphabet_index_note))
                    Column(Modifier.selectableGroup()) {
                        IndexEdge.entries.forEach { edge ->
                            Option(
                                label = stringResource(edge.label),
                                selected = edge == layout.index,
                                onSelect = { onChange { it.copy(index = edge) } }
                            )
                        }
                    }
                }
            }

            else -> ScreenColumn(scroll) {
                BackHandler(onBack = onClose)
                ScreenHeader(stringResource(R.string.apps), back = stringResource(R.string.settings), onClose)
                Column {
                    OpenEntry(
                        label = stringResource(R.string.favorites_and_folders),
                        value = pinned.inWords(),
                        onClick = onOpenFavorites,
                        modifier = Modifier.mattersNow(MattersNow.Focus)
                    )
                    StyleEntries(layout, styled) { choosing = it }
                    // The search and the letters have the style of one of these modules.
                    if (styled.any { AppStyle.of(it.instance.settings).hasMarker }) {
                        OpenEntry(
                            label = stringResource(R.string.app_marker),
                            value = AppMarkerChoice.setting.labelOf(layout.shared[AppMarkerChoice.setting]),
                            onClick = { choosing = SharedChoice.Marker.name }
                        )
                    }
                    OpenEntry(
                        label = stringResource(R.string.letters_on_edge),
                        value = stringResource(layout.index.label),
                        onClick = { choosing = SharedChoice.Letters.name }
                    )
                }
                Column {
                    GroupTitle(stringResource(R.string.search))
                    Toggle(
                        label = stringResource(R.string.suggest_apps),
                        checked = search.suggestsApps,
                        onChange = onSuggestAppsChange,
                        note = stringResource(R.string.suggest_apps_note)
                    )
                    Toggle(
                        label = stringResource(R.string.search_web),
                        checked = search.searchesWeb,
                        onChange = onSearchWebChange,
                        note = stringResource(
                            if (search.canSearchWeb) R.string.search_web_note else R.string.search_web_missing
                        )
                    )
                    Entry(stringResource(R.string.search_apps), onOpenSearch)
                }
            }
        }
    }
}

/** @param decides whether the letters and the search have the style of this module. */
private class StyledModule(val instance: ModuleInstance, val pageIndex: Int, val decides: Boolean) {
    val label: Int
        get() = when {
            instance.moduleId == ModuleIds.FAVORITES ->
                if (decides) R.string.style_of_favorites_and_search else R.string.style_of_favorites

            decides -> R.string.style_of_list_and_search

            else -> R.string.style_of_list
        }
}

/** The favorites first, each type in the order of the pages. */
private fun Layout.styledModules(): List<StyledModule> {
    val decider = AppStyle.deciderIn(this)
    return listOf(ModuleIds.FAVORITES, ModuleIds.APP_LIST).flatMap { type ->
        pages.flatMapIndexed { index, page ->
            page.modules.filter { it.moduleId == type }.map { StyledModule(it, index, decides = it.id == decider?.id) }
        }
    }
}

@Composable
private fun StyleEntries(layout: Layout, styled: List<StyledModule>, onOpen: (instanceId: String) -> Unit) {
    val places = placesOf(
        styled.map { it.instance.moduleId to layout.pages[it.pageIndex].label(it.pageIndex) }
    )
    styled.forEachIndexed { index, module ->
        val id = module.instance.id
        val style = stringResource(AppStyle.of(module.instance.settings).label)
        val value = if (module.decides) stringResource(R.string.style_also_in_letters, style) else style
        key(id) {
            OpenEntry(
                label = stringResource(module.label),
                value = places[index]?.let { stringResource(R.string.place_and_value, it, value) } ?: value,
                onClick = { onOpen(id) }
            )
        }
    }
}

/** How many there are. Empty until they are read. */
@Composable
private fun DataResult<List<Favorite>>?.inWords(): String = when (this) {
    null -> ""

    DataResult.Missing -> stringResource(R.string.no_favorites_yet)

    DataResult.Invalid -> stringResource(R.string.favorites_unreadable)

    is DataResult.Ok -> {
        val folders = value.count { it is Favorite.Folder }
        val apps = value.size - folders
        val inWords = pluralStringResource(R.plurals.favorites_count, apps, apps)
        if (folders == 0) {
            inWords
        } else {
            stringResource(
                R.string.favorites_and_folders_count,
                inWords,
                pluralStringResource(R.plurals.folders_count, folders, folders)
            )
        }
    }
}

private val IndexEdge.label: Int
    get() = when (this) {
        IndexEdge.Right -> R.string.index_right
        IndexEdge.Left -> R.string.index_left
        IndexEdge.Off -> R.string.index_off
    }

/** What is chosen here and is of no module alone. No id of a module is like these names, because each ends in a number. */
private enum class SharedChoice { Marker, Letters }

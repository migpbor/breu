package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.nav.indexStrip
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.matching
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.settings.choice
import dev.migpbor.breu.ui.theme.BreuAppMarker
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.insidePageEdges
import dev.migpbor.breu.ui.theme.toPageEdges

/** How the lists of every app look outside a module: the search, the letters and the picker have the same. */
data class AppListLook(val style: AppStyle = AppStyle.ColorIcons, val edge: IndexEdge = IndexEdge.Right) {
    companion object {
        fun of(layout: Layout) = AppListLook(AppStyle.chosenIn(layout), layout.index)
    }
}

/** The look in the layout of the user, for a screen that does not have the layout. */
val LocalAppListLook = staticCompositionLocalOf { AppListLook() }

/** Something else to choose where an app is chosen. */
internal data class OtherChoice(val label: String, val chosen: Boolean, val onChoose: () -> Unit)

/**
 * The one screen that chooses apps, wherever that is needed. It is the list of every app, with its letters, and a field
 * that searches it. It fills the screen, because the letters are at its edge.
 */
class AppPicker(apps: AppsSource, private val icons: AppIconSource) {
    private val installedApps = LastKnown(apps.apps)

    /**
     * Chooses one app, which ends it.
     *
     * @param chosen the app chosen now, which is also above the others.
     * @param others come before the apps.
     * @param note a quiet line below the [title].
     */
    @Composable
    internal fun One(
        title: String,
        chosen: App?,
        others: List<OtherChoice>,
        onChoose: (App) -> Unit,
        modifier: Modifier = Modifier,
        note: String? = null
    ) {
        val style = LocalAppListLook.current.style
        val row = @Composable { app: App, place: RowPlace, inFocus: (() -> Float)? ->
            PickRow(app, style, place, inFocus, kind = CheckboxKind.OneOfSeveral, app == chosen) { onChoose(app) }
        }
        Screen(
            title = title,
            note = note,
            onDone = null,
            before = {
                chosen?.let { row(it, RowPlace.AllApps, null) }
                others.forEach { OtherRow(it, style) }
            },
            onEnter = onChoose,
            modifier = modifier,
            row = row
        )
    }

    /**
     * Checks any number of apps, each of them at once.
     *
     * @param onDone the user has finished.
     * @param note a quiet line below the [title].
     * @param fixed the apps that cannot be changed here.
     * @param lineOf a quiet line below the name of an app, such as why it is fixed, or null.
     */
    @Composable
    internal fun Several(
        title: String,
        chosen: List<App>,
        onToggle: (App) -> Unit,
        onDone: () -> Unit,
        modifier: Modifier = Modifier,
        note: String? = null,
        fixed: List<App> = emptyList(),
        lineOf: (App) -> String? = { null }
    ) {
        val style = LocalAppListLook.current.style
        Screen(title, note, onDone, before = {}, onEnter = null, modifier) { app, place, inFocus ->
            PickRow(
                app,
                style,
                place,
                inFocus,
                kind = CheckboxKind.OnOff,
                chosen = app in chosen,
                enabled = app !in fixed,
                line = lineOf(app)
            ) { onToggle(app) }
        }
    }

    /**
     * @param before scrolls away above the letter and the list.
     * @param onEnter gets the first app found, or null when Enter only closes the keyboard.
     */
    @Composable
    private fun Screen(
        title: String,
        note: String?,
        onDone: (() -> Unit)?,
        before: @Composable () -> Unit,
        onEnter: ((App) -> Unit)?,
        modifier: Modifier,
        row: @Composable (App, RowPlace, inFocus: (() -> Float)?) -> Unit
    ) {
        val look = LocalAppListLook.current
        // Null until the list is read.
        val installed = installedApps.value()
        val byLetter = rememberAppsByLetter(installed)
        val beforeScroll = rememberScrollState()
        val input = rememberTextFieldState()
        val query = input.text.toString()
        val focusManager = LocalFocusManager.current
        val strip = indexStrip(look.edge)
        val onLetter = { index: Int ->
            // Closes the keyboard, which would be over the list.
            focusManager.clearFocus()
            beforeScroll.dispatchRawDelta(beforeScroll.maxValue.toFloat())
            byLetter.goTo(index)
        }
        // What was found is not in the order of the letters.
        val letters = if (look.edge == IndexEdge.Off || query.isNotBlank()) emptyList() else byLetter.initials
        BreuPageBackground(modifier.fillMaxSize()) {
            LettersAtTheEdge(letters, strip, bar = 0.dp, onLetter, openSlat = byLetter::openSlat) {
                BesideLetters(strip, Modifier.fillMaxSize().safeDrawingPadding().selectableGroup()) {
                    Title(title, onDone)
                    note?.let { QuietLine(it) }
                    SearchField(input, takesFocus = false) {
                        // Reads the text again, because Enter can come before the last letter is drawn.
                        val text = input.text.toString()
                        val first = (installed as? DataResult.Ok)?.value?.matching(text)?.firstOrNull()
                        when {
                            onEnter == null || text.isBlank() -> focusManager.clearFocus()
                            first != null -> onEnter(first)
                        }
                    }
                    when {
                        installed !is DataResult.Ok -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            before()
                            if (installed == DataResult.Missing) QuietLine(stringResource(R.string.no_apps))
                            if (installed == DataResult.Invalid) QuietLine(stringResource(R.string.apps_unreadable))
                        }

                        query.isNotBlank() -> Found(query, installed.value, row)

                        else -> Below(beforeScroll, before) {
                            BelowLetter(byLetter, look.style, look.edge) { endSpace ->
                                Box(Modifier.fillMaxSize()) {
                                    AppLines(
                                        installed.value,
                                        byLetter.scroll,
                                        byLetter.groups,
                                        byLetter.focus,
                                        endSpace,
                                        row
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Found(
        query: String,
        apps: List<App>,
        row: @Composable (App, RowPlace, inFocus: (() -> Float)?) -> Unit
    ) {
        val found = remember(query, apps) { apps.matching(query) }
        if (found.isEmpty()) return QuietLine(stringResource(R.string.no_matching_apps))
        // Each search starts from the top.
        val scroll = key(query) { rememberLazyListState() }
        AppLines(found, scroll, groups = null, focus = null, endSpace = BreuTheme.spacing.large, row)
    }

    /** The row of the list of apps, with the mark of the theme at its end. */
    @Composable
    private fun PickRow(
        app: App,
        style: AppStyle,
        place: RowPlace,
        inFocus: (() -> Float)?,
        kind: CheckboxKind,
        chosen: Boolean,
        enabled: Boolean = true,
        line: String? = null,
        onClick: () -> Unit
    ) = ListRow(
        name = app.label,
        detail = app.detail,
        note = line,
        named = true,
        place = place,
        inFocus = inFocus,
        start = { AppStart(app, icons, style, place, inFocus = inFocus) },
        mark = markOf(chosen, kind),
        modifier = Modifier.fillMaxWidth().choice(chosen, kind, onClick, enabled)
    )
}

@Composable
private fun Title(text: String, onDone: (() -> Unit)?) =
    ScreenTitle(text, action = onDone?.let { { Entry(stringResource(R.string.done), it, fillsWidth = false) } })

/** Its name lines up with those of the apps. */
@Composable
private fun OtherRow(choice: OtherChoice, style: AppStyle) = ListRow(
    name = choice.label,
    named = true,
    place = RowPlace.AllApps,
    start = {
        when {
            style.hasIcon -> Spacer(Modifier.size(iconSize))
            style != AppStyle.TextOnly -> BreuAppMarker(Color.Transparent)
        }
    },
    mark = markOf(choice.chosen, CheckboxKind.OneOfSeveral),
    modifier = Modifier.fillMaxWidth().choice(choice.chosen, CheckboxKind.OneOfSeveral, choice.onChoose)
)

/** When only one can be chosen, the others have no mark. */
private fun markOf(chosen: Boolean, kind: CheckboxKind): (@Composable () -> Unit)? =
    if (chosen || kind == CheckboxKind.OnOff) ({ BreuCheckbox(chosen, kind) }) else null

/**
 * The [list] below what comes [before] it, which leaves the screen first when the finger goes up and comes back last. The
 * list is always as tall as the screen allows, so that nothing in it changes meanwhile.
 */
@Composable
private fun Below(scroll: ScrollState, before: @Composable () -> Unit, list: @Composable () -> Unit) =
    BoxWithConstraints {
        val height = maxHeight
        val beforeFirst = remember(scroll) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (available.y < 0) Offset(0f, -scroll.dispatchRawDelta(-available.y)) else Offset.Zero
            }
        }
        // What scrolls is cut at the edges of the screen, which the slats of the list reach.
        Column(Modifier.toPageEdges().verticalScroll(scroll).insidePageEdges()) {
            before()
            Box(Modifier.height(height).nestedScroll(beforeFirst)) { list() }
        }
    }

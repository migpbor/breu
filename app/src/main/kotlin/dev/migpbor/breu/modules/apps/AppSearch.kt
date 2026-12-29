package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.SuggestedAppsSource
import dev.migpbor.breu.data.apps.matching
import dev.migpbor.breu.data.apps.startsOneOf
import dev.migpbor.breu.data.search.WebSearchSource
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow
import dev.migpbor.breu.ui.theme.pageContent
import kotlin.math.abs

/**
 * The screen that finds an app by its name. It is not a module: it opens over any page, so the apps are always in
 * reach. When the user turned it on, it also hands the text to the app that searches the web. Create only one, because
 * what is typed lives here: it survives turning the phone and is never saved.
 */
class AppSearch(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource,
    suggested: SuggestedAppsSource,
    private val web: WebSearchSource
) {
    private val input = TextFieldState()
    private val installedApps = LastKnown(apps.apps)
    private val suggestions = LastKnown(suggested.suggestions)
    private val mostUsedApps = LastKnown(suggested.mostUsed)
    private val pinnedApps = LastKnown(favorites.favorites)

    /** Forgets what was typed. Whoever closes the screen calls it. */
    fun clear() = input.clearText()

    /**
     * @param typing whether it takes the focus, which opens the keyboard. Not while the finger still pulls it up.
     * @param onClose the user swiped down. An opened app covers the screen, so that is not a reason to close it here.
     * @param onOpenSettings opens the settings of Breu, which are found by the name of the app or by the word for them.
     */
    @Composable
    fun Screen(
        style: AppStyle,
        onClose: () -> Unit,
        onOpenSettings: () -> Unit,
        modifier: Modifier = Modifier,
        typing: Boolean = true
    ) {
        // Null until they are read. Stops listening to the system while the search is not on screen.
        val installed = installedApps.value()
        val beforeTyping = suggestions.value()
        val mostUsed = mostUsedApps.value().orEmpty()
        val pinned = pinnedApps.value()
        val offersWeb by web.offered.collectAsStateWithLifecycle(initialValue = false)
        val query = input.text.toString()
        var webFailed by remember(query) { mutableStateOf(false) }
        val found = remember(installed, beforeTyping, mostUsed, query) {
            find(query, installed, beforeTyping, mostUsed)
        }
        val settingsNames =
            listOf(R.string.app_name, R.string.settings, R.string.launcher_settings).map { stringResource(it) }
        val offersSettings = startsOneOf(query, settingsNames)
        // Each search starts from the top.
        val scroll = key(query) { rememberLazyListState() }
        val searchWeb: (String) -> Unit = { webFailed = web.search(it.trim()) !is DataResult.Ok }
        BreuPageBackground(
            modifier.fillMaxSize().swipeDown(starts = { !scroll.canScrollBackward }, onSwipe = onClose)
        ) {
            val margins = BreuTheme.margins
            Column(
                Modifier
                    .safeDrawingPadding()
                    .absolutePadding(left = margins.left, right = margins.right)
                    .pageContent(margins.left)
            ) {
                SearchField(input, typing) {
                    // Reads the text again, because Enter can come before the last letter is drawn.
                    val text = input.text.toString()
                    val now = find(text, installed, beforeTyping, mostUsed)
                    val first = (now as? DataResult.Ok)?.value?.firstOrNull()
                    when {
                        first != null -> apps.open(first)

                        // The apps are still being read, so one may match.
                        now == null -> Unit

                        startsOneOf(text, settingsNames) -> onOpenSettings()

                        offersWeb && text.isNotBlank() -> searchWeb(text)
                    }
                }
                when (found) {
                    null -> Unit

                    DataResult.Missing -> if (query.isNotBlank()) QuietLine(stringResource(R.string.no_apps))

                    DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable))

                    is DataResult.Ok -> if (found.value.isEmpty()) {
                        if (!offersSettings) QuietLine(stringResource(R.string.no_matching_apps))
                    } else {
                        AppColumn(
                            apps = found.value,
                            icons = icons,
                            style = style,
                            pinned = (pinned as? DataResult.Ok)?.value.orEmpty(),
                            source = apps,
                            favorites = favorites,
                            // Leaves room for the rows below, which stay on screen under a long list.
                            modifier = Modifier.weight(1f, fill = false),
                            scroll = scroll
                        )
                    }
                }
                if (offersSettings) ActionRow(stringResource(R.string.launcher_settings), onOpenSettings)
                if (offersWeb && query.isNotBlank()) {
                    ActionRow(stringResource(R.string.search_web_for, query.trim())) {
                        searchWeb(input.text.toString())
                    }
                    if (webFailed) QuietLine(stringResource(R.string.search_web_failed))
                }
            }
        }
    }
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) = Text(
    text = text,
    style = BreuTheme.typography.body,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(vertical = BreuTheme.spacing.small)
)

private fun find(
    query: String,
    installed: DataResult<List<App>>?,
    beforeTyping: DataResult<List<App>>?,
    mostUsed: List<App>
) = when {
    query.isBlank() -> beforeTyping
    installed is DataResult.Ok -> DataResult.Ok(installed.value.matching(query, mostUsed))
    else -> installed
}

/** Has the focus from the moment that [takesFocus], which opens the keyboard. */
@Composable
internal fun SearchField(state: TextFieldState, takesFocus: Boolean, onEnter: () -> Unit) {
    val hint = stringResource(R.string.search_apps)
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(focus, takesFocus) { if (takesFocus) focus.requestFocus() }
    Column {
        BasicTextField(
            state = state,
            modifier =
                Modifier
                    .mattersNow(if (typing) MattersNow.Typing else null)
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged { typing = it.isFocused }
                    .semantics { contentDescription = hint },
            textStyle = BreuTheme.typography.body.copy(color = colors.onBackground),
            cursorBrush = SolidColor(colors.onBackground),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            onKeyboardAction = { onEnter() },
            decorator = { field ->
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                            .padding(vertical = BreuTheme.spacing.small),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (state.text.isEmpty()) {
                        Text(text = hint, style = BreuTheme.typography.body, color = colors.onSurfaceVariant)
                    }
                    field()
                }
            }
        )
        BreuDivider()
    }
}

/**
 * Calls [onSwipe] when a finger that went down while [starts] was true moves down and is lifted. Takes the gesture before
 * the list does, which would keep it even with nothing above to scroll to.
 */
@Composable
private fun Modifier.swipeDown(starts: () -> Boolean, onSwipe: () -> Unit): Modifier {
    val currentStarts by rememberUpdatedState(starts)
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentStarts()) return@awaitEachGesture
            var swiping = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id }
                // Android took the gesture, for example to go Home.
                if (change == null || change.isConsumed) return@awaitEachGesture
                val moved = change.position - down.position
                if (!change.pressed) {
                    if (swiping && moved.y >= SwipeDistance.toPx()) currentOnSwipe()
                    return@awaitEachGesture
                }
                if (!swiping && maxOf(abs(moved.x), abs(moved.y)) > viewConfiguration.touchSlop) {
                    if (moved.y <= abs(moved.x)) return@awaitEachGesture
                    swiping = true
                }
                if (swiping) change.consume()
            }
        }
    }
}

/** How far the finger must move, the same in every theme. */
private val SwipeDistance = 32.dp

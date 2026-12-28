package dev.migpbor.breu.core.nav

import android.view.View
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.NameQuestion
import dev.migpbor.breu.core.module.Press
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.PressMenuWindow
import dev.migpbor.breu.core.module.followsPress
import dev.migpbor.breu.core.module.popupArea
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuPanel
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * @param finger where the press was on the screen, or null when there was none.
 * @param groups the items from top to bottom, with a line between two groups.
 * @param title what the items or the question are about, or null for the menu itself.
 * @param question shown in place of the items.
 */
internal class OpenMenu(
    val finger: Offset?,
    val groups: List<List<MenuItem>>,
    val title: MenuItem? = null,
    val question: NameQuestion? = null
)

/** @param text what was done. */
internal class UndoOffer(@param:StringRes val text: Int, val onUndo: () -> Unit)

/**
 * The menus of one screen, of which at most one is open. Each one ends with the settings of Breu.
 *
 * @param scope where the items of a menu are read. It ends with the screen.
 */
internal class PressMenus(
    private val scope: CoroutineScope,
    onEditPage: () -> Unit,
    onOpenSettings: () -> Unit,
    private val onOpen: () -> Unit
) : PressMenuWindow {
    private val press = Press()
    private val settings = MenuItem(R.string.launcher_settings, onOpenSettings)
    private val ofPage = listOf(MenuItem(R.string.edit_page, onEditPage), settings)
    private var reading: Job? = null
    private var offering: Job? = null

    var open by mutableStateOf<OpenMenu?>(null)
        private set

    var undo by mutableStateOf<UndoOffer?>(null)
        private set

    /** A menu with [items] above the settings of Breu. */
    fun menu(items: () -> List<MenuItem> = { emptyList() }) = PressMenu(press, this, items)

    override fun open(items: () -> List<MenuItem>) {
        reading?.cancel()
        onOpen()
        open = OpenMenu(press.place, listOf(items() + settings))
    }

    override fun openFor(items: suspend () -> List<MenuItem>) {
        reading?.cancel()
        // The finger may be gone when the items are read.
        val finger = press.place
        reading = scope.launch {
            val own = items()
            onOpen()
            open = OpenMenu(finger, listOf(own, ofPage))
        }
    }

    override fun offerUndo(text: Int, isDone: suspend () -> Boolean, onUndo: () -> Unit) {
        // The line that is there ends now, so that its end does not take the new one with it.
        endUndo()
        offering = scope.launch { if (isDone()) undo = UndoOffer(text, onUndo) }
    }

    fun choose(item: MenuItem) {
        val finger = open?.finger
        close()
        when {
            item.question != null -> open = OpenMenu(finger, emptyList(), title = item, question = item.question)
            item.more.isNotEmpty() -> open = OpenMenu(finger, listOf(item.more), title = item)
            else -> item.onClick()
        }
    }

    fun close() {
        reading?.cancel()
        open = null
    }

    /** Also the one that still waits for its change to be saved, so that none appears after Breu was left. */
    fun endUndo() {
        offering?.cancel()
        undo = null
    }
}

/**
 * Draws [content] and, over it, the menu that a long press opens. Unless the content provides another one, the menu has
 * only the settings of Breu. A tap outside, Back, Home, or anything else that covers Breu closes it.
 *
 * @param onEditPage starts edit mode, from the menu of an app.
 * @param onOpen a menu opens.
 */
@Composable
internal fun PressMenuHost(
    onEditPage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpen: () -> Unit = {},
    content: @Composable (PressMenus) -> Unit
) {
    val currentOnEditPage by rememberUpdatedState(onEditPage)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val currentOnOpen by rememberUpdatedState(onOpen)
    val scope = rememberCoroutineScope()
    val menus = remember {
        PressMenus(scope, { currentOnEditPage() }, { currentOnOpenSettings() }, { currentOnOpen() })
    }
    val onlySettings = remember(menus) { menus.menu() }
    // Home pauses the launcher before it brings it back.
    LifecycleResumeEffect(menus) {
        onPauseOrDispose {
            menus.close()
            menus.endUndo()
        }
    }
    CompositionLocalProvider(LocalPressMenu provides onlySettings) {
        Box(Modifier.fillMaxSize().followsPress()) {
            content(menus)
            menus.undo?.let { UndoWindow(it, menus::endUndo) }
            menus.open?.let { OpenMenuWindow(it, menus::choose, menus::close) }
        }
    }
}

/** A long press that nothing inside took opens [menu]. */
@Composable
internal fun Modifier.opensMenu(menu: () -> PressMenu): Modifier {
    val currentMenu by rememberUpdatedState(menu)
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.open_menu)
    return pointerInput(haptics) {
        detectTapGestures(
            onLongPress = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentMenu().open()
            }
        )
    }.semantics {
        onLongClick(label) {
            currentMenu().open()
            true
        }
    }
}

@Composable
private fun OpenMenuWindow(menu: OpenMenu, onChoose: (MenuItem) -> Unit, onClose: () -> Unit) {
    val area = popupArea()
    val density = LocalDensity.current
    val view = LocalView.current
    val distance = BreuTheme.spacing.large
    val position = remember(menu, area, density, view, distance) {
        val finger = menu.finger?.let { it.round() - view.windowOnScreen() } ?: area.center
        NearFinger(finger, area, gap = with(density) { distance.roundToPx() })
    }
    val title = menu.title?.label ?: stringResource(R.string.menu)
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onClose,
        // Focus brings Back here and keeps the taps outside from reaching the page. The position is already inside.
        properties = PopupProperties(focusable = true, clippingEnabled = false)
    ) {
        val (width, height) = with(density) { area.width.toDp() to area.height.toDp() }
        BreuPanel(Modifier.sizeIn(maxWidth = width, maxHeight = height).semantics { paneTitle = title }) {
            // The items that take the place of others start from the top.
            val scroll = key(menu) { rememberScrollState() }
            val question = menu.question
            if (question != null) {
                NameForm(title, question, onClose, Modifier.verticalScroll(scroll))
                return@BreuPanel
            }
            Column(Modifier.width(IntrinsicSize.Max).verticalScroll(scroll)) {
                menu.groups.filter { it.isNotEmpty() }.forEachIndexed { index, items ->
                    if (index > 0) BreuDivider(Modifier.fillMaxWidth())
                    items.forEach { MenuLine(it.label) { onChoose(it) } }
                }
            }
        }
    }
}

/** The name is only used once the user is done, so the last letters are read from the field itself. */
@Composable
private fun NameForm(title: String, question: NameQuestion, onClose: () -> Unit, modifier: Modifier) {
    val field = rememberTextFieldState()
    val finish = {
        onClose()
        question.onName(field.text.toString())
    }
    Column(
        modifier = modifier.padding(BreuTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)
    ) {
        Text(text = title, style = BreuTheme.typography.sectionTitle, modifier = Modifier.semantics { heading() })
        NameField(
            name = "",
            automaticName = stringResource(question.automaticName),
            description = stringResource(question.description),
            startsFocused = true,
            onRename = {},
            onDone = finish,
            state = field
        )
        Row(Modifier.align(Alignment.End)) {
            BreuTextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            BreuTextButton(onClick = finish) { Text(stringResource(R.string.done)) }
        }
    }
}

@Composable
private fun MenuLine(label: String, onClick: () -> Unit) = Text(
    text = label,
    style = BreuTheme.typography.body,
    // Only a name from another app or from the user can be longer.
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = BreuTheme.spacing.medium, vertical = BreuTheme.spacing.small)
)

/**
 * One line at the bottom of the screen, over whatever is open there. It leaves the focus and every other touch to what
 * is below, and goes away by itself, later for who asked Android for more time.
 */
@Composable
private fun UndoWindow(offer: UndoOffer, onEnd: () -> Unit) {
    val area = popupArea()
    val position = remember(area) { AtBottom(area) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(offer) {
        val time = accessibility?.calculateRecommendedTimeoutMillis(UNDO_MILLIS, containsControls = true)
        delay(time ?: UNDO_MILLIS)
        onEnd()
    }
    Popup(popupPositionProvider = position, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        val width = with(LocalDensity.current) { area.width.toDp() }
        BreuPanel(Modifier.widthIn(max = width).semantics { liveRegion = LiveRegionMode.Polite }) {
            Row(
                modifier = Modifier.padding(start = BreuTheme.spacing.medium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(offer.text),
                    style = BreuTheme.typography.body,
                    modifier = Modifier.weight(1f, fill = false).padding(vertical = BreuTheme.spacing.small)
                )
                BreuTextButton(
                    onClick = {
                        onEnd()
                        offer.onUndo()
                    }
                ) { Text(stringResource(R.string.undo)) }
            }
        }
    }
}

/** Long enough to read the line and reach it. */
private const val UNDO_MILLIS = 6_000L

private data class AtBottom(private val area: IntRect) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(
        x = area.left + (area.width - popupContentSize.width) / 2,
        y = area.bottom - popupContentSize.height
    )
}

/** Where the window of this view starts on the screen, which is not at the corner when two apps share it. */
private fun View.windowOnScreen(): IntOffset {
    val onScreen = IntArray(2).also(::getLocationOnScreen)
    val inWindow = IntArray(2).also(::getLocationInWindow)
    return IntOffset(onScreen[0] - inWindow[0], onScreen[1] - inWindow[1])
}

/** Above the finger, where the hand does not cover it, or below when there is no room. Always whole inside [area]. */
internal data class NearFinger(private val finger: IntOffset, private val area: IntRect, private val gap: Int) :
    PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val above = finger.y - gap - popupContentSize.height
        val y = if (above >= area.top) above else finger.y + gap
        return IntOffset(
            x = (finger.x - popupContentSize.width / 2).inside(area.left, area.right - popupContentSize.width),
            y = y.inside(area.top, area.bottom - popupContentSize.height)
        )
    }

    private fun Int.inside(first: Int, last: Int) = coerceAtMost(last).coerceAtLeast(first)
}

package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.GivesWhatIsTyped
import dev.migpbor.breu.core.edit.MoveAndRemoveButtons
import dev.migpbor.breu.core.edit.moveActions
import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.choice
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind

/** The checklist of a note while its screen is open, also the items that have no text yet, which are not saved. */
@Stable
internal class Checklist(items: List<Item>) {
    /** @param id only for this screen. A saved item has none. */
    @Stable
    class Item(val id: Int, val text: TextFieldState, isDone: Boolean) {
        var isDone by mutableStateOf(isDone)
    }

    private val all = mutableStateListOf<Item>().apply { addAll(items) }

    val items: List<Item>
        get() = all

    /** The item whose field takes the focus as soon as it is on screen. */
    var next by mutableStateOf<Item?>(null)
        private set

    /** What is saved. */
    val written: List<ChecklistItem>
        get() = all.filter {
            it.text.text.isNotBlank()
        }.map { ChecklistItem(it.text.text.trim().toString(), it.isDone) }

    /** Begins an item below [above], or goes on with the empty one that is there. */
    fun add(above: Item?) {
        val place = all.indexOf(above) + 1
        next = all.getOrNull(place)?.takeIf { it.text.text.isBlank() }
            ?: Item((all.maxOfOrNull { it.id } ?: 0) + 1, TextFieldState(), isDone = false).also { all.add(place, it) }
    }

    fun move(item: Item, step: Int) {
        val from = all.indexOf(item)
        if (from >= 0 && from + step in all.indices) all.add(from + step, all.removeAt(from))
    }

    fun remove(item: Item) {
        all.remove(item)
    }

    fun hasFocus(item: Item) {
        if (next == item) next = null
    }

    companion object {
        fun of(saved: List<ChecklistItem>) =
            Checklist(saved.mapIndexed { index, item -> Item(index, TextFieldState(item.text), item.isDone) })

        /** The count comes first because Compose does not save an empty list, and then the saved items would be back. */
        val Saver: Saver<Checklist, Any> = listSaver(
            save = { checklist ->
                listOf(checklist.items.size) + checklist.items.flatMap { item ->
                    listOf(item.id, item.isDone, with(TextFieldState.Saver) { save(item.text) })
                }
            },
            restore = { saved ->
                Checklist(
                    saved.drop(1).chunked(PARTS).map { (id, isDone, text) ->
                        Item(
                            id as Int,
                            checkNotNull(TextFieldState.Saver.restore(checkNotNull(text))),
                            isDone as Boolean
                        )
                    }
                )
            }
        )

        private const val PARTS = 3
    }
}

/** @param saved only matters when the screen first shows. */
@Composable
internal fun rememberChecklist(saved: List<ChecklistItem>): Checklist =
    rememberSaveable(saver = Checklist.Saver) { Checklist.of(saved) }

/**
 * The items of a note, which are changed in their place, and a line that adds one.
 *
 * @param onChange is called after each letter and each other change.
 */
@Composable
internal fun ChecklistFields(checklist: Checklist, onChange: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    checklist.items.forEachIndexed { index, item ->
        key(item.id) { ItemRow(checklist, item, index, onChange) }
    }
    Entry(
        label = stringResource(R.string.add_checklist_item),
        // Below the last one, or in it when it is empty.
        onClick = { checklist.add(checklist.items.lastOrNull { it.text.text.isNotBlank() }) }
    )
}

/**
 * The checkbox and the text of an item. While it is written, the buttons of edit mode are below it, because beside them
 * the text has no room. Screen readers have them as actions on every item.
 */
@Composable
private fun ItemRow(checklist: Checklist, item: Checklist.Item, index: Int, onChange: () -> Unit) {
    GivesWhatIsTyped(item.text) { onChange() }
    val move = { step: Int ->
        checklist.move(item, step)
        onChange()
    }
    val remove = {
        checklist.remove(item)
        onChange()
    }
    val steps = listOfNotNull((-1).takeIf { index > 0 }, 1.takeIf { index < checklist.items.lastIndex })
    val removeAction = CustomAccessibilityAction(stringResource(R.string.remove_checklist_item)) {
        remove()
        true
    }
    val actions = moveActions(steps, move) + removeAction
    val name = item.text.text.ifBlank { stringResource(R.string.new_checklist_item) }.toString()
    val state = stringResource(if (item.isDone) R.string.checklist_item_done else R.string.checklist_item_open)
    var isWritten by remember { mutableStateOf(false) }
    val view = remember { BringIntoViewRequester() }
    // With its buttons, and also where it was moved to.
    LaunchedEffect(isWritten, index) { if (isWritten) view.bringIntoView() }
    val style = BreuTheme.typography.body
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    // The checkbox is beside the first line.
    val around = ((LocalMinimumInteractiveComponentSize.current - line) / 2).coerceAtLeast(BreuTheme.spacing.small)
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(view).onFocusChanged { isWritten = it.hasFocus }) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .choice(
                            chosen = item.isDone,
                            kind = CheckboxKind.OnOff,
                            onClick = {
                                item.isDone = !item.isDone
                                onChange()
                            }
                        )
                        // Without the one inside, or TalkBack says twice that it is a checkbox.
                        .clearAndSetSemantics {
                            contentDescription = name
                            // TalkBack says by itself only that a checkbox is checked, and not that one is open.
                            stateDescription = state
                            customActions = actions
                        }
                        .height(line + around * 2)
                        .padding(end = TitleGap),
                contentAlignment = Alignment.Center
            ) {
                BreuCheckbox(item.isDone, CheckboxKind.OnOff)
            }
            ItemField(
                checklist = checklist,
                item = item,
                modifier = Modifier.weight(1f).semantics { customActions = actions }.padding(vertical = around)
            )
        }
        if (isWritten) {
            Row(Modifier.align(Alignment.End)) {
                MoveAndRemoveButtons(
                    name = name,
                    steps = steps,
                    onMove = move,
                    removeLabel = stringResource(R.string.remove_checklist_item_named, name),
                    onRemove = remove
                )
            }
        }
    }
}

/** Enter begins the next item, and in an empty one it ends the writing. */
@Composable
private fun ItemField(checklist: Checklist, item: Checklist.Item, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(checklist.next) {
        if (checklist.next == item) {
            focus.requestFocus()
            checklist.hasFocus(item)
        }
    }
    val focusManager = LocalFocusManager.current
    val enter = {
        if (item.text.text.isBlank()) {
            focusManager.clearFocus()
            checklist.remove(item)
        } else {
            checklist.add(above = item)
        }
    }
    val colors = MaterialTheme.colorScheme
    val style = BreuTheme.typography.body
    val placeholder = stringResource(R.string.new_checklist_item)
    BasicTextField(
        state = item.text,
        modifier =
            Modifier
                .focusRequester(focus)
                // The Enter of a real keyboard is not the action of the one on screen.
                .onPreviewKeyEvent { event ->
                    val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (isEnter && event.type == KeyEventType.KeyDown) enter()
                    isEnter
                }
                .then(modifier)
                // Screen readers read the text itself when there is one.
                .semantics { if (item.text.text.isBlank()) contentDescription = placeholder },
        inputTransformation = OneParagraph.then(ItemLength),
        textStyle =
            style.copy(
                color = if (item.isDone) colors.onSurfaceVariant else colors.onBackground,
                textDecoration = if (item.isDone) TextDecoration.LineThrough else null
            ),
        cursorBrush = SolidColor(colors.onBackground),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next
        ),
        onKeyboardAction = { enter() },
        decorator = { field ->
            Box {
                if (item.text.text.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                field()
            }
        }
    )
}

/** Much more than an item needs. The rest of a longer text that is pasted is left out. */
private val ItemLength = InputTransformation.maxLengthTrim(1_000)

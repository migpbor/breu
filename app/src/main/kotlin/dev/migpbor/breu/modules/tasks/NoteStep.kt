package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.GivesWhatIsTyped
import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenTopLine
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * One note, whose title, text and checklist are changed in their place. The line about a save that failed is below what scrolls, so
 * it is in sight wherever the user writes.
 *
 * @param saved the note as it is saved now, or null when it is not or cannot be read.
 * @param isNew opens the keyboard, once.
 * @param onWrite gets the title, the text and the checklist after each letter and each change of an item.
 * @param onDelete gets whether nothing is written.
 */
@Composable
internal fun NoteStep(
    saved: Note?,
    isNew: Boolean,
    saveFailed: Boolean,
    onWrite: (title: String, text: String, checklist: List<ChecklistItem>) -> Unit,
    onDelete: (isEmpty: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val title = rememberTextFieldState(saved?.title.orEmpty())
    val text = rememberTextFieldState(saved?.text.orEmpty())
    val checklist = rememberChecklist(saved?.checklist.orEmpty())
    val write = { onWrite(title.text.trim().toString(), text.text.toString(), checklist.written) }
    GivesWhatIsTyped(title) { write() }
    GivesWhatIsTyped(text) { write() }
    val currentSaved by rememberUpdatedState(saved)
    val currentWrite by rememberUpdatedState(write)
    // What could not be saved before Breu was left is tried again, and said again.
    LifecycleResumeEffect(title, text, checklist) {
        val isSaved = title.text.trim().contentEquals(currentSaved?.title.orEmpty()) &&
            text.text.contentEquals(currentSaved?.text.orEmpty()) &&
            checklist.written == currentSaved?.checklist.orEmpty()
        if (!isSaved) currentWrite()
        onPauseOrDispose {}
    }
    val focusOfTitle = remember { FocusRequester() }
    val focusOfText = remember { FocusRequester() }
    var opensKeyboard by rememberSaveable { mutableStateOf(isNew) }
    LaunchedEffect(focusOfTitle) {
        if (opensKeyboard) focusOfTitle.requestFocus()
        opensKeyboard = false
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            ScreenColumn {
                ScreenTopLine(
                    back = stringResource(R.string.back),
                    onBack = onBack,
                    onDelete = { onDelete(title.text.isBlank() && text.text.isBlank() && checklist.written.isEmpty()) }
                )
                WritingField(
                    state = title,
                    name = stringResource(R.string.note_title),
                    style = BreuTheme.typography.itemTitle,
                    limits = OneParagraph,
                    modifier = Modifier.mattersNow(MattersNow.Focus).focusRequester(focusOfTitle),
                    imeAction = ImeAction.Next,
                    onKeyboardAction = { focusOfText.requestFocus() }
                )
                WritingField(
                    state = text,
                    name = stringResource(R.string.note_text),
                    style = BreuTheme.typography.body,
                    limits = InputTransformation.maxLength(MOST_LETTERS),
                    modifier = Modifier
                        .heightIn(
                            min =
                                if (checklist.items.isEmpty()) {
                                    LeastTextHeight
                                } else {
                                    LocalMinimumInteractiveComponentSize.current
                                }
                        )
                        .focusRequester(focusOfText)
                )
                ChecklistFields(checklist, onChange = write)
            }
        }
        if (saveFailed) BreuDivider()
        // Always here, so that screen readers hear when it changes.
        Box(Modifier.padding(vertical = if (saveFailed) BreuTheme.spacing.medium else 0.dp)) { SaveFailed(saveFailed) }
    }
}

/** @param name what it is for, which it also shows while it is empty. */
@Composable
private fun WritingField(
    state: TextFieldState,
    name: String,
    style: TextStyle,
    limits: InputTransformation,
    modifier: Modifier,
    imeAction: ImeAction = ImeAction.Default,
    onKeyboardAction: KeyboardActionHandler? = null
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = name },
        inputTransformation = limits,
        textStyle = style.copy(color = colors.onBackground),
        cursorBrush = SolidColor(colors.onBackground),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        onKeyboardAction = onKeyboardAction,
        decorator = { field ->
            Box {
                if (state.text.isEmpty()) Text(name, style = style, color = colors.onSurfaceVariant)
                field()
            }
        }
    )
}

/**
 * So that a tap below a short text also goes on writing it. With more, the keyboard would hide the line that adds an item.
 * With a checklist, that is what goes on.
 */
private val LeastTextHeight = 192.dp

/** About forty pages. Android cannot keep a much longer text while it closes Breu, nor read it from a database. */
private const val MOST_LETTERS = 100_000

package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.LocalMarksAbove
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.ui.theme.BreuPageIndicator
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.PageIndicatorSize

/**
 * The stacks on screen: which module of each one is visible, and which one the finger is on.
 *
 * @param onShow saves the visible module of a stack. It is on screen at once, before it is saved.
 */
internal class Stacks(private val onShow: (instanceId: String) -> Unit) {
    /** The modules shown since this was created, by the id of their place. */
    private val shown = mutableStateMapOf<String, String>()
    private var touched: Pair<PointerId, StackTouch>? = null

    fun shownIn(cell: GridCell): PlacedModule = cell.modules.find { it.instance.id == shown[cell.id] } ?: cell.shown

    /** Shows the next module with 1, or the previous one with -1. False when there is none. */
    fun step(cell: GridCell, step: Int): Boolean {
        val next = next(cell, step) ?: return false
        shown[cell.id] = next.instance.id
        onShow(next.instance.id)
        return true
    }

    fun canStep(cell: GridCell, step: Int): Boolean = next(cell, step) != null

    private fun next(cell: GridCell, step: Int): PlacedModule? =
        cell.modules.getOrNull(cell.modules.indexOf(shownIn(cell)) + step)

    /** The finger went down on a stack, before the page gets the same event. */
    fun touch(pointer: PointerId, stack: StackTouch) {
        touched = pointer to stack
    }

    /** What a sideways swipe of [pointer] does before it changes the page, or null when it began outside a stack. */
    fun touchedBy(pointer: PointerId): StackTouch? = touched?.takeIf { it.first == pointer }?.second
}

/** The stack under a finger. Both take 1 for the next module or -1 for the previous one, and are false without one. */
internal class StackTouch(val canStep: (Int) -> Boolean, val step: (Int) -> Boolean)

/**
 * The visible module of a stack, drawn by [content], with small marks of its position above it. The other modules are
 * not composed, so they read nothing. It takes its whole place, also when the module hides itself, so that the user can
 * always go on to the next one.
 *
 * @param open whether the visible module shows its full content. A closed one takes only the height of its line.
 * @param state what screen readers say about the visible module, after its name and position, or null.
 * @param onStep another module of the stack is now the visible one.
 */
@Composable
internal fun Stack(
    cell: GridCell,
    stacks: Stacks,
    open: Boolean,
    state: String?,
    onStep: () -> Unit,
    content: @Composable (PlacedModule) -> Unit
) {
    val shown = stacks.shownIn(cell)
    val index = cell.modules.indexOf(shown)
    val states = rememberSaveableStateHolder()
    val currentCell by rememberUpdatedState(cell)
    val currentOnStep by rememberUpdatedState(onStep)
    val goTo = { step: Int -> stacks.step(currentCell, step).also { if (it) currentOnStep() } }
    val position = stringResource(
        R.string.stack_position,
        stringResource(shown.module.name),
        index + 1,
        cell.modules.size
    )
    val actions = listOf(R.string.next_module to 1, R.string.previous_module to -1)
        .filter { (_, step) -> index + step in cell.modules.indices }
        .map { (label, step) -> CustomAccessibilityAction(stringResource(label)) { goTo(step) } }
    val closedHeight = LocalMinimumInteractiveComponentSize.current
    val size = if (open) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = closedHeight)
    Box(
        size.pointerInput(stacks) {
            awaitEachGesture {
                val touch = StackTouch(canStep = { stacks.canStep(currentCell, it) }, step = goTo)
                stacks.touch(awaitFirstDown(requireUnconsumed = false).id, touch)
            }
        }
    ) {
        states.SaveableStateProvider(shown.instance.id) {
            CompositionLocalProvider(LocalMarksAbove provides true) { content(shown) }
        }
        StackMarks(
            count = cell.modules.size,
            current = index,
            description = position,
            modifier = Modifier.semantics {
                customActions = actions
                state?.let { stateDescription = it }
                liveRegion = LiveRegionMode.Polite
            }
        )
    }
}

/** They fit in the space that every module leaves empty at its top, so they cover nothing. */
@Composable
internal fun StackMarks(count: Int, current: Int, description: String?, modifier: Modifier = Modifier) =
    BreuPageIndicator(
        count = count,
        current = current,
        description = description,
        size = PageIndicatorSize.Stack,
        modifier = modifier.fillMaxWidth().height(BreuTheme.themeSpacing.small)
    )

/** The names of the modules in this place. */
@Composable
internal fun GridCell.label(): String {
    val names = modules.map { stringResource(it.module.name) }
    return when (names.size) {
        1 -> names[0]
        2 -> stringResource(R.string.two_modules, names[0], names[1])
        else -> stringResource(R.string.three_modules, names[0], names[1], names[2])
    }
}

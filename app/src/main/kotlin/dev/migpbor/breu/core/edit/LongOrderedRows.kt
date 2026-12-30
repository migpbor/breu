package dev.migpbor.breu.core.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlin.math.sign
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch

/** @param note a quiet line below the name. */
internal class LongRow(val id: String, val name: String, val note: String?)

/**
 * A list of any length that the user puts in order, with a handle on each row. It scrolls by itself while a row is held
 * against its top or bottom edge, also when nothing else moves in Breu, because the finger can reach the rest in no other
 * way. Holding a row takes it too, as in [OrderedRows]. Screen readers have the moves as actions.
 *
 * @param rows in the saved order. Only this list changes it while it is on screen.
 * @param hint a quiet line above the list. When a move could not be saved, it says that and the saved order is back.
 * @param onMove saves the order after one row moved, and gives false when it could not.
 */
@Composable
internal fun LongOrderedRows(
    rows: List<LongRow>,
    hint: String,
    onMove: (movedId: String, ids: List<String>) -> Deferred<Boolean>,
    modifier: Modifier = Modifier
) {
    val ids = rows.map { it.id }
    val heights = remember { mutableMapOf<String, Int>() }
    val state = remember { ReorderState(ids, heights) }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(ids, saving, failed) { if (failed && saving == 0) state.reset(to = ids) else state.follow(ids) }
    val finger = remember { Finger() }
    val shown = remember { PlaceToShow() }
    ScrollsAtTheEdges(state, scroll, finger) { heights[it] ?: 0 }

    val save = { id: String ->
        if (state.changed) {
            state.settle()
            // One that fails counts until the ones after it have ended too.
            if (saving++ == 0) failed = false
            val saved = onMove(id, state.order)
            scope.launch {
                if (!saved.await()) failed = true
                saving--
            }
        }
    }
    val byId = rows.associateBy { it.id }
    // A row may be gone before the effect above runs.
    val order = state.order.following(ids)
    KeepsItsPlace(order, scroll, shown)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Note(if (failed) stringResource(R.string.save_failed) else hint)
        }
        LazyColumn(state = scroll, modifier = Modifier.weight(1f, fill = false)) {
            itemsIndexed(order, key = { _, id -> id }) { index, id ->
                RowWithHandle(
                    row = byId.getValue(id),
                    index = index,
                    count = order.size,
                    dragged = state.dragged == id,
                    onDrag = { by ->
                        if (state.dragged != id) finger.y = scroll.middleOf(id)
                        finger.y += by
                        state.drag(id, by)
                    },
                    onDrop = {
                        state.drop()
                        save(id)
                    },
                    onMoveTo = { to ->
                        shown.place = to
                        state.move(id, to - index)
                        save(id)
                    },
                    modifier = Modifier.onSizeChanged { heights[id] = it.height }
                )
            }
        }
    }
}

/** Where the finger that drags a row is, from the top of the list. */
private class Finger {
    var y by mutableFloatStateOf(0f)
}

/** Where a screen reader moved a row to, until it is on screen. */
private class PlaceToShow {
    var place: Int? = null
}

/**
 * Without this the list would follow the row at its top, when that is the one that moves. Only once the new order is
 * composed, because the list may still be measured with the old one after the move.
 */
@Composable
private fun KeepsItsPlace(order: List<String>, scroll: LazyListState, shown: PlaceToShow) {
    val drawn = remember { mutableListOf<String>().apply { addAll(order) } }
    SideEffect {
        if (drawn == order) return@SideEffect
        drawn.clear()
        drawn.addAll(order)
        val place = shown.place
        shown.place = null
        if (place == null) {
            scroll.requestScrollToItem(scroll.firstVisibleItemIndex, scroll.firstVisibleItemScrollOffset)
        } else {
            scroll.show(place)
        }
    }
}

private fun LazyListState.middleOf(id: String): Float =
    layoutInfo.visibleItemsInfo.find { it.key == id }?.let { it.offset + it.size / 2f } ?: 0f

/** Keeps the row that a screen reader moved [to] a place on screen, and with it the focus of the screen reader. */
private fun LazyListState.show(to: Int) {
    val whole = layoutInfo.visibleItemsInfo.filter {
        it.offset >= layoutInfo.viewportStartOffset && it.offset + it.size <= layoutInfo.viewportEndOffset
    }.map { it.index }
    when {
        to in whole -> requestScrollToItem(firstVisibleItemIndex, firstVisibleItemScrollOffset)
        whole.isEmpty() || to < whole.first() -> requestScrollToItem(to)
        else -> requestScrollToItem((to - whole.size + 1).coerceAtLeast(0))
    }
}

/** Runs only while the dragged row is held over an edge and there is more of the list behind it. */
@Composable
private fun ScrollsAtTheEdges(state: ReorderState, scroll: LazyListState, finger: Finger, heightOf: (String) -> Int) {
    // As a part of the row, below the list, or above it when negative.
    val beyondEdge = {
        val half = (state.dragged?.let(heightOf) ?: 0) / 2f
        val above = finger.y - half - scroll.layoutInfo.viewportStartOffset
        val below = finger.y + half - scroll.layoutInfo.viewportEndOffset
        when {
            half == 0f -> 0f
            above < 0 -> above / half
            below > 0 -> below / half
            else -> 0f
        }
    }
    val direction by remember(state, scroll) { derivedStateOf { sign(beyondEdge()) } }
    val fastest = with(LocalDensity.current) { FastestScroll.toPx() }
    LaunchedEffect(direction) {
        if (direction == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        var goesOn = true
        while (goesOn) {
            // Moves the row in the same frame, so that it never leaves the finger.
            withFrameNanos { now ->
                val id = state.dragged
                val speed = (beyondEdge() * direction).coerceIn(SLOWEST_PART, 1f) * fastest
                val scrolled = scroll.dispatchRawDelta(direction * speed * (now - last) / NANOS_IN_SECOND)
                goesOn = id != null && (scrolled != 0f || now == last)
                if (id != null && scrolled != 0f) state.drag(id, scrolled)
                last = now
            }
        }
    }
}

@Composable
private fun RowWithHandle(
    row: LongRow,
    index: Int,
    count: Int,
    dragged: Boolean,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
    onMoveTo: (Int) -> Unit,
    modifier: Modifier
) {
    val moves = buildList {
        if (index > 0) {
            add(stringResource(R.string.move_up) to index - 1)
            add(stringResource(R.string.move_to_top) to 0)
        }
        if (index < count - 1) {
            add(stringResource(R.string.move_down) to index + 1)
            add(stringResource(R.string.move_to_end) to count - 1)
        }
    }.map { (label, to) ->
        CustomAccessibilityAction(label) {
            onMoveTo(to)
            true
        }
    }
    val place = stringResource(R.string.place_in_list, index + 1, count)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (dragged) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                shape = BreuTheme.shapes.other
            )
            .semantics(mergeDescendants = true) {
                customActions = moves
                stateDescription = place
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .draggedInOrder(afterHold = true, onDrag, onDrop)
                .heightIn(min = RowHeight)
                .padding(vertical = BreuTheme.spacing.small),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = row.name,
                style = BreuTheme.typography.entry,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (row.note != null) Note(row.note)
        }
        Box(
            modifier = Modifier
                .testTag("handle ${row.name}")
                .draggedInOrder(afterHold = false, onDrag, onDrop)
                .size(width = LocalMinimumInteractiveComponentSize.current, height = RowHeight),
            contentAlignment = Alignment.CenterEnd
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** As an item with a line below its name in edit mode. */
private val RowHeight = 64.dp

/** In a second: about twenty rows, so that a hundred books take a few seconds. */
private val FastestScroll = 1300.dp

/** Of [FastestScroll], for a row that is barely over the edge. */
private const val SLOWEST_PART = 0.15f

private const val NANOS_IN_SECOND = 1_000_000_000f

package dev.migpbor.breu.core.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The order of a list while one of its rows is dragged. A row changes place at once when the finger passes the middle
 * of the next one; nothing slides in between.
 *
 * @param heights the height of each row, by id.
 */
internal class ReorderState(private var saved: List<String>, private val heights: Map<String, Int>) {
    var order by mutableStateOf(saved)
        private set

    var dragged by mutableStateOf<String?>(null)
        private set

    val changed: Boolean
        get() = order != saved

    /** How far the finger is from the middle of the dragged row. */
    private var distance = 0f

    fun drag(id: String, delta: Float) {
        if (dragged != id) {
            dragged = id
            distance = 0f
        }
        distance += delta
        while (true) {
            val step = if (distance > 0) 1 else -1
            val height = order.getOrNull(order.indexOf(id) + step)?.let(heights::get) ?: return
            if (distance * step <= height / 2f) return
            move(id, step)
            distance -= height * step
        }
    }

    fun drop() {
        dragged = null
    }

    /** Moves the row by [step] places, up when it is negative. */
    fun move(id: String, step: Int) {
        val from = order.indexOf(id)
        val to = from + step
        if (from < 0 || to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** The order of now is being saved, so [changed] is about what comes after it. */
    fun settle() {
        saved = order
    }

    /** Back to what is saved. */
    fun reset(to: List<String> = saved) {
        saved = to
        order = to
    }

    /** The rows are now [ids]. The ones that stay keep the order of here. */
    fun follow(ids: List<String>) {
        saved = saved.following(ids)
        order = order.following(ids)
    }
}

/** Only what [ids] has, with what is new at the end. */
internal fun List<String>.following(ids: List<String>): List<String> {
    val present = ids.toSet()
    return filter { it in present } + (ids - toSet())
}

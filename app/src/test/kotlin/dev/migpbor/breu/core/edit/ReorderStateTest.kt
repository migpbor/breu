package dev.migpbor.breu.core.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReorderStateTest {
    private val state = ReorderState(listOf("a", "b", "c"), mapOf("a" to 100, "b" to 100, "c" to 200))

    @Test
    fun rowMovesAtTheMiddleOfTheNextOne() {
        state.drag("a", 50f)
        assertEquals(listOf("a", "b", "c"), state.order)
        state.drag("a", 1f)
        assertEquals(listOf("b", "a", "c"), state.order)
        state.drag("a", -2f)
        assertEquals(listOf("a", "b", "c"), state.order)
        assertFalse(state.changed)
    }

    @Test
    fun oneLongDragPassesSeveralRowsAndStopsAtTheEnds() {
        state.drag("a", 1_000f)
        assertEquals(listOf("b", "c", "a"), state.order)
        state.drag("a", -2_000f)
        assertEquals(listOf("a", "b", "c"), state.order)
    }

    @Test
    fun resetGoesBackToTheSavedOrder() {
        state.drag("c", -151f)
        state.drop()
        assertNull(state.dragged)
        assertTrue(state.changed)
        state.reset()
        assertEquals(listOf("a", "b", "c"), state.order)
    }

    @Test
    fun aListThatChangesKeepsTheOrderOfTheRowsThatStay() {
        state.move("c", -2)
        state.follow(listOf("a", "c", "new"))
        assertEquals(listOf("c", "a", "new"), state.order)
        assertTrue(state.changed)
        state.settle()
        assertFalse(state.changed)
        state.move("new", -2)
        state.reset()
        assertEquals(listOf("c", "a", "new"), state.order)
    }

    @Test
    fun movesPastTheEndsDoNothing() {
        state.move("a", -1)
        state.move("c", 1)
        state.move("gone", 1)
        assertFalse(state.changed)
    }
}

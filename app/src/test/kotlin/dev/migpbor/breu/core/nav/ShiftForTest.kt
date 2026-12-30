package dev.migpbor.breu.core.nav

import org.junit.Assert.assertEquals
import org.junit.Test

/** How far the page moves for the field being typed in. The keyboard leaves the first 700 pixels. */
class ShiftForTest {
    private fun shift(top: Int, bottom: Int, field: Int?) = shiftFor(top, bottom, field, visible = 700)

    @Test
    fun withoutAFieldTheWholeModuleComesAboveTheKeyboard() {
        assertEquals(0, shift(top = 400, bottom = 700, field = null))
        assertEquals(300, shift(top = 400, bottom = 1000, field = null))
    }

    @Test
    fun aFieldInSightMovesNothing() {
        assertEquals(0, shift(top = 0, bottom = 1500, field = 200))
        assertEquals(0, shift(top = 500, bottom = 1500, field = 200))
    }

    @Test
    fun aHiddenFieldBringsAsMuchOfTheModuleAsFits() {
        // All of it.
        assertEquals(300, shift(top = 600, bottom = 1000, field = 200))
        // It is taller than the room, so it begins at the top.
        assertEquals(600, shift(top = 600, bottom = 1500, field = 200))
    }

    @Test
    fun theFieldIsInSightEvenWhenTheTopOfTheModuleIsNot() {
        assertEquals(500, shift(top = 100, bottom = 1500, field = 1100))
    }
}

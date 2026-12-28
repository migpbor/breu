package dev.migpbor.breu.core.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which item has the focus, for every place of a list, one pixel after the other. */
class FocusedStopTest {
    /** @param heights of the items. The ones in [headings] never have the focus. */
    private class FakeList(
        val heights: List<Int>,
        val headings: Set<Int> = emptySet(),
        val screen: Int = 600,
        val endSpace: Int = 0
    ) {
        val count = heights.size - headings.size
        val end = (heights.sum() + endSpace - screen).coerceAtLeast(0)
        private val tops = heights.runningFold(0, Int::plus)
        private val apps = heights.indices.filter { it !in headings }

        fun topOf(stop: Int) = tops[apps[stop]]

        fun at(scroll: Int) = ListInView(
            stops = apps.mapIndexed { stop, item -> Stop(stop, tops[item] - scroll, heights[item]) }
                .filter { it.top < screen && it.top + it.height > 0 },
            bottom = screen,
            count = count
        )

        fun focusAt(scroll: Int, start: FocusStart = FocusStart()) = checkNotNull(at(scroll).focused(start))
    }

    /** Apps of three heights with a heading before every seventh one. */
    private val mixed = List(90) { if (it > 0 && it % 7 == 0) 44 else listOf(48, 48, 64, 48, 88)[it % 5] }
        .let { FakeList(it, headings = it.indices.filter { place -> place > 0 && place % 7 == 0 }.toSet()) }

    /** So that the last app reaches the top. */
    private val withEndSpace = FakeList(mixed.heights, mixed.headings, endSpace = 600 - mixed.heights.last())
    private val covers = FakeList(List(20) { 165 + it % 3 * 14 })

    private fun assertInOrder(list: FakeList, scrolls: IntRange, start: FocusStart = FocusStart()): List<Int> {
        val focus = scrolls.map { list.focusAt(it, start) }
        focus.zipWithNext().forEach { (one, next) ->
            assertTrue("${one.index} to ${next.index}", next.index - one.index in 0..1)
        }
        // At most the small part of it that the focus leaves behind at an edge.
        focus.forEach {
            assertTrue("$it", it.top >= -0.11 * it.height && it.top + it.height <= list.screen + 0.11 * it.height)
        }
        return focus.map { it.index }
    }

    @Test
    fun itGoesFromTheFirstToTheLastWithoutSkippingAny() {
        for (list in listOf(mixed, covers)) {
            val focus = assertInOrder(list, 0..list.end)
            assertEquals((0 until list.count).toList(), focus.distinct())
            assertEquals("At the top", 0, focus.first())
            assertEquals("In the middle", list.count / 2.0, focus[list.end / 2].toDouble(), list.count * 0.05)
            assertEquals("At the end", list.count - 1, focus.last())
        }
    }

    @Test
    fun itAlsoShowsHowFarTheListHasGone() {
        for (share in listOf(0.25, 0.5, 0.75)) {
            val stop = mixed.focusAt((mixed.end * share).toInt())
            assertEquals(share, (stop.top + stop.height / 2.0) / mixed.screen, 0.08)
        }
    }

    @Test
    fun aListThatDoesNotScrollHasTheFirstItemInFocus() {
        assertEquals(0, FakeList(List(3) { 48 }).focusAt(0).index)
        assertEquals("As tall as the screen", 0, FakeList(List(10) { 60 }).focusAt(0).index)
        assertEquals("With room after it", 0, FakeList(List(3) { 48 }, endSpace = 552).focusAt(0).index)
        assertNull("Without items", ListInView(emptyList(), 600, 0).focused())
    }

    /** Then the item itself is as much on screen as it can be. */
    @Test
    fun itIsOnScreenAlsoWhenOneItemIsTallerThanTheList() {
        val list = FakeList(List(12) { 165 }, screen = 100)
        val focus = (0..list.end).map(list::focusAt)
        assertEquals((0..11).toList(), focus.map { it.index }.distinct())
        assertTrue(focus.all { it.top < 100 && it.top + it.height > 0 })
    }

    @Test
    fun scrollingGoesOnFromTheAppThatALetterChose() {
        val list = withEndSpace
        for (chosen in listOf(0, 20, 45, 60)) {
            val from = list.topOf(chosen)
            val start = FocusStart(chosen)
            assertEquals(chosen, list.focusAt(from, start).index)
            assertEquals((chosen until list.count).toList(), assertInOrder(list, from..list.end, start).distinct())
            assertEquals((0..chosen).toList(), assertInOrder(list, 0..from, start).distinct())
        }
    }

    /** There is no room to go down the screen, but the list can still go up to its last app. */
    @Test
    fun afterOneOfTheLastLettersTheFocusStaysAtTheTop() {
        val list = withEndSpace
        val chosen = list.count - 4
        val from = list.topOf(chosen)
        val focus = assertInOrder(list, from..list.end, FocusStart(chosen, staysOnTop = true))
        assertEquals((chosen until list.count).toList(), focus.distinct())
    }
}

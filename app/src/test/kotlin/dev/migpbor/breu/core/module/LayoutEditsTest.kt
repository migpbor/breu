package dev.migpbor.breu.core.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutEditsTest {
    private val toggle = Setting.Toggle(key = "seconds", label = 0, default = false, batteryImpact = false)

    private val layout = Layout(
        navigation = NavigationStyle.Tabs,
        pages = listOf(
            Page("home", name = "Home", modules = modules("clock_1", "future_1", "favorites_1", "clock_2")),
            Page("apps", modules = modules(BOOK, LIST))
        )
    )

    private fun modules(vararg ids: String) = ids.map { ModuleInstance(it, it.substringBeforeLast('_')) }

    private fun Layout.ids(page: Int) = pages[page].modules.map { it.id }

    @Test
    fun addedModuleGoesLastWithAnIdOfItsOwn() {
        val added = layout.adding("apps", "clock")
        assertEquals(listOf(BOOK, LIST, "clock_3"), added.ids(1))
        assertEquals(ModuleInstance("clock_3", "clock"), added.pages[1].modules.last())
        assertEquals(layout.pages[0], added.pages[0])
    }

    @Test
    fun removingTakesOnlyThatModule() =
        assertEquals(listOf("clock_1", "future_1", "favorites_1"), layout.removing("clock_2").ids(0))

    /** The search reaches every app, so nothing on a page has to stay. */
    @Test
    fun theLastAppListCanBeRemoved() {
        val removed = layout.removing(LIST)
        assertEquals(listOf(BOOK), removed.ids(1))
        assertEquals(removed, removed.repaired())
    }

    @Test
    fun reorderingLeavesTheOtherModulesInPlace() {
        val reordered = layout.reordering("home", listOf("clock_2", "clock_1", "favorites_1"))
        assertEquals(listOf("clock_2", "future_1", "clock_1", "favorites_1"), reordered.ids(0))
        assertEquals(layout.pages[1], reordered.pages[1])
    }

    @Test
    fun reorderingSkipsAModuleThatIsGone() {
        val reordered = layout.reordering("apps", listOf("gone", LIST, BOOK))
        assertEquals(listOf(LIST, BOOK), reordered.ids(1))
    }

    @Test
    fun configuringChangesOneInstanceOnly() {
        val configured = layout.configuring("clock_2") { it.with(toggle, true) }
        assertEquals(listOf(false, false, false, true), configured.pages[0].modules.map { it.settings[toggle] })
    }

    @Test
    fun movedModuleGoesLastWithItsIdAndSettings() {
        val configured = layout.configuring("clock_1") { it.with(toggle, true) }
        val moved = configured.moving("clock_1", "apps")
        assertEquals(listOf("future_1", "favorites_1", "clock_2"), moved.ids(0))
        assertEquals(configured.pages[1].modules + configured.pages[0].modules[0], moved.pages[1].modules)
    }

    @Test
    fun movingLeavesUnknownModulesInPlaceOnBothPages() {
        val both = layout.adding("apps", "future").adding("apps", "clock")
        assertEquals(listOf(BOOK, LIST, "future_2", "clock_3"), both.ids(1))
        val moved = both.moving("favorites_1", "apps").moving(BOOK, "home")
        assertEquals(listOf("clock_1", "future_1", "clock_2", BOOK), moved.ids(0))
        assertEquals(listOf(LIST, "future_2", "clock_3", "favorites_1"), moved.ids(1))
    }

    @Test
    fun movingToTheSamePageOrWithSomethingGoneChangesNothing() {
        assertEquals(layout, layout.moving("clock_1", "home"))
        assertEquals(layout, layout.moving("clock_1", "gone"))
        assertEquals(layout, layout.moving("gone", "apps"))
    }

    @Test
    fun addedPageGoesLastEmptyAndWithAnIdOfItsOwn() {
        val taken = layout.copy(pages = listOf(Page("page_2"), Page("page_1")) + layout.pages)
        val added = taken.addingPage().addingPage()
        assertEquals(taken.pages + Page("page_3") + Page("page_4"), added.pages)
    }

    @Test
    fun renamingChangesOnlyTheNameOfThatPage() {
        val renamed = layout.renaming("apps", " Meus apps ")
        assertEquals(listOf(layout.pages[0], layout.pages[1].copy(name = "Meus apps")), renamed.pages)
        assertEquals(layout, layout.renaming("gone", "Name"))
    }

    @Test
    fun blankNameIsRemoved() {
        for (name in listOf("", "  ")) assertEquals(null, layout.renaming("home", name).pages[0].name)
    }

    private fun Layout.pageIds() = pages.map { it.id }

    @Test
    fun reorderingPagesKeepsTheirContentAndLeavesTheOthersInPlace() {
        val three = layout.addingPage()
        val reordered = three.reorderingPages(listOf("page_1", "gone", "home"))
        assertEquals(listOf(three.pages[2], three.pages[1], three.pages[0]), reordered.pages)
    }

    @Test
    fun deletingTakesOnlyThatPage() {
        assertTrue(layout.canDelete("home"))
        assertEquals(listOf(layout.pages[1]), layout.deletingPage("home").pages)
        assertEquals(layout, layout.deletingPage("gone"))
    }

    @Test
    fun theStartPageStaysTheSameWhenThePagesMoveAndIsTheFirstAgainWhenItIsDeleted() {
        assertEquals(0, layout.startIndex)
        val started = layout.startingAt("apps")
        assertEquals(1, started.startIndex)
        assertEquals(0, started.reorderingPages(listOf("apps", "home")).startIndex)
        assertEquals("apps", started.deletingPage("home").start)
        val without = started.deletingPage("apps")
        assertEquals(null, without.start)
        assertEquals(0, without.startIndex)
        assertEquals(layout, layout.startingAt("gone").repaired())
    }

    /** Whatever happens to the pages, in any order, Home opens the page that the user chose while it exists. */
    @Test
    fun theStartPageIsCorrectAfterRenamingMovingAndDeletingPages() {
        val pages = listOf("a", "b", "c", "d").map { Page(it) }
        for (chosen in pages.map { it.id }) {
            val started = Layout(pages = pages).startingAt(chosen)
            fun Layout.startId() = this.pages[startIndex].id
            for (other in pages.map { it.id } - chosen) {
                val changed = started
                    .renaming(chosen, "Start")
                    .renaming(other, "Start")
                    .reorderingPages(listOf("d", "c", "b", "a"))
                    .deletingPage(other)
                    .addingPage()
                assertEquals(chosen, changed.startId())
                assertEquals(chosen, changed.repaired().startId())
                // Then the first one is, and not the new page or the one in the same place.
                assertEquals(changed.pages.first { it.id != chosen }.id, changed.deletingPage(chosen).startId())
            }
        }
    }

    @Test
    fun thePageWithTheOnlyAppListCanBeDeleted() {
        assertTrue(layout.canDelete("apps"))
        assertEquals(listOf("home"), layout.deletingPage("apps").pageIds())
    }

    @Test
    fun lastPageCannotBeDeleted() {
        val one = layout.deletingPage("home")
        assertFalse(one.canDelete("apps"))
        assertEquals(one, one.deletingPage("apps"))
    }

    private companion object {
        const val BOOK = "current_book_1"
        const val LIST = "app_list_1"
    }
}

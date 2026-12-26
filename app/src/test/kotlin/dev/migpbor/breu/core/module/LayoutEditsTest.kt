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
            Page("apps", modules = modules(SEARCH, LIST))
        )
    )

    private fun modules(vararg ids: String) = ids.map { ModuleInstance(it, it.substringBeforeLast('_')) }

    private fun Layout.ids(page: Int) = pages[page].modules.map { it.id }

    @Test
    fun addedModuleGoesLastWithAnIdOfItsOwn() {
        val added = layout.adding("apps", "clock")
        assertEquals(listOf(SEARCH, LIST, "clock_3"), added.ids(1))
        assertEquals(ModuleInstance("clock_3", "clock"), added.pages[1].modules.last())
        assertEquals(layout.pages[0], added.pages[0])
    }

    @Test
    fun removingTakesOnlyThatModule() =
        assertEquals(listOf("clock_1", "future_1", "favorites_1"), layout.removing("clock_2").ids(0))

    @Test
    fun lastAppAccessCannotBeRemoved() {
        for ((first, last) in listOf(SEARCH to LIST, LIST to SEARCH)) {
            assertTrue(layout.canRemove(last))
            val one = layout.removing(first)
            assertEquals(listOf(last), one.ids(1))
            assertFalse(one.canRemove(last))
            assertEquals(one, one.removing(last))
            assertTrue(one.canRemove("clock_1"))
        }
    }

    @Test
    fun appAccessOnAnotherPageCounts() {
        val elsewhere = layout.adding("home", AppAccess.APP_LIST)
        val emptied = elsewhere.removing(SEARCH).removing(LIST)
        assertEquals(emptyList<String>(), emptied.ids(1))
        assertFalse(emptied.canRemove("app_list_2"))
    }

    @Test
    fun reorderingLeavesTheOtherModulesInPlace() {
        val reordered = layout.reordering("home", listOf("clock_2", "clock_1", "favorites_1"))
        assertEquals(listOf("clock_2", "future_1", "clock_1", "favorites_1"), reordered.ids(0))
        assertEquals(layout.pages[1], reordered.pages[1])
    }

    @Test
    fun reorderingSkipsAModuleThatIsGone() {
        val reordered = layout.reordering("apps", listOf("gone", LIST, SEARCH))
        assertEquals(listOf(LIST, SEARCH), reordered.ids(1))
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
        assertEquals(listOf(SEARCH, LIST, "future_2", "clock_3"), both.ids(1))
        val moved = both.moving("favorites_1", "apps").moving(SEARCH, "home")
        assertEquals(listOf("clock_1", "future_1", "clock_2", SEARCH), moved.ids(0))
        assertEquals(listOf(LIST, "future_2", "clock_3", "favorites_1"), moved.ids(1))
    }

    @Test
    fun onlyAppAccessCanMove() {
        for ((other, only) in listOf(SEARCH to LIST, LIST to SEARCH)) {
            val moved = layout.removing(other).moving(only, "home")
            assertEquals(listOf("clock_1", "future_1", "favorites_1", "clock_2", only), moved.ids(0))
            assertEquals(emptyList<String>(), moved.ids(1))
            assertEquals(moved, moved.repaired())
        }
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
        assertEquals(null, layout.lockOf("home"))
        assertEquals(listOf(layout.pages[1]), layout.deletingPage("home").pages)
        assertEquals(layout, layout.deletingPage("gone"))
    }

    @Test
    fun onlyPageThatReachesTheAppsCannotBeDeleted() {
        assertEquals(PageLock.LastAppAccess, layout.lockOf("apps"))
        assertEquals(layout, layout.deletingPage("apps"))

        for (access in AppAccess.moduleIds) {
            val elsewhere = layout.adding("home", access)
            assertEquals(null, elsewhere.lockOf("apps"))
            assertEquals(listOf("home"), elsewhere.deletingPage("apps").pageIds())
        }
    }

    @Test
    fun lastPageCannotBeDeleted() {
        val one = layout.deletingPage("home")
        assertEquals(PageLock.LastPage, one.lockOf("apps"))
        assertEquals(one, one.deletingPage("apps"))
    }

    private companion object {
        const val SEARCH = "app_search_1"
        const val LIST = "app_list_1"
    }
}

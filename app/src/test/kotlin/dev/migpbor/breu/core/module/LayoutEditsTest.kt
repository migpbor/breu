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

    private companion object {
        const val SEARCH = "app_search_1"
        const val LIST = "app_list_1"
    }
}

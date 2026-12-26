package dev.migpbor.breu.core.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val toggle = Setting.Toggle(key = "seconds", label = 0, default = false, batteryImpact = true)
    private val clock = ModuleInstance("a", "clock", ModuleSettings().with(toggle, true))
    private val appList = ModuleInstance("b", AppAccess.APP_LIST)

    @Test
    fun roundTripsThroughJson() = NavigationStyle.entries.forEach { style ->
        val layout = Layout(
            navigation = style,
            pages = listOf(Page("1", name = "Leitura", modules = listOf(clock)), Page("2", modules = listOf(appList)))
        )
        val read = Layout.fromJson(layout.toJson())
        assertEquals(layout, read)
        assertTrue(read.pages[0].modules[0].settings[toggle])
    }

    @Test
    fun jsonAlwaysHoldsTheVersion() = assertTrue("\"version\":${Layout.CURRENT_VERSION}" in Layout().toJson())

    @Test
    fun pageNameIsOptional() {
        assertNull(Page("1").name)
        assertNull(Layout.fromJson("""{"pages":[{"id":"1"}]}""").pages.single().name)
    }

    @Test
    fun unknownKeysAndValuesDoNotFail() {
        val json = """{"version":1,"navigation":"Carousel","future":1,"pages":[{"id":"1","modules":[],"color":2}]}"""
        assertEquals(Layout(version = 1, pages = listOf(Page("1"))), Layout.fromJson(json))
    }

    @Test
    fun invalidJsonIsRejected() {
        listOf("", "{", "[]", """{"pages":[{}]}""").forEach { json ->
            assertThrows(IllegalArgumentException::class.java) { Layout.fromJson(json) }
        }
    }

    @Test
    fun layoutWithoutAppAccessGetsTheAppListOnANewPage() {
        val layout = Layout(pages = listOf(Page("1", modules = listOf(clock, ModuleInstance("f", "favorites")))))
        assertFalse(layout.hasAppAccess)

        val repaired = layout.repaired()
        assertTrue(repaired.hasAppAccess)
        assertEquals(layout.pages, repaired.pages.dropLast(1))
        assertEquals(listOf(AppAccess.APP_LIST), repaired.pages.last().modules.map { it.moduleId })
    }

    @Test
    fun emptyLayoutGetsTheAppList() = assertTrue(Layout().repaired().hasAppAccess)

    @Test
    fun repairNeverReusesAnId() {
        val once = Layout().repaired()
        val emptied = once.copy(
            pages = once.pages.map { page -> page.copy(modules = page.modules.map { it.copy(moduleId = "clock") }) }
        )
        val again = emptied.repaired()
        assertEquals(2, again.pages.map { it.id }.toSet().size)
        assertEquals(2, again.pages.flatMap { it.modules }.map { it.id }.toSet().size)
    }

    @Test
    fun eitherAppAccessModuleIsEnough() = AppAccess.moduleIds.forEach { id ->
        val layout = Layout(pages = listOf(Page("1", modules = listOf(ModuleInstance("a", id)))))
        assertEquals(layout, layout.repaired())
    }
}

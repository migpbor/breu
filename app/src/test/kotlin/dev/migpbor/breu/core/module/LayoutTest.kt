package dev.migpbor.breu.core.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val toggle = Setting.Toggle(key = "seconds", label = 0, default = false, batteryImpact = true)
    private val clock = ModuleInstance("a", "clock", ModuleSettings().with(toggle, true))
    private val appList = ModuleInstance("b", ModuleIds.APP_LIST)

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
    fun layoutWithoutAWayToTheAppsStaysAsItIs() {
        val layout = Layout(pages = listOf(Page("1", modules = listOf(clock)), Page("2")))
        assertEquals(layout, layout.repaired())
    }

    @Test
    fun layoutWithoutPagesGetsOneWithTheAppList() {
        val repaired = Layout(theme = ThemeStyle.Light).repaired()
        assertEquals(listOf(ModuleIds.APP_LIST), repaired.pages.single().modules.map { it.moduleId })
        assertEquals(ThemeStyle.Light, repaired.theme)
        assertEquals(repaired, repaired.repaired())
    }

    /** The page of a search alone stays, empty, and so does everything around it. */
    @Test
    fun onlyTheOldSearchModuleIsLost() {
        val layout = Layout(
            version = 2,
            navigation = NavigationStyle.Tabs,
            theme = ThemeStyle.Light,
            pages = listOf(
                Page("1", name = "Busca", modules = listOf(ModuleInstance("s1", "app_search"))),
                Page("2", modules = listOf(clock, ModuleInstance("s2", "app_search"), appList)),
                Page("3", modules = listOf(ModuleInstance("c", "from_the_future")))
            )
        )
        val expected = layout.copy(
            pages = listOf(Page("1", name = "Busca"), Page("2", modules = listOf(clock, appList)), layout.pages[2])
        )
        assertEquals(expected, layout.repaired())
        assertEquals(expected, expected.repaired())
    }
}

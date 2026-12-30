package dev.migpbor.breu.core.module

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.reading.RecentBooksModule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The colors that the settings of Breu show are the settings of the modules, and nothing else is saved. */
@RunWith(AndroidJUnit4::class)
class ContentColorTest {
    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private fun styled(style: AppStyle) = ModuleSettings().with(AppStyle.setting, style.id)

    private fun Layout.isInColor() = colors(registry).associate { it.placed.instance.id to it.color.isOn }

    /** A new module with a setting about color needs an answer here too. */
    @Test
    fun everyModuleWithColorOffersIt() {
        // Recent books start as titles alone, which have nothing in color.
        val covers = ModuleSettings().with(RecentBooksModule.style, "covers")
        val withColor = registry.modules
            .filter { it.colorOf(ModuleSettings()) != null || it.colorOf(covers) != null }
            .map { it.id }
            .toSet()
        assertEquals(
            setOf("current_book", "recent_books", "library", "favorites", "app_list", "calendar", "tasks", "widget"),
            withColor
        )
        assertEquals(
            "What can cost more battery",
            registry.modules.filter {
                it.hasBatteryImpact
            }.map { it.id }.toSet(),
            withColor
        )
    }

    private val BreuModule.hasBatteryImpact
        get() = settings.any { it.batteryImpact }

    @Test
    fun turningTheColorChangesOnlyTheSettingOfTheModule() {
        for (module in registry.modules) {
            val settings = ModuleSettings()
            val color = module.colorOf(settings) ?: continue
            val turned = color.turned(!color.isOn)
            assertEquals(module.id, !color.isOn, module.colorOf(turned)?.isOn)
            val changed = module.settings.filter { turned.differsIn(it) }
            assertEquals("${module.id} changes one setting", 1, changed.size)
            assertEquals(module.id, color.isOn, module.colorOf(color.turned(color.isOn))?.isOn)
        }
    }

    private fun ModuleSettings.differsIn(setting: Setting<*>) = this[setting] != ModuleSettings()[setting]

    /** The style stays between icons and markers, and text has nothing to color. */
    @Test
    fun theColorOfAppsFollowsTheirStyle() {
        val module = checkNotNull(registry.find(ModuleIds.FAVORITES))
        for ((color, gray) in listOf(AppStyle.ColorIcons to AppStyle.GrayIcons, AppStyle.Dots to AppStyle.GrayDots)) {
            assertEquals(styled(gray), module.colorOf(styled(color))?.turned(false))
            assertEquals(styled(color), module.colorOf(styled(gray))?.turned(true))
        }
        assertNull(module.colorOf(styled(AppStyle.TextOnly)))
    }

    private val layout = Layout(
        pages = listOf(
            Page("one", modules = listOf(ModuleInstance("a", "favorites"), ModuleInstance("b", "clock"))),
            Page("two", modules = listOf(ModuleInstance("c", "favorites", styled(AppStyle.Dots)))),
            Page("three", modules = listOf(ModuleInstance("d", "current_book"), ModuleInstance("e", "later_version")))
        )
    )

    @Test
    fun onlyTheNamedModulesChange() {
        assertEquals(mapOf("a" to true, "c" to true, "d" to true), layout.isInColor())
        val changed = layout.coloring(listOf("c", "b", "e", "gone"), on = false, registry)
        assertEquals(layout.configuring("c") { styled(AppStyle.GrayDots) }, changed)
    }

    /** Between "Make everything gray" and its undo, the style of a module can change in edit mode. */
    @Test
    fun aModuleThatLostItsColorOrItsPlaceStaysAsItIs() {
        val gray = layout.coloring(listOf("a", "c", "d"), on = false, registry)
        val changed = gray.configuring("a") { styled(AppStyle.TextOnly) }.removing("d")
        val undone = changed.coloring(listOf("a", "c", "d"), on = true, registry)
        assertEquals(mapOf("c" to true), undone.isInColor())
        assertEquals(changed.configuring("c") { styled(AppStyle.Dots) }, undone)
    }

    /** What the user chose about color, read from the text of the settings as the versions before saved them. */
    private fun ModuleInstance.hadColor(): Boolean? {
        val values = Json.encodeToJsonElement(ModuleSettings.serializer(), settings).jsonObject
        fun saved(key: String) = values[key]?.jsonPrimitive?.content
        return when (moduleId) {
            "current_book", "library" -> saved("cover_color") != "false"

            // Titles alone have nothing in color.
            "recent_books" -> if (saved("style") == "covers") saved("cover_color") != "false" else null

            "widget" -> saved("color") == "true"

            "calendar" -> saved("item_color") != "false"

            "tasks" -> saved("list_color") != "false"

            "favorites", "app_list" -> when (saved("style")) {
                null, "color_icons", "dots" -> true
                "gray_icons", "gray_dots" -> false
                else -> null
            }

            else -> null
        }
    }

    /** What a phone already has: the choices of each module show in the settings of Breu as they were saved. */
    @Test
    fun layoutsOfEveryVersionKeepTheirChoices() {
        for (version in 1..Layout.CURRENT_VERSION) {
            val file = checkNotNull(javaClass.getResource("/layout/version_$version.json")) { "Version $version" }
            val saved = Layout.fromJson(file.readText()).repaired().migrated()
            val expected = saved.instances.mapNotNull { module -> module.hadColor()?.let { module.id to it } }.toMap()
            val colors = saved.isInColor()
            assertTrue("Version $version has something in color", true in expected.values)
            assertEquals("Version $version", expected, colors)

            val before = colors.filterValues { it }.keys
            val undone = saved.coloring(before, on = false, registry).coloring(before, on = true, registry)
            assertEquals("Version $version", colors, undone.isInColor())
            assertEquals("Version $version", saved.styles(), undone.styles())
        }
    }

    private fun Layout.styles() = instances.map { AppStyle.of(it.settings) }
}

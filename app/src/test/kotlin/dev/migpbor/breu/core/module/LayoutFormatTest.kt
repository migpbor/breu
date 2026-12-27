package dev.migpbor.breu.core.module

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppSearchModule
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.FavoritesModule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Protects the layouts already saved on phones. The names here are written out on purpose: when one of these tests
 * fails, add a migration instead of changing the name or the fixture.
 */
@RunWith(AndroidJUnit4::class)
class LayoutFormatTest {
    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private fun fixture(version: Int) =
        checkNotNull(javaClass.getResource("/layout/version_$version.json")) { "No fixture for version $version" }
            .readText()

    /** What the fixture of every version holds, apart from the fields added later. */
    private val expected =
        Layout(
            version = 1,
            navigation = NavigationStyle.Tabs,
            theme = ThemeStyle.Dark,
            pages = listOf(
                Page(
                    "reading",
                    name = "Leitura",
                    modules = listOf(
                        ModuleInstance("clock_1", "clock"),
                        ModuleInstance("current_book_1", "current_book")
                    )
                ),
                Page(
                    "apps",
                    modules = listOf(
                        ModuleInstance("app_search_1", "app_search"),
                        ModuleInstance("favorites_1", "favorites", style("dots")),
                        ModuleInstance("app_list_1", "app_list", style("text"))
                    )
                ),
                Page(
                    "day",
                    modules = listOf(ModuleInstance("calendar_1", "calendar"), ModuleInstance("tasks_1", "tasks"))
                )
            )
        )

    private fun style(id: String) = ModuleSettings(mapOf("style" to JsonPrimitive(id)))

    private fun assertOpens(expected: Layout, version: Int) {
        val read = Layout.fromJson(fixture(version))
        assertEquals(expected, read)
        assertEquals(expected, read.repaired())
    }

    /** Version 1 had no theme, so it opens dark. */
    @Test
    fun versionOneOpensUnchanged() = assertOpens(expected, version = 1)

    @Test
    fun versionTwoOpensUnchanged() = assertOpens(expected.copy(version = 2, theme = ThemeStyle.Light), version = 2)

    @Test
    fun versionOneShowsTheSameModulesAndStyles() {
        val placed = registry.resolve(Layout.fromJson(fixture(1)).pages[1])
        assertEquals(
            listOf(AppSearchModule::class, FavoritesModule::class, AppListModule::class),
            placed.map { it.module::class }
        )
        assertEquals(
            listOf(AppStyle.Dots, AppStyle.TextOnly),
            placed.drop(1).map { AppStyle.of(it.instance.settings[AppStyle.setting]) }
        )
    }

    @Test
    fun everySavedStyleShowsTheSameStyle() {
        val expected = mapOf(
            "color_icons" to AppStyle.ColorIcons,
            "gray_icons" to AppStyle.GrayIcons,
            "text" to AppStyle.TextOnly,
            "dots" to AppStyle.Dots,
            "gray_dots" to AppStyle.GrayDots
        )
        assertEquals(expected, expected.mapValues { (id, _) -> AppStyle.of(style(id)[AppStyle.setting]) })
    }

    /** Fails when a saved field is added or renamed. Raise the version and add a fixture that holds every field. */
    @Test
    fun theCurrentVersionSavesExactlyTheFieldsOfItsFixture() {
        val saved = fixture(Layout.CURRENT_VERSION)
        assertEquals(Json.parseToJsonElement(saved), Json.parseToJsonElement(Layout.fromJson(saved).toJson()))
    }

    /** Add new modules, settings and options here. Never rename or remove one without a migration. */
    @Test
    fun everyModuleIdSettingKeyAndOptionIsKnown() {
        val style = mapOf("style" to listOf("color_icons", "gray_icons", "text", "dots", "gray_dots"))
        val expected = mapOf(
            "app_search" to emptyMap(),
            "favorites" to style,
            "app_list" to style,
            "clock" to mapOf("show_date" to emptyList()),
            "current_book" to mapOf("cover_color" to emptyList()),
            "recent_books" to mapOf("count" to listOf("3", "5", "10"), "cover_color" to emptyList()),
            "widget" to mapOf(
                "height" to listOf("small", "medium", "large"),
                "color" to emptyList(),
                "widget_id" to emptyList()
            )
        )
        val registered = registry.modules.associate { module ->
            val answers = module.setup?.answers.orEmpty().associate { it.key to emptyList<String>() }
            module.id to module.settings.associate { it.key to it.options() } + answers
        }
        assertEquals(expected, registered)
    }

    private fun Setting<*>.options(): List<String> = when (this) {
        is Setting.Choice -> options.map { it.id }
        is Setting.Toggle -> emptyList()
    }

    /** Existing layouts hold the ids of modules that do not exist yet, and pages whose labels come from their id. */
    @Test
    fun theDefaultLayoutKeepsItsIds() {
        val expected = listOf(
            "reading" to listOf("clock", "current_book"),
            "apps" to listOf("app_search", "favorites", "app_list"),
            "day" to listOf("calendar", "tasks")
        )
        assertEquals(expected, DefaultLayout.pages.map { page -> page.id to page.modules.map { it.moduleId } })
    }
}

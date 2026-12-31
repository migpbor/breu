package dev.migpbor.breu.core.module

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.FavoritesModule
import dev.migpbor.breu.modules.calendar.CalendarModule
import dev.migpbor.breu.modules.reading.RecentBooksModule
import dev.migpbor.breu.modules.tasks.TasksModule
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.Spaces
import dev.migpbor.breu.ui.theme.TextSize
import dev.migpbor.breu.ui.theme.themeWithId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    /** Every fixture has the search module, which is now a screen of its own. It is all that is lost. */
    private fun assertOpens(expected: Layout, version: Int) {
        val read = Layout.fromJson(fixture(version))
        assertEquals(expected, read)
        assertEquals(expected.withoutSearch(), read.repaired())
        assertKeepsItsPlaces(read)
    }

    /** A row of before version 7 is [LINE_ROWS] now, so everything has the same place and the same settings. */
    private fun assertKeepsItsPlaces(old: Layout) {
        val new = old.repaired().migrated()
        assertEquals(Layout.CURRENT_VERSION, new.version)
        old.repaired().instances.zip(new.instances).forEach { (before, after) ->
            val default = if (before.moduleId == "current_book") ModuleSize(3) else null
            val size = before.size ?: default
            assertEquals(before.id, size?.copy(rows = size.rows * 3), after.size)
            assertEquals(before, after.copy(size = before.size))
        }
        assertEquals("Only once", new, new.migrated())
        assertEquals("And nothing moves", new.instances.map { it.id }, new.fitted(registry).instances.map { it.id })
    }

    private fun Layout.withoutSearch() =
        copy(pages = pages.map { page -> page.copy(modules = page.modules.filter { it.id != "app_search_1" }) })

    /** Version 1 had no theme, so it opens dark. */
    @Test
    fun versionOneOpensUnchanged() = assertOpens(expected, version = 1)

    @Test
    fun versionTwoOpensUnchanged() = assertOpens(expected.copy(version = 2, theme = ThemeStyle.Light), version = 2)

    /** The sizes that the fixture holds. The app list fills its page, and this version does not know the other two. */
    private val sizes = mapOf(
        "clock_1" to ModuleSize(2, ModuleWidth.Half),
        "current_book_1" to ModuleSize(6),
        "app_search_1" to ModuleSize(1),
        "favorites_1" to ModuleSize(3)
    )

    private fun Layout.withSizes(sizes: Map<String, ModuleSize?>) = copy(
        pages = pages.map { page -> page.copy(modules = page.modules.map { it.copy(size = sizes[it.id]) }) }
    )

    @Test
    fun versionThreeOpensUnchanged() =
        assertOpens(expected.copy(version = 3, theme = ThemeStyle.Light).withSizes(sizes), version = 3)

    @Test
    fun versionFourOpensUnchanged() = assertOpens(
        expected.copy(version = 4, theme = ThemeStyle.Light, index = IndexEdge.Left).withSizes(sizes),
        version = 4
    )

    /** The modules of the last page are a stack that shows the second one. */
    @Test
    fun versionFiveOpensUnchanged() {
        val four = expected.copy(version = 5, theme = ThemeStyle.Light, index = IndexEdge.Left).withSizes(sizes)
        val stacked = four.pages.last().modules.map { it.copy(stack = "stack_1", shown = it.id == "tasks_1") }
        assertOpens(
            four.copy(pages = four.pages.dropLast(1) + four.pages.last().copy(modules = stacked)),
            version = 5
        )
    }

    /** It keeps what the user had before going back to the default layout. */
    @Test
    fun versionSixOpensUnchanged() {
        val kept = expected.copy(version = 5, theme = ThemeStyle.Light, index = IndexEdge.Left).withSizes(sizes)
        fun second(moduleId: String, rows: Int, settings: ModuleSettings = ModuleSettings()) =
            ModuleInstance("${moduleId}_2", moduleId, settings, ModuleSize(rows))
        // The default layout of then.
        val default = listOf(
            Page(
                "reading",
                modules = listOf(second("clock", 2), second("current_book", 3), second("recent_books", 5))
            ),
            Page("everyday", modules = listOf(second("favorites", 9), second("gesture_tips", 1)))
        )
        val read = Layout.fromJson(fixture(6))
        assertEquals(Layout(version = 6, theme = ThemeStyle.Light, pages = default, previous = kept), read)
        // The recent books keep the covers, which are no longer the default.
        val migrated = listOf(
            Page(
                "reading",
                modules = listOf(
                    second("clock", 6),
                    second("current_book", 9),
                    second("recent_books", 15, style("covers"))
                )
            ),
            Page("everyday", modules = listOf(second("favorites", 27), second("gesture_tips", 3)))
        )
        val now = read.migrated()
        assertEquals(migrated, now.pages)
        assertEquals(now, now.repaired().fitted(registry))
        assertKeepsItsPlaces(kept)
        assertEquals("What can be brought back too", kept.migrated().pages, now.previous?.pages)
        assertEquals(kept.migrated().pages, now.undoingRestore().migrated().pages)
    }

    /** It had no shared settings, so the marker is the one of the theme and nothing else changes. */
    @Test
    fun versionSevenOpensUnchangedWithTheMarkerOfTheTheme() {
        val read = Layout.fromJson(fixture(7))
        assertEquals(ModuleSettings(), read.shared)
        assertEquals(null, AppMarkerChoice.chosenIn(read))
        assertEquals(read, read.migrated())
        val eight = Layout.fromJson(fixture(8))
        assertEquals(eight.pages, read.pages)
        assertEquals(eight.previous?.pages, read.previous?.pages)
        assertEquals(eight, read.copy(version = 8, shared = eight.shared, previous = eight.previous))
    }

    /** Before it, the page that Home opens was always the first one. */
    @Test
    fun versionEightOpensWhereItDidAndNothingElseChanges() {
        val read = Layout.fromJson(fixture(8))
        assertEquals(null, read.start)
        assertEquals(0, read.startIndex)
        assertEquals(read, read.migrated().repaired().fitted(registry))
        assertEquals(0, read.undoingRestore().startIndex)
        // Another first page is then the one that Home opens, as before.
        assertEquals("everyday", read.reorderingPages(listOf("everyday", "reading")).let { it.pages[it.startIndex].id })

        val nine = Layout.fromJson(fixture(9))
        assertEquals(nine, read.copy(version = 9, start = "everyday", previous = nine.previous))
        assertEquals(nine.previous, read.previous?.copy(version = 9, start = "apps"))
    }

    /** Earlier fixtures: every one still opens on its first page. */
    @Test
    fun everyOlderVersionOpensOnItsFirstPage() = (1..8).forEach { version ->
        val read = Layout.fromJson(fixture(version)).migrated().repaired().fitted(registry)
        assertEquals("Version $version", 0, read.indexOfPage(null))
    }

    @Test
    fun versionNineKeepsTheStartPageAndTheOneOfThePreviousLayout() {
        val read = Layout.fromJson(fixture(9))
        assertEquals(1, read.repaired().fitted(registry).indexOfPage(null))
        assertEquals("apps", read.undoingRestore().start)
    }

    /** Nothing said who chose the heights, so the settings of a module can change all of them. */
    @Test
    fun versionNineOpensUnchangedWithNoHeightChosenByHand() {
        val read = Layout.fromJson(fixture(9))
        assertTrue(read.keptInstances.none { it.heightChosen })
        assertEquals(read, read.migrated().repaired().fitted(registry))
        assertEquals("5", read.instances.first { it.moduleId == "recent_books" }.settings[RecentBooksModule.count])

        val ten = Layout.fromJson(fixture(10))
        assertEquals(listOf("recent_books_2", "current_book_1"), ten.keptInstances.chosen())
        assertEquals(listOf("recent_books_2"), ten.repaired().fitted(registry).instances.chosen())
        assertEquals(listOf("current_book_1"), ten.undoingRestore().fitted(registry).instances.chosen())
        fun Layout.withoutChoice() = copy(
            version = 9,
            pages = pages.map { page -> page.copy(modules = page.modules.map { it.copy(heightChosen = false) }) }
        )
        assertEquals(read, ten.withoutChoice().copy(previous = ten.previous?.withoutChoice()))
    }

    /** Every theme before it was the default one, dark or paper. */
    @Test
    fun versionTenOpensUnchangedInFresta() {
        val read = Layout.fromJson(fixture(10))
        assertEquals(read, read.migrated().repaired().fitted(registry))
        val eleven = Layout.fromJson(fixture(11))
        assertEquals("persiana", eleven.themeId)
        assertEquals("reticula", eleven.previous?.themeId)
        fun Layout.inFresta() = copy(version = 10, themeId = "fresta")
        assertEquals(read, eleven.inFresta().copy(previous = eleven.previous?.inFresta()))
    }

    @Test
    fun versionElevenOpensUnchangedWithNothingToUndo() {
        val read = Layout.fromJson(fixture(11))
        assertEquals(null, read.removed)
        assertEquals(read, read.migrated().repaired().fitted(registry))
        val twelve = Layout.fromJson(fixture(12))
        assertEquals(listOf("widget_1"), twelve.removed?.instances?.map { it.id })
        assertEquals(read, twelve.copy(version = 11, removed = null, previous = twelve.previous?.copy(version = 11)))
    }

    /** No theme drew covers in dots, so whoever has Reticula gets its new look. */
    @Test
    fun versionTwelveOpensUnchangedWithCoversInDots() {
        val read = Layout.fromJson(fixture(12))
        assertTrue(read.coversInDots)
        assertEquals(read, read.migrated().repaired().fitted(registry))
        val thirteen = Layout.fromJson(fixture(13))
        assertEquals(listOf(false, false), listOf(thirteen.coversInDots, thirteen.previous?.coversInDots))
        fun Layout.inDots() = copy(version = 12, coversInDots = true)
        assertEquals(read, thirteen.inDots().copy(previous = thirteen.previous?.inDots()))
    }

    /** Every module was at the left, with the spaces of the theme. */
    @Test
    fun versionThirteenOpensUnchangedWithThePositionsAndSpacesOfTheTheme() {
        val read = Layout.fromJson(fixture(13))
        assertEquals(Spaces(), read.spaces)
        registry.modules.mapNotNull { it.position }.forEach {
            assertEquals(ContentPosition.Left, read.shared.positionOf(it))
        }
        assertEquals(read, read.migrated().repaired().fitted(registry))

        val fourteen = Layout.fromJson(fixture(14))
        assertEquals(SpaceChoice.Loose to SpaceChoice.Tight, fourteen.moduleSpace to fourteen.lineSpace)
        assertEquals(
            listOf(ContentPosition.Center, ContentPosition.Right, ContentPosition.Center),
            listOf("clock", "current_book", "favorites").map { id ->
                fourteen.shared.positionOf(checkNotNull(registry.find(id)?.position))
            }
        )
        fun Layout.asTheme(before: Layout?) =
            copy(version = 13, moduleSpace = SpaceChoice.AsTheme, lineSpace = SpaceChoice.AsTheme)
                .copy(shared = checkNotNull(before).shared)
        assertEquals(read, fourteen.asTheme(read).copy(previous = fourteen.previous?.asTheme(read.previous)))
    }

    /** There was no import, so there is none to undo. */
    @Test
    fun versionFourteenOpensUnchangedWithNothingToUndoOfAnImport() {
        val read = Layout.fromJson(fixture(14))
        assertNull(read.imported)
        assertEquals(read, read.migrated().repaired().fitted(registry))

        val fifteen = Layout.fromJson(fixture(15))
        assertEquals(
            read.copy(version = 15, previous = read.previous?.copy(version = 15)),
            fifteen.copy(imported = null)
        )
        val before = checkNotNull(fifteen.imported?.before)
        assertEquals("Dia", before.pages.single().name)
        assertEquals("Its own way back is kept too", "Antiga", before.previous?.pages?.single()?.name)
        val widgets = fifteen.keptInstances.filter {
            it.moduleId == "widget"
        }.map { it.settings[SetupAnswer("widget_id")] }
        assertEquals(listOf("7", "8", "9"), widgets)
    }

    /** All text had the size of the theme. */
    @Test
    fun versionFifteenOpensUnchangedInTheNormalTextSize() {
        val read = Layout.fromJson(fixture(15))
        assertEquals(TextSize.Normal, read.textSize)
        assertEquals(read, read.migrated().repaired().fitted(registry))

        val sixteen = Layout.fromJson(fixture(16))
        assertEquals(listOf(TextSize.VeryLarge, TextSize.Small), listOf(sixteen.textSize, sixteen.previous?.textSize))
        fun Layout.inNormalSize() = copy(version = 15, textSize = TextSize.Normal)
        val before = checkNotNull(sixteen.imported?.before)
        assertEquals(
            read,
            sixteen.inNormalSize().copy(
                previous = sixteen.previous?.inNormalSize(),
                imported = sixteen.imported.copy(
                    before = before.inNormalSize().copy(previous = before.previous?.inNormalSize())
                )
            )
        )
    }

    @Test
    fun everyOlderVersionOpensInTheNormalTextSize() = (1..15).forEach { version ->
        assertEquals("Version $version", TextSize.Normal, Layout.fromJson(fixture(version)).migrated().textSize)
    }

    @Test
    fun aDamagedTextSizeOnlyGivesTheNormalOne() = (damagedValues + "\"Huge\"").forEach { value ->
        val whole = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        assertEquals(
            value,
            whole.copy(textSize = TextSize.Normal, previous = whole.previous?.copy(textSize = TextSize.Normal)),
            Layout.fromJson(withThemeValue("textSize", value))
        )
    }

    /** It is apart from the theme and from the pages. */
    @Test
    fun anotherThemeAndTheDefaultPagesKeepTheTextSize() {
        val read = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        assertEquals(TextSize.VeryLarge, Layout.fromJson(read.copy(themeId = "reticula").toJson()).textSize)
        val restored = read.restoringDefault()
        assertEquals(TextSize.VeryLarge, restored.textSize)
        assertEquals(TextSize.VeryLarge, restored.undoingRestore().textSize)
        assertEquals(TextSize.Large, restored.copy(textSize = TextSize.Large).undoingRestore().textSize)
    }

    @Test
    fun aDamagedSpaceOnlyGivesTheOneOfTheTheme() = (damagedValues + "\"Huge\"").forEach { value ->
        val whole = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        assertEquals(
            value,
            whole.copy(
                moduleSpace = SpaceChoice.AsTheme,
                previous = whole.previous?.copy(moduleSpace = SpaceChoice.AsTheme)
            ),
            Layout.fromJson(withThemeValue("moduleSpace", value))
        )
    }

    /** The spaces are a look, as the theme is. The positions are settings of the modules that come and go. */
    @Test
    fun goingBackToTheDefaultPagesKeepsTheSpacesOfNow() {
        val read = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        val restored = read.restoringDefault()
        assertEquals(read.spaces, restored.spaces)
        assertEquals(ModuleSettings(), restored.shared)
        assertEquals(read.shared, restored.undoingRestore().shared)
        val changed = restored.copy(moduleSpace = SpaceChoice.Tight, lineSpace = SpaceChoice.Loose)
        assertEquals(changed.spaces, changed.undoingRestore().spaces)
    }

    @Test
    fun anotherThemeKeepsThePositionsAndTheSpaces() {
        val read = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        val other = Layout.fromJson(read.copy(themeId = "reticula", theme = ThemeStyle.Dark).toJson())
        assertEquals(read.spaces, other.spaces)
        assertEquals(read.shared, other.shared)
    }

    @Test
    fun aDamagedChoiceOfCoversInDotsOnlyGivesDots() =
        listOf("null", "5", "\"false\"", "{}", "[false]").forEach { value ->
            val saved = fixture(Layout.CURRENT_VERSION)
            val whole = Layout.fromJson(saved)
            assertEquals(
                value,
                whole.copy(coversInDots = true, previous = whole.previous?.copy(coversInDots = true)),
                Layout.fromJson(saved.replace("\"coversInDots\": false", "\"coversInDots\": $value"))
            )
        }

    @Test
    fun everyOlderVersionOpensInFrestaAndKeepsDarkOrPaper() = (1..10).forEach { version ->
        val read = Layout.fromJson(fixture(version)).migrated().repaired().fitted(registry)
        assertEquals("Version $version", "fresta", read.themeId)
        assertEquals("Version $version", DefaultTheme, themeWithId(read.themeId))
        assertEquals("Version $version", if (version == 1) ThemeStyle.Dark else ThemeStyle.Light, read.theme)
    }

    /** The current fixture with [value], which is JSON, as the [key] of the layout and of the one kept for the undo. */
    private fun withThemeValue(key: String, value: String): String {
        val saved = fixture(Layout.CURRENT_VERSION)
        val changed = saved.replace(Regex(""""$key": "\w+""""), Regex.escapeReplacement(""""$key": $value"""))
        assertNotEquals(saved, changed)
        return changed
    }

    private val damagedValues =
        listOf("null", "5", "true", "\"\"", "\" \"", "{}", "{\"id\":\"persiana\"}", "[\"persiana\"]")

    @Test
    fun aDamagedOrEmptyThemeIdOnlyGivesFresta() = damagedValues.forEach { value ->
        val whole = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        assertEquals(
            value,
            whole.copy(themeId = "fresta", previous = whole.previous?.copy(themeId = "fresta")),
            Layout.fromJson(withThemeValue("themeId", value))
        )
    }

    @Test
    fun aDamagedChoiceOfDarkOrPaperOnlyGivesDark() = (damagedValues + "\"Sepia\"").forEach { value ->
        val whole = Layout.fromJson(fixture(Layout.CURRENT_VERSION))
        assertEquals(
            value,
            whole.copy(theme = ThemeStyle.Dark, previous = whole.previous?.copy(theme = ThemeStyle.Dark)),
            Layout.fromJson(withThemeValue("theme", value))
        )
    }

    private fun List<ModuleInstance>.chosen() = filter { it.heightChosen }.map { it.id }

    @Test
    fun versionEightKeepsTheMarkerAndTheOneOfThePreviousLayout() {
        val read = Layout.fromJson(fixture(8))
        assertEquals("beam", AppMarkerChoice.chosenIn(read))
        assertEquals("square", AppMarkerChoice.chosenIn(read.undoingRestore()))
    }

    /** They had no index. They get it at the right edge and keep the app list that they have. */
    @Test
    fun olderVersionsGetTheAlphabetIndex() = listOf(1, 2, 3).forEach { version ->
        val read = Layout.fromJson(fixture(version)).repaired().fitted(registry)
        assertEquals(IndexEdge.Right, read.index)
        assertEquals(listOf("favorites", "app_list"), read.pages[1].modules.map { it.moduleId })
    }

    @Test
    fun anUnknownEdgeIsTheRightOne() =
        assertEquals(IndexEdge.Right, Layout.fromJson("""{"version":9,"index":"Top"}""").index)

    /** Every module and setting stays on its page, because these pages fit. */
    @Test
    fun olderVersionsOnlyGainTheDefaultSizes() = listOf(1, 2).forEach { version ->
        val read = Layout.fromJson(fixture(version)).migrated().repaired()
        assertEquals(
            read.withSizes(
                mapOf(
                    "clock_1" to ModuleSize(6),
                    "current_book_1" to ModuleSize(9),
                    "favorites_1" to ModuleSize(9),
                    // The two share what the page has.
                    "calendar_1" to ModuleSize(18),
                    "tasks_1" to ModuleSize(12)
                )
            ),
            read.fitted(registry)
        )
    }

    @Test
    fun theOldHeightOfAWidgetBecomesItsRows() {
        fun rowsOf(height: String?) = Layout(
            pages = listOf(
                Page(
                    "1",
                    modules = listOf(
                        ModuleInstance(
                            "a",
                            "widget",
                            ModuleSettings(listOfNotNull(height).associate { "height" to JsonPrimitive(it) })
                        )
                    )
                )
            )
        ).fitted(registry).instances.single().size
        assertEquals(
            listOf(6, 9, 15, 9, 9).map { ModuleSize(it) },
            listOf("small", "medium", "large", "huge", null).map(::rowsOf)
        )
    }

    @Test
    fun aPageThatIsTooLongKeepsEveryModuleAndSetting() {
        val widgets = (1..9).map {
            val settings = mapOf("height" to JsonPrimitive("large"), "widget_id" to JsonPrimitive("$it"))
            ModuleInstance("widget_$it", "widget", ModuleSettings(settings))
        }
        val unknown = ModuleInstance("news_1", "news", ModuleSettings(mapOf("view" to JsonPrimitive("week"))))
        val list = ModuleInstance("app_list_1", "app_list", style("text"))
        val long = widgets.take(7) + unknown + widgets.drop(7) + list
        val old = Layout(version = 2, pages = listOf(Page("day", name = "Dia", modules = long), Page("page_1")))

        val new = old.fitted(registry)
        assertEquals(long, new.instances.map { it.copy(size = null) })
        // The new pages come right after, and none takes the id of another.
        assertEquals(listOf("day", "page_2", "page_3", "page_1"), new.pages.map { it.id })
        assertEquals(listOf("Dia", null, null, null), new.pages.map { it.name })
        assertEquals(widgets.take(5).map { it.id }, new.pages[0].modules.map { it.id })
        new.pages.dropLast(1).forEach { page ->
            assertEquals(PAGE_ROWS, registry.cells(page).lines().sumOf { it.rows })
        }
        assertEquals("Opening it again changes nothing", new, Layout.fromJson(new.toJson()).fitted(registry))
    }

    @Test
    fun versionOneShowsTheSameModulesAndStyles() {
        val placed = registry.resolve(Layout.fromJson(fixture(1)).repaired().pages[1])
        assertEquals(
            listOf(FavoritesModule::class, AppListModule::class),
            placed.map { it.module::class }
        )
        assertEquals(
            listOf(AppStyle.Dots, AppStyle.TextOnly),
            placed.map { AppStyle.of(it.instance.settings[AppStyle.setting]) }
        )
        // They were saved before both modules existed.
        assertEquals(
            listOf(CalendarModule::class, TasksModule::class),
            registry.resolve(Layout.fromJson(fixture(1)).repaired().pages[2]).map { it.module::class }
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
            "favorites" to style,
            "app_list" to style,
            "clock" to mapOf("show_date" to emptyList()),
            "current_book" to mapOf("cover_color" to emptyList()),
            "recent_books" to mapOf(
                "style" to listOf("compact", "covers"),
                "count" to listOf("1", "2", "3", "5", "10"),
                "cover_color" to emptyList()
            ),
            "library" to mapOf(
                "view" to listOf("covers", "list"),
                "order" to listOf("recent", "title", "author", "own"),
                "separate_by" to listOf("nothing", "tag", "author"),
                "cover_color" to emptyList()
            ),
            "gesture_tips" to emptyMap(),
            "calendar" to mapOf(
                "view" to listOf("month", "week"),
                "day_titles" to emptyList(),
                "item_color" to emptyList()
            ),
            "tasks" to mapOf("list_color" to emptyList()),
            "notes" to emptyMap(),
            "widget" to mapOf(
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

    /** The library had an on or off choice for its tags. It moves wherever a layout is kept, and only once. */
    @Test
    fun theLibraryThatWasSeparatedByTagsStillIs() {
        fun page(library: String) = """{"id":"p","modules":[{"id":"l","moduleId":"library","settings":$library}]}"""
        fun layout(library: String) = Layout.fromJson(
            """{"version":14,"pages":[${page(library)}],"previous":{"version":14,"pages":[${page(library)}]},
            "removed":{"key":"k","page":${page(library)}},
            "imported":{"key":"k","before":{"version":15,"pages":[${page(library)}]}}}"""
        ).migrated()

        fun Layout.settings() =
            listOfNotNull(pages, previous?.pages, removed?.page?.let(::listOf), imported?.before?.pages)
                .map { it.single().modules.single().settings }

        fun assertBecomes(expected: String, saved: String) = assertEquals(
            List(4) { Layout.fromJson("""{"pages":[${page(expected)}]}""").instances.single().settings },
            layout(saved).settings()
        )
        assertBecomes("""{"view":"list","separate_by":"tag"}""", """{"view":"list","by_tags":true}""")
        assertBecomes("""{"view":"list"}""", """{"view":"list","by_tags":false}""")
        assertBecomes("""{"separate_by":"author"}""", """{"separate_by":"author","by_tags":true}""")
        val separateBy = checkNotNull(registry.find("library")).settings.filterIsInstance<Setting.Choice>()
            .single { it.key == "separate_by" }
        val moved = layout("""{"by_tags":true}""")
        assertEquals("tag", moved.instances.single().settings[separateBy])
        assertEquals("Opening it again changes nothing", moved, Layout.fromJson(moved.toJson()).migrated())
    }

    /** Add new shared settings and options here. Never rename or remove one without a migration. */
    @Test
    fun everySharedSettingKeyAndOptionIsKnown() {
        val marker = mapOf("app_marker" to listOf("theme", "slit", "beam", "diamond", "square", "dot"))
        fun position(key: String) = mapOf(key to listOf("left", "center", "right"))
        assertEquals(
            mapOf(
                "favorites" to position("favorites_position") + marker,
                "app_list" to marker,
                "clock" to position("clock_position"),
                "current_book" to position("current_book_position")
            ),
            registry.modules.filter { it.sharedSettings.isNotEmpty() }
                .associate { module -> module.id to module.sharedSettings.associate { it.key to it.options() } }
        )
    }

    private fun Setting<*>.options(): List<String> = when (this) {
        is Setting.Choice -> options.map { it.id }
        is Setting.Toggle -> emptyList()
    }

    /** Existing layouts hold the ids of modules that do not exist yet, and pages whose labels come from their id. */
    @Test
    fun theDefaultLayoutsKeepTheirIds() {
        fun Layout.ids() = pages.map { page -> page.id to page.modules.map { it.moduleId } }
        assertEquals(
            listOf(
                "reading" to listOf("clock", "current_book"),
                "apps" to listOf("favorites"),
                "day" to listOf("calendar", "tasks")
            ),
            EarlierDefaultLayout.ids()
        )
        assertEquals(
            listOf(
                "library" to listOf("library"),
                "reading" to listOf("clock", "current_book", "recent_books", "favorites"),
                "everyday" to listOf("calendar", "tasks", "favorites", "gesture_tips")
            ),
            DefaultLayout.ids()
        )
        assertEquals("reading", DefaultLayout.pages[DefaultLayout.startIndex].id)
        assertEquals("reading", EarlierDefaultLayout.pages[EarlierDefaultLayout.startIndex].id)
    }

    @Test
    fun everyPageOfTheDefaultLayoutFillsOneScreen() {
        assertEquals("Nothing moves or shrinks", DefaultLayout, DefaultLayout.fitted(registry))
        DefaultLayout.pages.forEach {
            assertEquals(it.id, PAGE_ROWS, registry.cells(it).lines().sumOf { line -> line.rows })
        }
    }
}

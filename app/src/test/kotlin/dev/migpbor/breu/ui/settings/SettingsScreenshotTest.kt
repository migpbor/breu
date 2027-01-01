package dev.migpbor.breu.ui.settings

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.edit.PagesScreen
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.export.ExportResult
import dev.migpbor.breu.data.export.ExportedData
import dev.migpbor.breu.data.export.ImportCheck
import dev.migpbor.breu.data.export.ImportContents
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.AppsScreen
import dev.migpbor.breu.modules.apps.SearchChoices
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.TextSize
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen of the settings of Breu, apart from the ones of the theme and of the shortcut button. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SettingsScreenshotTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private val marked = ModuleSettings().with(AppStyle.setting, AppStyle.Dots.id)

    /** The pages of the drawings, with a second module of a kind. */
    private var layout by mutableStateOf(
        Layout(
            start = "reading",
            pages = listOf(
                Page("library", name = "Biblioteca", modules = listOf(ModuleInstance("library_1", "library"))),
                Page(
                    "reading",
                    modules = listOf(
                        ModuleInstance("clock_1", "clock"),
                        ModuleInstance("current_book_1", "current_book"),
                        ModuleInstance("recent_books_1", "recent_books"),
                        ModuleInstance("favorites_1", "favorites", marked)
                    )
                ),
                Page(
                    "everyday",
                    modules = listOf(
                        ModuleInstance("favorites_2", "favorites"),
                        ModuleInstance("app_list_1", "app_list", marked),
                        ModuleInstance("widget_1", "widget")
                    )
                )
            )
        )
    )

    private val apps = listOf("Agenda", "Mapas", "Mensagens").map { App("com.$it", "com.$it.Main", it) }
    private val button =
        ShortcutButton(ButtonSide.Right, tap = QuickAction.OpenApp(apps[0]), swipeUp = QuickAction.OpenApp(apps[1]))
    private val folders = DataResult.Ok(Folders(Uri.EMPTY, listOf(Uri.EMPTY, Uri.EMPTY)))
    private var restores = 0
    private var undos = 0

    private fun show(theme: String, screen: @Composable () -> Unit) {
        layout = layout.copy(theme = if (theme == "dark") ThemeStyle.Dark else ThemeStyle.Light)
        compose.setContent { BreuTheme(darkTheme = theme == "dark") { screen() } }
    }

    private fun capture(name: String, theme: String, marksOne: Boolean = false) {
        compose.captureScreen("${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark", marksOne)
        if ("large_text" in name) assertNothingIsCut()
    }

    /** The screen is tall enough for all of it, and no text ends before its last word. */
    private fun assertNothingIsCut() {
        val scrolls = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        for (node in scrolls.fetchSemanticsNodes()) {
            assertEquals("It scrolls", 0f, node.config[SemanticsProperties.VerticalScrollAxisRange].maxValue(), 0f)
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), true)
            .fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        for (node in texts) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.runOnUiThread { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
            val cut = layouts.filter { it.isCut() }.map { it.layoutInput.text.text }
            assertEquals(emptyList<String>(), cut)
        }
    }

    /** Not by a part of a pixel, which only comes from rounding. */
    private fun TextLayoutResult.isCut() = multiParagraph.didExceedMaxLines ||
        (0 until lineCount).any { isLineEllipsized(it) || getLineRight(it) > size.width + 1 }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** [problems]: the last change was not saved, Breu is not the Home app and nothing is set up. */
    private fun captureHome(name: String, theme: String, problems: Boolean = false, wasReset: Boolean = false) {
        show(theme) {
            SettingsScreen(
                layout = layout,
                registry = registry,
                button = if (problems) ShortcutButton() else button,
                folders = if (problems) DataResult.Missing else folders,
                saveFailures = if (problems) 1 else 0,
                layoutWasReset = wasReset,
                onDismissReset = {},
                isHomeApp = !problems,
                onSetAsHomeApp = {},
                onOpen = {},
                onOpenFolders = {},
                onOpenTasks = {},
                onClose = {}
            )
        }
        capture(name, theme, marksOne = true)
    }

    @Test fun homeDark() = captureHome("settings", "dark")

    @Test fun homeLight() = captureHome("settings", "light")

    @Test
    @Config(qualifiers = "+pt")
    fun homeInPortuguese() = captureHome("settings_pt", "dark")

    @Test fun problemsDark() = captureHome("settings_problems", "dark", problems = true)

    @Test fun problemsLight() = captureHome("settings_problems", "light", problems = true)

    @Test fun resetDark() = captureHome("settings_layout_reset", "dark", wasReset = true)

    @Test fun resetLight() = captureHome("settings_layout_reset", "light", wasReset = true)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun homeInLargeTextDark() = captureHome("settings_large_text_pt", "dark", problems = true)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun homeInLargeTextLight() = captureHome("settings_large_text_pt", "light", problems = true)

    /** One of several values and on or off, in the round choices of the theme. */
    private fun captureChoicesInReticula(theme: String) {
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Reticula) {
                ScreenFrame(saveFailures = 1) {
                    ScreenColumn {
                        ScreenHeader(stringResource(R.string.settings), "Module", onBack = {})
                        SettingOptions(AppStyle.setting, AppStyle.Dots.id, onSelect = {})
                        Toggle("On", checked = true, onChange = {})
                        Toggle("Off", checked = false, onChange = {})
                    }
                }
            }
        }
        compose.captureScreen("reticula_settings_choices_$theme")
    }

    @Test fun choicesInReticulaDark() = captureChoicesInReticula("dark")

    @Test fun choicesInReticulaLight() = captureChoicesInReticula("light")

    /** The list, or the screen of the page [openPageId]. */
    private fun capturePages(name: String, theme: String, openPageId: String? = null) {
        show(theme) {
            PagesScreen(
                layout = layout,
                registry = registry,
                back = stringResource(R.string.settings),
                openPageId = openPageId,
                onOpenPage = {},
                saveFailures = 0,
                onChange = { _, _ -> },
                onDeletePage = {},
                onEditPage = {},
                onClose = {}
            )
        }
        capture(name, theme, marksOne = true)
    }

    @Test fun pageDark() = capturePages("settings_page", "dark", openPageId = "everyday")

    @Test fun pageLight() = capturePages("settings_page", "light", openPageId = "everyday")

    @Test
    @Config(qualifiers = "+pt")
    fun pageInPortuguese() = capturePages("settings_page_pt", "dark", openPageId = "everyday")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun pageInLargeTextDark() = capturePages("settings_page_large_text_pt", "dark", openPageId = "everyday")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun pageInLargeTextLight() = capturePages("settings_page_large_text_pt", "light", openPageId = "everyday")

    /** The one that Home opens, whose mark cannot be taken away here. */
    @Test fun startPageDark() = capturePages("settings_start_page", "dark", openPageId = "reading")

    @Test fun startPageLight() = capturePages("settings_start_page", "light", openPageId = "reading")

    /** Of the real modules, with what is chosen for each one. */
    private fun captureEditor(name: String, theme: String) {
        val editor = layout.fitted(registry)
        show(theme) {
            EditScreen(
                layout = editor,
                registry = registry,
                pageId = "reading",
                saveFailures = 0,
                layoutWasReset = false,
                onDismissReset = {},
                onChange = { _, _ -> },
                onRemoveModule = { _, _ -> },
                onRequestPermissions = {},
                onSetUp = {},
                onClose = {},
                back = stringResource(R.string.pages)
            )
        }
        // The favorites are read from their file.
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(
                if ("pt" in
                    name
                ) {
                    "Nenhum ainda"
                } else {
                    "None yet"
                }
            ).fetchSemanticsNodes().isNotEmpty()
        }
        capture(name, theme, marksOne = true)
    }

    @Test fun editorDark() = captureEditor("settings_edit_page", "dark")

    @Test fun editorLight() = captureEditor("settings_edit_page", "light")

    @Test
    @Config(qualifiers = "+pt")
    fun editorInPortuguese() = captureEditor("settings_edit_page_pt", "dark")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun editorInLargeTextDark() = captureEditor("settings_edit_page_large_text_pt", "dark")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun editorInLargeTextLight() = captureEditor("settings_edit_page_large_text_pt", "light")

    @Test fun pagesDark() = capturePages("settings_pages", "dark")

    @Test fun pagesLight() = capturePages("settings_pages", "light")

    @Test
    @Config(qualifiers = "+pt")
    fun pagesInPortuguese() = capturePages("settings_pages_pt", "dark")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun pagesInLargeTextDark() = capturePages("settings_pages_large_text_pt", "dark")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun pagesInLargeTextLight() = capturePages("settings_pages_large_text_pt", "light")

    /** The screen, the choice of the motion, and then with everything gray. */
    private fun captureAppearance(theme: String, language: String = "", removed: Boolean = false) {
        show(theme) {
            AppearanceScreen(
                layout = layout,
                registry = registry,
                motion = Motion.Subtle,
                motionRemoved = removed,
                onMotionChange = {},
                onOpenThemes = {},
                onOpenPosition = {},
                onChange = { change, _ -> layout = change(layout) },
                saveFailures = 0,
                onClose = {}
            )
        }
        val portuguese = language.isNotEmpty()
        capture("settings_appearance$language", theme, marksOne = true)
        click(if (portuguese) "Movimento" else "Motion")
        capture("settings_motion$language", theme)
        click(if (portuguese) "Aparência" else "Appearance")
        click(if (portuguese) "Deixar tudo em cinza" else "Make everything gray")
        // The last thing on the screen.
        compose.onNodeWithText(if (portuguese) "Desfazer" else "Undo").performScrollTo()
        compose.captureScreen("settings_appearance_gray${language}_$theme")
    }

    /** Every size of the text, on the screen that chooses it. */
    private fun captureTextSizes(theme: String, language: String = "") {
        layout = layout.copy(theme = if (theme == "dark") ThemeStyle.Dark else ThemeStyle.Light)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", textSize = layout.textSize) {
                AppearanceScreen(
                    layout = layout,
                    registry = registry,
                    motion = Motion.Subtle,
                    motionRemoved = false,
                    onMotionChange = {},
                    onOpenThemes = {},
                    onOpenPosition = {},
                    onChange = { change, _ -> layout = change(layout) },
                    saveFailures = 0,
                    onClose = {}
                )
            }
        }
        val portuguese = language.isNotEmpty()
        click(if (portuguese) "Tamanho do texto" else "Text size")
        val names =
            if (portuguese) {
                listOf("Pequeno", "Normal", "Grande", "Muito grande")
            } else {
                listOf("Small", "Normal", "Large", "Very large")
            }
        TextSize.entries.zip(names).forEach { (size, name) ->
            click(name)
            assertEquals(size, layout.textSize)
            capture("settings_text_size_${size.name.lowercase()}$language", theme)
        }
    }

    @Test fun textSizesDark() = captureTextSizes("dark")

    @Test fun textSizesLight() = captureTextSizes("light")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun textSizesInLargeTextDark() = captureTextSizes("dark", LARGE_TEXT_PT)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun textSizesInLargeTextLight() = captureTextSizes("light", LARGE_TEXT_PT)

    @Test fun appearanceDark() = captureAppearance("dark")

    @Test fun appearanceLight() = captureAppearance("light")

    @Test
    @Config(qualifiers = "+pt")
    fun appearanceInPortuguese() = captureAppearance("dark", "_pt")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun appearanceInLargeTextDark() = captureAppearance("dark", LARGE_TEXT_PT, removed = true)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun appearanceInLargeTextLight() = captureAppearance("light", LARGE_TEXT_PT, removed = true)

    /** Everything as in the theme, and then the clock in the center of loose pages. */
    private fun capturePosition(theme: String, language: String = "") {
        // Without the calendar, because a stack has no room to give to looser spaces.
        layout = DefaultLayout.copy(
            pages = DefaultLayout.pages.map { page ->
                page.copy(modules = page.modules.filterNot { it.moduleId == "calendar" }.map { it.copy(stack = null) })
            }
        )
        show(theme) {
            PositionScreen(
                layout = layout,
                registry = registry,
                button = ButtonSize.AsTheme,
                onChange = { layout = it(layout) },
                saveFailures = 0,
                onClose = {}
            )
        }
        val portuguese = language.isNotEmpty()
        capture("settings_position$language", theme, marksOne = true)
        compose.onAllNodesWithText(if (portuguese) "Centro" else "Center").onFirst().performClick()
        val loose = compose.onAllNodesWithText(if (portuguese) "Solto" else "Loose")
        for (index in 0..1) loose[index].performScrollTo().performClick()
        // Only once the tasks are read is it known that the page with them has the room.
        val limited = if (portuguese) "Nem toda página" else "Not every page has room"
        val lines = if (portuguese) "Espaço entre linhas" else "Space between lines"
        compose.waitUntil("Every page has room between its modules", timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            val belowModules = compose.onNodeWithText(lines).fetchSemanticsNode().positionInRoot.y
            // The one about the lines stays where they have too little room.
            compose.onAllNodesWithText(limited, substring = true).fetchSemanticsNodes()
                .none { it.positionInRoot.y < belowModules }
        }
        // From the end, because a title that is already whole does not move. Where the taps left the page depends on when
        // the tasks were read.
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()
        // The preview is at the top.
        compose.onNodeWithText(if (portuguese) "Posição e espaço" else "Position and space").performScrollTo()
        compose.waitForIdle()
        capture("settings_position_loose$language", theme, marksOne = true)
    }

    @Test fun positionDark() = capturePosition("dark")

    @Test fun positionLight() = capturePosition("light")

    @Test
    @Config(qualifiers = "+pt")
    fun positionInPortuguese() = capturePosition("dark", "_pt")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun positionInLargeTextDark() = capturePosition("dark", LARGE_TEXT_PT)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun positionInLargeTextLight() = capturePosition("light", LARGE_TEXT_PT)

    /** The preview and the buttons are drawn by the theme. */
    private fun capturePositionInOtherThemes(theme: String) {
        var look by mutableStateOf<Theme>(Reticula)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = look) {
                PositionScreen(DefaultLayout, registry, button = ButtonSize.AsTheme, onChange = {
                }, saveFailures = 0, onClose = {})
            }
        }
        for (other in listOf(Reticula, Persiana)) {
            look = other
            compose.waitForIdle()
            compose.captureScreen("${other.id}_settings_position_$theme")
        }
    }

    @Test fun positionInOtherThemesDark() = capturePositionInOtherThemes("dark")

    @Test fun positionInOtherThemesLight() = capturePositionInOtherThemes("light")

    /** The screen and each of its choices. Large text also has a phone that cannot search the web. */
    private fun captureApps(theme: String, language: String = "") {
        val large = language == LARGE_TEXT_PT
        apps.forEach(::installApp)
        val source = AppsSource(ApplicationProvider.getApplicationContext<Application>(), UiTestSources.scope())
        val favorites = FavoritesSource(source, temporary.root.resolve("favorites.json"), UiTestSources.scope())
        apps.forEach(favorites::pin)
        show(theme) {
            AppsScreen(
                layout = layout,
                favorites = favorites,
                search = SearchChoices(suggestsApps = true, searchesWeb = !large, canSearchWeb = !large),
                onChange = {},
                onOpenFavorites = {},
                onSuggestAppsChange = {},
                onSearchWebChange = {},
                onOpenSearch = {},
                saveFailures = 0,
                onClose = {}
            )
        }
        val portuguese = language.isNotEmpty()
        val count = if (portuguese) "3 favoritos" else "3 favorites"
        compose.waitUntil("The favorites are read", timeoutMillis = 5_000) {
            compose.onAllNodesWithText(count).fetchSemanticsNodes().isNotEmpty()
        }
        capture("settings_apps$language", theme, marksOne = true)
        val steps = if (portuguese) {
            listOf("Estilo da lista e da busca" to "style", "Marca" to "marker", "Letras na borda" to "letters")
        } else {
            listOf(
                "Style of the list and the search" to "style",
                "Marker" to "marker",
                "Letters on the edge" to "letters"
            )
        }
        for ((entry, name) in steps) {
            click(entry)
            capture("settings_$name$language", theme)
            click("Apps")
        }
    }

    @Test fun appsDark() = captureApps("dark")

    @Test fun appsLight() = captureApps("light")

    @Test
    @Config(qualifiers = "+pt")
    fun appsInPortuguese() = captureApps("dark", "_pt")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun appsInLargeTextDark() = captureApps("dark", LARGE_TEXT_PT)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun appsInLargeTextLight() = captureApps("light", LARGE_TEXT_PT)

    /** The screen, both of its questions and the line after an export. */
    private fun captureRestore(theme: String, language: String = "") {
        val portuguese = language.isNotEmpty()
        val restore = if (portuguese) "Restaurar páginas padrão" else "Restore default pages"
        val undo = if (portuguese) "Trazer de volta as páginas anteriores" else "Bring back previous pages"
        var exported by mutableStateOf<ExportResult?>(null)
        show(theme) {
            RestoreScreen(
                isDefaultLayout = false,
                onRestoreLayout = { restores++ },
                canUndoRestore = true,
                onUndoRestore = { undos++ },
                exported = exported,
                onExport = { exported = ExportResult.Saved },
                imported = null,
                onImport = {},
                fileToImport = null,
                onConfirmImport = {},
                onCancelImport = {},
                canUndoImport = false,
                onUndoImport = {},
                saveFailures = 0,
                onClose = {}
            )
        }
        capture("settings_layout$language", theme)
        for ((entry, question) in listOf(restore to "restore", undo to "undo_restore")) {
            click(entry)
            capture("settings_$question$language", theme)
            click(if (portuguese) "Cancelar" else "Cancel")
        }
        assertEquals("Cancel changes nothing", 0, restores + undos)
        click(if (portuguese) "Exportar" else "Export")
        compose.onNodeWithText(if (portuguese) "O arquivo foi salvo." else "The file was saved.").performScrollTo()
        capture("settings_export$language", theme)
    }

    /** What the line says when nothing was saved, one after the other. */
    private fun captureFailedExports(theme: String, language: String = "") {
        val results = mapOf(
            "cancelled" to ExportResult.Cancelled,
            "failed" to ExportResult.NotSaved(isFileLeft = false),
            "failed_file_left" to ExportResult.NotSaved(isFileLeft = true),
            "unreadable" to ExportResult.Unreadable(ExportedData.entries),
            "no_picker" to ExportResult.NoPicker
        )
        var exported by mutableStateOf<ExportResult?>(null)
        show(theme) {
            RestoreScreen(
                isDefaultLayout = true,
                onRestoreLayout = {},
                canUndoRestore = false,
                onUndoRestore = {},
                exported = exported,
                onExport = {},
                imported = null,
                onImport = {},
                fileToImport = null,
                onConfirmImport = {},
                onCancelImport = {},
                canUndoImport = false,
                onUndoImport = {},
                saveFailures = 0,
                onClose = {}
            )
        }
        for ((name, result) in results) {
            exported = result
            compose.waitForIdle()
            capture("settings_export_$name$language", theme)
        }
    }

    /** The question about the chosen file, what the screen says after it, and the way back with its own question. */
    private fun captureImport(theme: String, language: String = "") {
        val portuguese = language.isNotEmpty()
        var file by mutableStateOf<ImportContents?>(null)
        var imported by mutableStateOf<ImportResult?>(null)
        var canUndo by mutableStateOf(false)
        show(theme) {
            RestoreScreen(
                isDefaultLayout = true,
                onRestoreLayout = {},
                canUndoRestore = false,
                onUndoRestore = {},
                exported = null,
                onExport = {},
                imported = imported,
                onImport = {
                    file =
                        ImportContents(
                            3,
                            hasFavorites = true,
                            hasLibraryOrder = true,
                            hasFocus = true,
                            tasks = 12,
                            lists = 1,
                            notes = 5
                        )
                },
                fileToImport = file,
                onConfirmImport = {
                    file = null
                    imported = ImportResult.Imported
                    canUndo = true
                },
                onCancelImport = { file = null },
                canUndoImport = canUndo,
                onUndoImport = {
                    imported = ImportResult.Undone
                    canUndo = false
                },
                saveFailures = 0,
                onClose = {}
            )
        }
        val import = if (portuguese) "Importar" else "Import"
        val undo = if (portuguese) "Desfazer a importação" else "Undo the import"
        click(import)
        capture("settings_import_question$language", theme)
        click(if (portuguese) "Cancelar" else "Cancel")
        assertEquals("Cancel changes nothing", null, imported)
        click(import)
        click(import)
        compose.onNodeWithText(undo).performScrollTo()
        capture("settings_import$language", theme)
        click(import)
        capture("settings_import_again$language", theme)
        click(if (portuguese) "Cancelar" else "Cancel")
        click(undo)
        capture("settings_undo_import$language", theme)
        click(undo)
        compose.onNodeWithText(if (portuguese) "de volta" else "is back", substring = true).performScrollTo()
        capture("settings_import_undone$language", theme)
    }

    @Test fun importDark() = captureImport("dark")

    @Test fun importLight() = captureImport("light")

    @Test
    @Config(qualifiers = "+pt")
    fun importInPortugueseDark() = captureImport("dark", "_pt")

    @Test
    @Config(qualifiers = "+pt")
    fun importInPortugueseLight() = captureImport("light", "_pt")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun importInLargeTextDark() = captureImport("dark", LARGE_TEXT_PT)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun importInLargeTextLight() = captureImport("light", LARGE_TEXT_PT)

    /** What the line says when nothing was replaced, one after the other. */
    private fun captureFailedImports(theme: String, language: String = "") {
        val results = mapOf(
            "cancelled" to ImportResult.Cancelled,
            "no_picker" to ImportResult.NoPicker,
            "invalid" to ImportResult.BadFile(ImportCheck.Invalid),
            "newer" to ImportResult.BadFile(ImportCheck.Newer),
            "too_large" to ImportResult.BadFile(ImportCheck.TooLarge),
            "not_opened" to ImportResult.BadFile(ImportCheck.NotOpened),
            "unreadable" to ImportResult.Unreadable(ExportedData.entries),
            "failed" to ImportResult.NotSaved(isPutBack = true),
            "failed_halfway" to ImportResult.NotSaved(isPutBack = false),
            "nothing_kept" to ImportResult.NothingKept
        )
        var imported by mutableStateOf<ImportResult?>(null)
        show(theme) {
            RestoreScreen(
                isDefaultLayout = true,
                onRestoreLayout = {},
                canUndoRestore = false,
                onUndoRestore = {},
                exported = null,
                onExport = {},
                imported = imported,
                onImport = {},
                fileToImport = null,
                onConfirmImport = {},
                onCancelImport = {},
                canUndoImport = false,
                onUndoImport = {},
                saveFailures = 0,
                onClose = {}
            )
        }
        for ((name, result) in results) {
            imported = result
            compose.waitForIdle()
            capture("settings_import_$name$language", theme)
        }
    }

    @Test fun failedImportsDark() = captureFailedImports("dark")

    @Test fun failedImportsLight() = captureFailedImports("light")

    @Test
    @Config(qualifiers = "+pt")
    fun failedImportsInPortugueseDark() = captureFailedImports("dark", "_pt")

    @Test
    @Config(qualifiers = "+pt")
    fun failedImportsInPortugueseLight() = captureFailedImports("light", "_pt")

    @Test fun failedExportsDark() = captureFailedExports("dark")

    @Test fun failedExportsLight() = captureFailedExports("light")

    @Test
    @Config(qualifiers = "+pt")
    fun failedExportsInPortugueseDark() = captureFailedExports("dark", "_pt")

    @Test
    @Config(qualifiers = "+pt")
    fun failedExportsInPortugueseLight() = captureFailedExports("light", "_pt")

    @Test
    @Config(qualifiers = "+pt")
    fun restoreInPortugueseDark() = captureRestore("dark", "_pt")

    @Test
    @Config(qualifiers = "+pt")
    fun restoreInPortugueseLight() = captureRestore("light", "_pt")

    @Test fun restoreDark() = captureRestore("dark")

    @Test fun restoreLight() = captureRestore("light")

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun restoreInLargeTextDark() = captureRestore("dark", LARGE_TEXT_PT)

    @Test
    @Config(qualifiers = LARGE, fontScale = 2f)
    fun restoreInLargeTextLight() = captureRestore("light", LARGE_TEXT_PT)

    /** Taller than the phone, so that every gesture is in the picture. */
    private fun captureHelp(name: String, theme: String, navigation: NavigationStyle, index: IndexEdge) {
        show(theme) { HelpScreen(navigation, index, onClose = {}) }
        capture(name, theme)
        assertNothingIsCut()
    }

    @Test
    @Config(qualifiers = "+h1100dp")
    fun helpDark() = captureHelp("settings_help", "dark", NavigationStyle.Pages, IndexEdge.Right)

    @Test
    @Config(qualifiers = "+h1100dp")
    fun helpLight() = captureHelp("settings_help", "light", NavigationStyle.Pages, IndexEdge.Right)

    @Test
    @Config(qualifiers = "+h1100dp")
    fun helpWithTabsAndWithoutLetters() =
        captureHelp("settings_help_other_choices", "dark", NavigationStyle.Tabs, IndexEdge.Off)

    @Test
    @Config(qualifiers = "+pt-h2800dp", fontScale = 2f)
    fun helpInLargeTextDark() =
        captureHelp("settings_help_large_text_pt", "dark", NavigationStyle.Pages, IndexEdge.Left)

    @Test
    @Config(qualifiers = "+pt-h2800dp", fontScale = 2f)
    fun helpInLargeTextLight() =
        captureHelp("settings_help_large_text_pt", "light", NavigationStyle.Pages, IndexEdge.Left)

    private companion object {
        /** In Portuguese, and as tall as the longest of these screens needs. On a phone it scrolls. */
        const val LARGE = "+pt-h2200dp"
        const val LARGE_TEXT_PT = "_large_text_pt"
    }
}

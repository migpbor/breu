package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseFolderInMenu
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.OpensFromLauncherApps
import dev.migpbor.breu.data.apps.addShortcut
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.launcherAppsShadow
import dev.migpbor.breu.foldersInMenu
import dev.migpbor.breu.isEditorOpen
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.menuGroups
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.pressBackOnMenu
import dev.migpbor.breu.runWithMainThread
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menu of an app in the whole launcher, in each place that shows apps. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [OpensFromLauncherApps::class])
class AppMenuTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val favoritesFile = File(app.filesDir, "favorites.json")
    private val layoutFile = File(app.filesDir, "layout.json")

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    private fun pin(label: String) = app(label).run {
        """{"packageName":"$packageName","activityName":"$activityName"}"""
    }

    /** Three favorites with a folder among them. Phone is part of the system, and only Mail has shortcuts. */
    @get:Rule(order = 0)
    val saved = object : ExternalResource() {
        override fun before() {
            listOf("Agenda", "Mail", "Notes").forEach { installApp(app(it), ColorDrawable(Color.RED)) }
            installApp(app("Phone"), ColorDrawable(Color.RED), cameWithPhone = true)
            addShortcut(app("Mail"), "inbox", "Inbox", rank = 1)
            addShortcut(app("Mail"), "new", "New message", fixed = true)
            favoritesFile.writeText(
                """{"version":2,"entries":[{"type":"app","pin":${pin("Agenda")}},""" +
                    """{"type":"folder","id":"work","name":"Work","apps":[${pin("Notes")}]},""" +
                    """{"type":"app","pin":${pin("Mail")}},{"type":"app","pin":${pin("Phone")}}]}"""
            )
            layoutFile.writeText(layout(ThemeStyle.Dark).toJson())
        }
    }

    private fun layout(theme: ThemeStyle): Layout {
        val modules = listOf(
            ModuleInstance("favorites_1", "favorites", size = ModuleSize(6)),
            ModuleInstance("list", "app_list", size = ModuleSize(9))
        )
        return Layout(theme = theme, pages = listOf(Page("1", modules = modules), Page("2")))
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForCount(text: String, count: Int) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodesWithText(text).fetchSemanticsNodes().size == count
    }

    /** Holds the favorite, which is above the list. */
    private fun holdFavorite(label: String) {
        waitForCount(label, 2)
        compose.onAllNodesWithText(label).onFirst().performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
    }

    private fun holdInList(label: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(label).onLast().performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
    }

    /** The favorites on the page, in order, as the file has them. */
    private fun order() = Regex(""""com\.(\w+)"|"name":"(\w+)"""").findAll(favoritesFile.readText())
        .map { it.groupValues[1] + it.groupValues[2] }.toList()

    private fun waitForOrder(vararg expected: String) = compose.waitUntil("the order", timeoutMillis = 5_000) {
        compose.waitForIdle()
        order() == expected.toList()
    }

    private fun nextIntent(): Intent? = shadowOf(app as Application).nextStartedActivity

    /** With the finger held and lifted, and the menu closed again. */
    private fun assertHoldingChangesNothing(hold: () -> Unit) {
        val files = listOf(favoritesFile, layoutFile)
        val before = files.map { it.readText() }
        hold()
        assertTrue(compose.isMenuOpen())
        assertEquals(before, files.map { it.readText() })
        compose.pressBackOnMenu()
        assertFalse(compose.isMenuOpen())
        assertEquals(before, files.map { it.readText() })
        compose.onNodeWithText("Undo").assertDoesNotExist()
        assertNull(nextIntent())
        assertEquals(emptyList<String>(), launcherAppsShadow.opened)
    }

    @Test
    fun holdingAFavoriteChangesNothing() = assertHoldingChangesNothing { holdFavorite("Mail") }

    @Test
    fun holdingAnAppOfAFolderChangesNothing() {
        waitForCount("Mail", 2)
        compose.onNodeWithText("Work").performClick()
        assertHoldingChangesNothing {
            compose.onNode(hasText("Notes") and hasAnyAncestor(isPopup())).performTouchInput { longClick() }
        }
    }

    /** One that is a favorite and one that is not. */
    @Test
    fun holdingAnAppOfTheListChangesNothing() {
        waitForCount("Mail", 2)
        for (label in listOf("Mail", "Notes")) assertHoldingChangesNothing { holdInList(label) }
    }

    private fun search(text: String) {
        waitForCount("Mail", 2)
        compose.onNodeWithContentDescription("Page 1 of 2")
            .performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        compose.onNodeWithContentDescription("Search apps").performTextInput(text)
    }

    @Test
    fun holdingAnAppOfTheSearchChangesNothing() {
        search("notes")
        assertHoldingChangesNothing { holdInList("Notes") }
    }

    private fun openLetters() {
        waitForCount("Mail", 2)
        compose.onNodeWithContentDescription("Letters on the edge").performTouchInput { longClick() }
        // The page has it twice.
        waitForCount("Phone", 1)
    }

    @Test
    fun holdingAnAppOfTheLettersChangesNothing() {
        openLetters()
        assertHoldingChangesNothing { holdInList("Phone") }
    }

    @Test
    fun theMenuHasOnlyWhatTheAppCanDo() {
        holdFavorite("Mail")
        assertEquals(
            listOf(
                "New message",
                "Inbox",
                "Remove from favorites",
                "Add to folder",
                "App info",
                "Uninstall",
                "Edit page",
                "Settings"
            ),
            compose.menuItems()
        )
        assertEquals(listOf("Mail", "In Breu", "Page and Breu"), compose.menuGroups())
        compose.pressBackOnMenu()

        // No shortcuts and part of the system.
        holdFavorite("Phone")
        assertEquals(
            listOf("Remove from favorites", "Add to folder", "App info", "Edit page", "Settings"),
            compose.menuItems()
        )
        assertEquals(listOf("In Breu", "Page and Breu"), compose.menuGroups())
        compose.pressBackOnMenu()

        // Not a favorite, and already in the only folder.
        holdInList("Notes")
        assertEquals(
            listOf("Add to favorites", "Add to folder", "App info", "Uninstall", "Edit page", "Settings"),
            compose.menuItems()
        )
        compose.chooseInMenu("Add to folder")
        assertEquals(listOf("New folder"), compose.foldersInMenu())
    }

    @Test
    fun shortcutsInfoAndUninstallOpenWhatTheySay() {
        for (item in listOf("New message", "Inbox", "App info")) {
            holdFavorite("Mail")
            compose.chooseInMenu(item)
        }
        assertEquals(listOf("com.Mail/new", "com.Mail/inbox", "info com.Mail"), launcherAppsShadow.opened)
        assertNull(nextIntent())

        holdFavorite("Mail")
        compose.chooseInMenu("Uninstall")
        val intent = checkNotNull(nextIntent())
        assertEquals(Intent.ACTION_DELETE to "package:com.Mail", intent.action to intent.dataString)
        assertEquals(listOf("Agenda", "Work", "Notes", "Mail", "Phone"), order())
    }

    @Test
    fun undoBringsARemovedAppBackToTheSamePlace() {
        for ((label, rest) in listOf(
            "Agenda" to arrayOf("Work", "Notes", "Mail", "Phone"),
            "Mail" to arrayOf("Agenda", "Work", "Notes", "Phone"),
            "Phone" to arrayOf("Agenda", "Work", "Notes", "Mail")
        )) {
            holdFavorite(label)
            compose.chooseInMenu("Remove from favorites")
            waitForOrder(*rest)
            waitForCount(label, 1)
            compose.onNodeWithText("Undo").performClick()
            waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone")
            waitForCount(label, 2)
            compose.onNodeWithText("Undo").assertDoesNotExist()
        }
    }

    @Test
    fun anAppIsAddedToTheFavoritesAndToAFolder() {
        waitForCount("Mail", 2)
        holdInList("Notes")
        compose.chooseInMenu("Add to favorites")
        waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone", "Notes")
        compose.onNodeWithText("Undo").assertDoesNotExist()

        holdFavorite("Mail")
        compose.chooseInMenu("Add to folder")
        assertEquals(listOf("Work", "New folder"), compose.foldersInMenu())
        compose.onNodeWithText("New folder").assertIsDisplayed()
        compose.onNode(hasText("Work") and hasAnyAncestor(isPopup())).performClick()
        waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone", "Notes")
    }

    @Test
    fun aFavoriteLeavesItsPlaceForAFolderAndUndoBringsItBack() {
        holdFavorite("Mail")
        compose.chooseFolderInMenu("Work")
        waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone")
        // Only in the list now.
        waitForCount("Mail", 1)
        compose.onNodeWithText("Moved to folder").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        waitForCount("Mail", 2)
        compose.onNodeWithText("Work").performClick()
        compose.onNode(hasText("Notes") and hasAnyAncestor(isPopup())).assertIsDisplayed()
        compose.onNode(hasText("Mail") and hasAnyAncestor(isPopup())).assertDoesNotExist()
    }

    /** The keyboard of a new folder has the focus at once. */
    private fun nameNewFolder(name: String) {
        compose.chooseFolderInMenu("New folder")
        val field = compose.onNodeWithContentDescription("Folder name").assertIsFocused()
        if (name.isNotEmpty()) field.performTextInput(name)
    }

    @Test
    fun aNewFolderHoldsTheAppInItsPlaceAndUndoTakesItAway() {
        holdFavorite("Agenda")
        nameNewFolder("Study")
        assertEquals("Nothing before the end", listOf("Agenda", "Work", "Notes", "Mail", "Phone"), order())
        compose.onNodeWithContentDescription("Folder name").performImeAction()
        waitForOrder("Study", "Agenda", "Work", "Notes", "Mail", "Phone")
        waitForCount("Agenda", 1)
        compose.onNodeWithText("Undo").performClick()
        waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone")
        waitForCount("Study", 0)
    }

    @Test
    fun aNewFolderWithoutANameGetsTheAutomaticOne() {
        holdFavorite("Mail")
        nameNewFolder("")
        compose.onNodeWithText("Done").performClick()
        waitForCount("Mail", 1)
        compose.onNodeWithText("Folder").performClick()
        compose.onNode(hasText("Mail") and hasAnyAncestor(isPopup())).assertIsDisplayed()
    }

    @Test
    fun cancellingTheNameMakesNoFolder() {
        val before = favoritesFile.readText()
        holdFavorite("Mail")
        nameNewFolder("Study")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithContentDescription("Folder name").assertDoesNotExist()
        assertEquals(before, favoritesFile.readText())
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    /** Only with the menus, from the page to the folder. */
    @Test
    fun twoAppsMakeAFolder() {
        holdFavorite("Agenda")
        nameNewFolder("Study")
        compose.onNodeWithText("Done").performClick()
        waitForOrder("Study", "Agenda", "Work", "Notes", "Mail", "Phone")
        holdFavorite("Mail")
        compose.chooseFolderInMenu("Study")
        waitForOrder("Study", "Agenda", "Mail", "Work", "Notes", "Phone")
        compose.activityRule.scenario.recreate()
        waitForCount("Mail", 1)
        compose.onNodeWithText("Study").performClick()
        for (label in listOf("Agenda", "Mail")) {
            compose.onNode(hasText(label) and hasAnyAncestor(isPopup())).assertIsDisplayed()
        }
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** From the page, the search and the letters. Back then goes to the page and not to where the app was. */
    @Test
    fun editPageOpensEditModeFromEveryPlace() {
        val places = listOf<() -> Unit>({ holdFavorite("Mail") }, {
            search("notes")
            holdInList("Notes")
        }, {
            openLetters()
            holdInList("Phone")
        })
        for (hold in places) {
            hold()
            compose.chooseInMenu("Edit page")
            compose.waitUntil(timeoutMillis = 5_000) { compose.isEditorOpen("Page 1") }
            pressBack()
            waitForCount("Mail", 2)
            compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
            compose.onNodeWithContentDescription("Search apps").assertDoesNotExist()
        }
    }

    /** The undo is of the search too, where the app keeps its row and loses its star. */
    @Test
    fun undoIsOfferedInTheSearch() {
        search("mail")
        holdInList("Mail")
        compose.chooseInMenu("Remove from favorites")
        waitForOrder("Agenda", "Work", "Notes", "Phone")
        compose.onNodeWithText("Undo").performClick()
        waitForOrder("Agenda", "Work", "Notes", "Mail", "Phone")
        compose.onNode(hasText("Mail") and hasContentDescription("Favorite")).assertIsDisplayed()
    }

    private fun capture(theme: ThemeStyle) {
        runWithMainThread { assertTrue(app.layoutStore.update { layout(theme) }) }
        val name = if (theme == ThemeStyle.Dark) "dark" else "light"
        holdFavorite("Mail")
        compose.captureScreen("app_menu_on_page_$name")
        compose.chooseInMenu("Remove from favorites")
        waitForOrder("Agenda", "Work", "Notes", "Phone")
        waitForCount("Mail", 1)
        compose.captureScreen("app_removed_on_page_$name")
    }

    private fun captureNewFolder(name: String, folder: String, texts: List<String>) {
        val (add, new, done) = texts
        waitForCount("Mail", 2)
        compose.onAllNodesWithText("Mail").onFirst().performTouchInput { longClick() }
        compose.onNodeWithText(add).performClick()
        compose.captureScreen("app_menu_add_to_folder_$name")
        compose.onNodeWithText(new).performClick()
        compose.captureScreen("app_menu_new_folder_empty_$name")
        compose.onNode(hasSetTextAction()).performTextInput(folder)
        compose.captureScreen("app_menu_new_folder_$name")
        compose.onNodeWithText(done).performClick()
        waitForOrder("Agenda", "Work", "Notes", folder, "Mail", "Phone")
        waitForCount("Mail", 1)
        compose.captureScreen("app_moved_to_folder_$name")
    }

    private val english = listOf("Add to folder", "New folder", "Done")

    @Test
    fun newFolderDark() = captureNewFolder("dark", "Study", english)

    @Test
    fun newFolderLight() {
        runWithMainThread { assertTrue(app.layoutStore.update { layout(ThemeStyle.Light) }) }
        captureNewFolder("light", "Study", english)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun newFolderWithLargeText() =
        captureNewFolder("large_text_pt_dark", "Estudo", listOf("Adicionar à pasta", "Nova pasta", "Concluir"))

    @Test
    fun onThePageDark() = capture(ThemeStyle.Dark)

    @Test
    fun onThePageLight() = capture(ThemeStyle.Light)
}

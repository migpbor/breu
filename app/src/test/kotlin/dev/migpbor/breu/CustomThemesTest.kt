package dev.migpbor.breu

import android.os.Looper
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.copyNamed
import dev.migpbor.breu.ui.theme.themeWithId
import dev.migpbor.breu.ui.theme.toJson
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The themes of the user in the launcher. Only Persiana and its copies have closed modules, which tells them apart. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class CustomThemesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val layoutFile = File(app.filesDir, "layout.json")
    private val folder = File(app.filesDir, "themes")
    private val mine = themeWithId("persiana").copyNamed("Mine")
    private val closedClock = hasText("Clock") and hasStateDescription("Closed")

    private fun save(themeText: String?) {
        layoutFile.writeText(DefaultLayout.copy(themeId = mine.id).toJson())
        if (themeText == null) return
        folder.mkdirs()
        File(folder, "${mine.id}.json").writeText(themeText)
    }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun waitForText(text: String) =
        waitFor(text) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForPage(inPersiana: Boolean) = waitFor("The page, in Persiana: $inPersiana") {
        compose.onAllNodes(hasContentDescription("Page 2 of 3")).fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodes(closedClock).fetchSemanticsNodes().isNotEmpty() == inPersiana
    }

    private fun tap(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun act(description: String) {
        waitFor(description) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
    }

    private fun layout() = runWithMainThread { checkNotNull(app.layoutStore.saved()) }

    private fun names() = runWithMainThread { app.themesSource.all.first() }
        .map { (it.theme as? DataResult.Ok)?.value?.name }

    @Test
    fun theChosenOneIsDrawnAndNoOtherIsRead() {
        save(mine.toJson())
        File(folder, "other.json").writeText("{")
        ActivityScenario.launch(MainActivity::class.java).use { waitForPage(inPersiana = true) }
        assertFalse(File(folder, "other.json.corrupt").exists())
    }

    /** Damaged, not valid and missing. The choice stays saved. */
    @Test
    fun oneThatCannotBeDrawnOpensFrestaWithEveryPage() {
        val texts = listOf(mine.toJson().dropLast(20), mine.toJson().replace("#A9A9A9", "#A90000"), null)
        assertFalse(mine.toJson() == texts[1])
        for (text in texts) {
            folder.deleteRecursively()
            save(text)
            val saved = layoutFile.readText()
            ActivityScenario.launch(MainActivity::class.java).use { waitForPage(inPersiana = false) }
            assertEquals(saved, layoutFile.readText())
            assertEquals(DefaultLayout.pages, Layout.fromJson(saved).pages)
            assertEquals(text != null, File(folder, "${mine.id}.json.corrupt").exists())
        }
    }

    @Test
    fun aCopyIsMadeChosenRenamedAndDeletedInThePicker() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForPage(inPersiana = false)
            val pages = layout().pages
            compose.onRoot().performTouchInput { longClick() }
            compose.chooseInMenu("Breu settings")
            tap("Appearance")
            tap("Theme")
            act("Copy Persiana")
            tap("Done")
            tap("Copy of Persiana")
            waitFor("It is chosen") { layout().themeId !in listOf("fresta", "persiana") }
            act("Rename Copy of Persiana")
            compose.onNodeWithContentDescription("Name of the theme").performTextReplacement("Evening")
            tap("Done")
            waitFor("The new name") { names() == listOf("Evening") }
            scenario.recreate()
            waitForText("Evening")
            compose.runOnUiThread { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            waitForText("Evening, dark")

            tap("Theme")
            act("Delete Evening")
            tap("Delete theme")
            waitFor("Fresta") { layout().themeId == DefaultTheme.id && names().isEmpty() }
            assertEquals(pages, layout().pages)
            waitFor("Nothing of it") { compose.onAllNodes(hasText("Evening")).fetchSemanticsNodes().isEmpty() }
        }
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
    }
}

package dev.migpbor.breu.core.nav

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuProgress
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.brightParts
import dev.migpbor.breu.ui.theme.mattersNow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The line of Fresta on a page with modules that say what is bright, in their real places. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PageLineTest {
    @get:Rule
    val compose = createComposeRule()

    private class TestModule(override val id: String, private val content: @Composable (Modifier) -> Unit) :
        BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(2), default = ModuleSize(2))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = content(modifier.testTag(id))
    }

    private var fraction by mutableStateOf(0.5)
    private lateinit var view: View

    private val registry = ModuleRegistry(
        listOf(
            TestModule("plain") { Text("Nothing here matters now", it.fillMaxHeight()) },
            TestModule("book") {
                Box(it.fillMaxHeight()) {
                    BreuProgress(fraction, finished = false, ProgressSize.Full, description = null)
                    Text("A book")
                }
            },
            TestModule("event") {
                Box(it) { Text("The next event", Modifier.height(40.dp).mattersNow(MattersNow.Next)) }
            },
            TestModule("later") {
                Box(it) { Text("A later event", Modifier.height(40.dp).mattersNow(MattersNow.Next)) }
            },
            TestModule("field") { Field(it) }
        )
    )

    @Composable
    private fun Field(modifier: Modifier) {
        var typing by remember { mutableStateOf(false) }
        BasicTextField(
            state = rememberTextFieldState("Typed"),
            textStyle = BreuTheme.typography.body.copy(color = Color.Gray),
            // It blinks, so it must not be in a picture.
            cursorBrush = SolidColor(Color.Transparent),
            modifier = modifier
                .mattersNow(if (typing) MattersNow.Typing else null)
                .fillMaxWidth()
                .height(48.dp)
                .onFocusChanged { typing = it.isFocused }
        )
    }

    private fun show(vararg ids: String, darkTheme: Boolean = true, index: IndexEdge = IndexEdge.Off) {
        val pages = listOf(Page("1", modules = ids.map { ModuleInstance(it, it) }), Page("2"))
        compose.setContent {
            view = LocalView.current
            BreuTheme(darkTheme) {
                NavigationHost(Layout(pages = pages), registry, null, {}, {}, {}, {}, strip = indexStrip(index))
            }
        }
        compose.waitForIdle()
    }

    /** The rows of pixels from the top of the module [id], for this [share] of it. */
    private fun beside(id: String, share: Double = 1.0): IntRange {
        val place = compose.onNodeWithTag(id).getUnclippedBoundsInRoot()
        val top = (place.top.value * DENSITY).roundToInt()
        val height = (place.bottom - place.top).value * DENSITY
        return top until top + (height * share).roundToInt()
    }

    /** Without a tap, which would show the handle of the cursor. */
    private fun type() {
        compose.onNodeWithTag("field").requestFocus()
        compose.waitForIdle()
    }

    private fun assertBright(vararg expected: IntRange) =
        assertEquals(expected.toList(), compose.screenImage().brightParts(DENSITY))

    @Test
    fun theProgressIsBesideItsModule() {
        show("plain", "book", "field")
        assertBright(beside("book", 0.5))
        fraction = 0.25
        assertBright(beside("book", 0.25))
        fraction = 0.0
        assertBright()
        // Enough to be seen: 8 dp.
        fraction = 0.001
        val top = beside("book").first
        assertBright(top until top + 8 * DENSITY)
        fraction = 1.0
        assertBright(beside("book"))
    }

    @Test
    fun onlyTheFirstThingThatMattersIsBrightAndTypingComesBeforeIt() {
        show("event", "later", "field")
        assertBright(0 until 40 * DENSITY)
        type()
        assertBright(beside("field"))
    }

    @Test
    fun theProgressStaysWhileAnotherModuleMatters() {
        show("book", "event")
        val event = beside("event").first
        assertBright(beside("book", 0.5), event until event + 40 * DENSITY)
    }

    /** Nothing else moves a page, which never scrolls. */
    @Test
    fun theBrightPartsFollowTheirModulesWhenTheKeyboardMovesThePage() {
        show("plain", "event", "book", "later", "field")
        type()
        val before = beside("book")
        assertBright(beside("book", 0.5), beside("field"))

        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 800))
                .build()
            checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
        }
        assertTrue(beside("book").first < before.first)
        assertBright(beside("book", 0.5), beside("field"))
    }

    /** The letters are on that side, so the line is between them and the modules. */
    @Test
    fun theLineIsClearOfAnAlphabetIndexOnTheLeft() {
        var strip = IndexStrip.None
        compose.setContent { BreuTheme { strip = indexStrip(IndexEdge.Left) } }
        compose.waitForIdle()
        val margin = 16.dp
        val content = strip.left + margin
        val free = strip.freeLeftMargin(margin)
        assertEquals(strip.fromEdge + strip.width, content - free)
        // The bright line has 2 dp.
        assertTrue("$free", free >= 4.dp)
    }

    @Test
    fun theLineWithAnAlphabetIndexOnTheLeft() {
        show("plain", "book", index = IndexEdge.Left)
        // The letters take 24 dp, and the modules start 4 dp after them.
        val book = compose.onNodeWithTag("book").getUnclippedBoundsInRoot()
        assertEquals(28f, book.left.value, 0f)
        assertEquals(
            listOf(beside("book", 0.5)),
            compose.screenImage().brightParts(DENSITY, x = 26 * DENSITY)
        )
    }

    private fun captureTyping(theme: String) {
        show("plain", "field", "event", darkTheme = theme == "dark")
        type()
        compose.captureScreen("page_line_typing_$theme")
    }

    @Test fun typingDark() = captureTyping("dark")

    @Test fun typingLight() = captureTyping("light")

    private fun captureNothing(theme: String) {
        show("plain", "field", darkTheme = theme == "dark")
        compose.captureScreen("page_line_nothing_$theme")
    }

    @Test fun nothingDark() = captureNothing("dark")

    @Test fun nothingLight() = captureNothing("light")

    private companion object {
        /** Of xhdpi. */
        const val DENSITY = 2
    }
}

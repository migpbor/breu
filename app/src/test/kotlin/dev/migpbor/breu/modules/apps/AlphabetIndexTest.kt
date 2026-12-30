package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestSources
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
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.modules.clock.ClockModule
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.brightParts
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The letters beside real pages, on top of the real data sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class AlphabetIndexTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val icons = AppIconSource(context, UiTestSources.dispatcher)
    private lateinit var view: View
    private var pageId by mutableStateOf<String?>(null)
    private var open by mutableStateOf(false)
    private var shownEdge by mutableStateOf(IndexEdge.Right)
    private var searches = 0

    /** Fills the page, so that its bounds are those of the page. */
    private object Block : BreuModule {
        override val id = "block"
        override val name = R.string.app_list
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(3), default = ModuleSize(3), fillsPage = true)
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Spacer(modifier.fillMaxHeight().testTag("block"))
    }

    private val someApps = listOf(
        "99", "1Password", "Agenda", "Água", "Banco", "Câmera", "Drive", "Época", "Fotos", "Gmail", "Horas", "Insta",
        "Jogos", "KOReader", "Livros", "Mapas", "Notas", "Oficina", "Player", "Quiz", "Rádio", "Spotify", "Telefone",
        "Uber", "Viagens", "WhatsApp", "Xadrez", "YouTube", "Zoom"
    )
    private val letters = listOf("#") + ('A'..'Z').map { it.toString() }

    private fun show(
        edge: IndexEdge = IndexEdge.Right,
        darkTheme: Boolean = true,
        apps: List<String> = someApps,
        navigation: NavigationStyle = NavigationStyle.Pages,
        context: Context = this.context,
        theme: Theme = DefaultTheme,
        style: AppStyle = AppStyle.ColorIcons
    ) {
        val installed = apps.map { App("com.$it", "com.$it.Main", it) }
        installed.forEach { installApp(it, ColorDrawable(0xFF1E88E5.toInt())) }
        // First, so that no screenshot depends on how long that takes.
        runBlocking { installed.forEach { icons.icon(it) } }
        val scope = UiTestSources.scope()
        val source = AppsSource(context, scope)
        val index = AlphabetIndex(source, icons, FavoritesSource(source, File(folder.root, "favorites.json"), scope))
        val pages = listOf("clock", "block").map { Page(it, modules = listOf(ModuleInstance(it, it))) }
        val registry = ModuleRegistry(listOf(ClockModule(ClockSource(this.context)), Block))
        shownEdge = edge
        compose.setContent {
            view = LocalView.current
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                index.Around(shownEdge, navigation, style, open, onOpen = { open = true }) { strip ->
                    NavigationHost(
                        layout = Layout(pages = pages, navigation = navigation),
                        registry = registry,
                        pageId = pageId,
                        onPageChange = { pageId = it },
                        onEdit = {},
                        onSetUp = {},
                        onSearch = { searches++ },
                        strip = strip
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private val column
        get() = compose.onNodeWithContentDescription("Letters on the edge")

    private val fingerLetter
        get() = compose.onNodeWithTag(FINGER)

    private fun heading(letter: String) =
        compose.onNode(hasContentDescription(if (letter == "#") "Numbers and symbols" else letter) and isHeading())

    /** The middle of a letter, drawn or not. */
    private fun androidx.compose.ui.test.TouchInjectionScope.place(letter: String) =
        Offset(centerX, height * (letters.indexOf(letter) + 0.5f) / letters.size)

    /** A tap belongs to what is below, so the finger slides a little to open the letters. */
    private fun androidx.compose.ui.test.TouchInjectionScope.slideFrom(letter: String) {
        down(place(letter))
        moveBy(Offset(0f, viewConfiguration.touchSlop + 1))
        moveTo(place(letter))
    }

    private fun touch(letter: String) = column.performTouchInput { slideFrom(letter) }

    private fun slideTo(letter: String) = column.performTouchInput { moveTo(place(letter)) }

    private fun lift() = column.performTouchInput { up() }

    private fun assertListIsAt(letter: String) {
        compose.waitForIdle()
        heading(letter).assertIsDisplayed()
        assertEquals("$letter is at the top", 0f, heading(letter).getUnclippedBoundsInRoot().top.value, 1f)
    }

    private fun assertFingerIsOn(letter: String) {
        fingerLetter.assertIsDisplayed().assertContentDescriptionEquals(letter)
        assertListIsAt(letter)
    }

    @Test
    fun touchOpensTheListSlidingMovesItAndLiftingKeepsIt() {
        show()
        assertFalse(open)
        touch("C")
        assertTrue(open)
        assertFingerIsOn("C")
        for (letter in listOf("D", "M", "Z", "B")) {
            slideTo(letter)
            assertFingerIsOn(letter)
        }
        lift()
        fingerLetter.assertDoesNotExist()
        assertListIsAt("B")

        val before = compose.onNodeWithText("Época").getUnclippedBoundsInRoot().top
        compose.onNodeWithText("Drive").performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, 200f), endVelocity = 0f)
        }
        assertTrue(compose.onNodeWithText("Época").getUnclippedBoundsInRoot().top < before - 50.dp)
        compose.onNodeWithText("Época").performClick()
        assertEquals("com.Época", shadowOf(context).nextStartedActivity.component?.packageName)
        assertEquals("The list is not a page", 0 to null, searches to pageId)
    }

    /** Whether anything is drawn where the letters are, from top to bottom of the screen without the dots. */
    private fun drawsAtTheEdge(): Boolean {
        val image = compose.screenImage()
        return (image.width - 40 until image.width).any { x ->
            (0 until image.height - 100).any { y -> image.getPixel(x, y) != Color.BLACK }
        }
    }

    @Test
    fun theLettersAreHiddenUntilTheEdgeIsTouched() {
        pageId = "block"
        show()
        assertFalse("At rest", drawsAtTheEdge())
        touch("M")
        assertTrue(open)
        assertFingerIsOn("M")
        assertTrue("With the finger there", drawsAtTheEdge())
        slideTo("P")
        assertFingerIsOn("P")
        lift()
        assertFalse("On the list that stays", drawsAtTheEdge())

        // They work again from there.
        touch("F")
        assertFingerIsOn("F")
        assertTrue(drawsAtTheEdge())
        lift()
        compose.runOnIdle { open = false }
        compose.waitForIdle()
        assertFalse("Back on the page", drawsAtTheEdge())
    }

    /** As it is drawn: the name in focus is larger without another layout. */
    private fun textSize(node: SemanticsNodeInteraction): Float {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val drawn = compose.onNode(hasTextExactly(layout.layoutInput.text.text), useUnmergedTree = true)
        val scale = if (layout.layoutInput.text.length == 1) {
            1f
        } else {
            drawn.fetchSemanticsNode().boundsInRoot.height / layout.size.height
        }
        return layout.layoutInput.style.fontSize.value * scale
    }

    /** The app whose name is larger than the others. */
    private fun appInFocus(): String {
        compose.waitForIdle()
        return someApps.single {
            val node = compose.onNodeWithText(it)
            node.isDisplayed() && textSize(node) > 18.5f
        }
    }

    private fun scrollBy(pixels: Float) {
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, pixels), endVelocity = 0f)
        }
        compose.waitForIdle()
    }

    private fun lineIsBeside(app: String) {
        // Without what the top of the list cuts.
        val row = compose.onNodeWithText(app).fetchSemanticsNode().boundsInRoot
        val part = compose.screenImage().brightParts(density = 2).single()
        assertEquals(app, row.center.y, (part.first + part.last + 1) / 2f, 1f)
    }

    /** The large letter and the line go with it, and it goes on from the letter without a jump. */
    @Test
    fun theFocusFollowsTheScrollFromTheChosenLetter() {
        show()
        touch("H")
        lift()
        assertEquals("Horas", appInFocus())
        lineIsBeside("Horas")
        val seen = mutableListOf("Horas")
        // One row and its heading are taller than this.
        while (seen.last() != "Zoom" && seen.size < 50) {
            scrollBy(40f)
            val app = appInFocus()
            lineIsBeside(app)
            // The heading in the list comes after it.
            val letter = compose.onAllNodes(hasContentDescription(app.take(1).replace('É', 'E')) and isHeading())
            assertEquals(0f, letter.onFirst().getUnclippedBoundsInRoot().top.value, 0f)
            if (app != seen.last()) seen += app
        }
        assertEquals(someApps.dropWhile { it != "Horas" }, seen)
    }

    private fun capturePersiana(theme: String) {
        show(darkTheme = theme == "dark", theme = Persiana)
        touch("M")
        compose.waitForIdle()
        compose.captureScreen("persiana_letters_touched_$theme")
        lift()
        compose.waitForIdle()
        compose.captureScreen("persiana_letters_$theme")
        assertEquals("Mapas", appInFocus())
        scrollBy(90f)
        assertEquals("Notas", appInFocus())
        compose.captureScreen("persiana_letters_scrolled_$theme")
    }

    @Test
    fun theOpenAppInPersianaDark() = capturePersiana("dark")

    @Test
    fun theOpenAppInPersianaLight() = capturePersiana("light")

    /** At rest, at the first letter, in the middle, at the last one and with the finger lifted. */
    private fun captureReticula(theme: String, edge: IndexEdge) {
        pageId = "block"
        show(edge, darkTheme = theme == "dark", theme = Reticula, style = AppStyle.Dots)
        val name = if (edge == IndexEdge.Left) "reticula_letters_left" else "reticula_letters"
        compose.captureScreen("${name}_rest_$theme")
        touch("A")
        for (letter in listOf("A", "M", "Z")) {
            slideTo(letter)
            assertFingerIsOn(letter)
            compose.captureScreen("${name}_${letter.lowercase()}_$theme")
        }
        slideTo("M")
        lift()
        compose.waitForIdle()
        assertEquals("Mapas", appInFocus())
        compose.captureScreen("${name}_lifted_$theme")
    }

    @Test
    fun reticulaRightDark() = captureReticula("dark", IndexEdge.Right)

    @Test
    fun reticulaRightLight() = captureReticula("light", IndexEdge.Right)

    @Test
    fun reticulaLeftDark() = captureReticula("dark", IndexEdge.Left)

    @Test
    fun reticulaLeftLight() = captureReticula("light", IndexEdge.Left)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun reticulaInLargeText() {
        show(theme = Reticula, style = AppStyle.Dots, navigation = NavigationStyle.Tabs)
        val index = compose.onAllNodesWithContentDescription("Letras na borda")[0]
        index.performTouchInput { slideFrom("M") }
        compose.captureScreen("reticula_letters_large_text_pt_dark")
        index.performTouchInput { up() }
    }

    /** The circles move the letters that are drawn, and never where the finger finds them. */
    @Test
    fun inReticulaEveryLetterIsWhereItIsInTheOtherThemes() {
        show(theme = Reticula, style = AppStyle.Dots)
        touch(letters.first())
        for (letter in letters) {
            slideTo(letter)
            assertFingerIsOn(letter)
        }
        lift()
    }

    /** One app after the other, although a slat that opens moves the ones below it. */
    @Test
    fun inPersianaTheOpenSlatFollowsTheScroll() {
        show(theme = Persiana)
        touch("H")
        lift()
        val seen = mutableListOf(appInFocus())
        while (seen.last() != "Zoom" && seen.size < 50) {
            repeat(40) { if (appInFocus() == seen.last()) scrollBy(40f) }
            val app = appInFocus()
            assertTrue("The scroll goes on after ${seen.last()}", app != seen.last())
            seen += app
        }
        assertEquals(someApps.dropWhile { it != "Horas" }, seen)
    }

    @Test
    fun aLetterNearTheEndHasTheFocusOnItsFirstApp() {
        show()
        for (letter in listOf("V", "Z", "X", "#")) {
            touch(letter)
            lift()
            val app = appInFocus()
            assertEquals(if (letter == "#") "1" else letter, app.take(1))
            lineIsBeside(app)
        }
    }

    @Test
    fun aTapOpensTheAppThatWasTappedAndNotTheOneInFocus() {
        show()
        touch("H")
        lift()
        scrollBy(300f)
        val other = someApps[someApps.indexOf(appInFocus()) + 2]
        compose.onNodeWithText(other).performClick()
        assertEquals("com.$other", shadowOf(context).nextStartedActivity.component?.packageName)
    }

    private fun captureFocus(darkTheme: Boolean) {
        show(darkTheme = darkTheme)
        touch("#")
        lift()
        val list = compose.onNode(hasScrollToIndexAction())
        // The end is where the last app comes on screen, before the space after it.
        listOf("top" to 0, "middle" to 22, "end" to 45).forEach { (name, item) ->
            list.performScrollToIndex(item)
            capture("focus_$name", darkTheme)
        }
    }

    @Test
    fun focusDark() = captureFocus(darkTheme = true)

    @Test
    fun focusLight() = captureFocus(darkTheme = false)

    @Test
    fun theChosenLetterAndItsFirstAppAreLarger() {
        show()
        touch("A")
        val large = textSize(heading("A")) to textSize(compose.onNodeWithText("Agenda"))
        val others = textSize(heading("B")) to textSize(compose.onNodeWithText("Água"))
        assertTrue("$large, $others", large.first > others.first && large.second > others.second)
        slideTo("B")
        assertEquals(large, textSize(heading("B")) to textSize(compose.onNodeWithText("Banco")))
        lift()
        assertEquals("Also after the finger is lifted", large.first, textSize(heading("B")))
    }

    @Test
    fun namesWithAccentsAreUnderTheirLetter() {
        show()
        touch("E")
        assertFingerIsOn("E")
        compose.onNodeWithText("Época").assertIsDisplayed()
        slideTo("A")
        assertFingerIsOn("A")
        assertBetween("Água", "A", "B")
        lift()
    }

    @Test
    fun namesWithNumbersAreUnderTheFirstSign() {
        show()
        touch("#")
        assertFingerIsOn("#")
        assertBetween("99", "#", "A")
        assertBetween("1Password", "#", "A")
        lift()
    }

    private fun assertBetween(app: String, first: String, next: String) {
        val top = compose.onNodeWithText(app).getUnclippedBoundsInRoot().top
        assertTrue(top > heading(first).getUnclippedBoundsInRoot().top)
        assertTrue(top < heading(next).getUnclippedBoundsInRoot().top)
    }

    /** The finger only has to start on the letters. */
    @Test
    fun theFingerMayLeaveTheColumn() {
        show()
        touch("C")
        column.performTouchInput { moveTo(place("M") - Offset(300f, 0f)) }
        assertFingerIsOn("M")
        column.performTouchInput { moveTo(Offset(centerX, -500f)) }
        assertFingerIsOn("#")
        column.performTouchInput { moveTo(Offset(centerX, height + 500f)) }
        assertFingerIsOn("Z")
        lift()
        assertEquals(0 to null, searches to pageId)
    }

    @Test
    fun aPageSwipeAwayFromTheColumnStillChangesPages() {
        show()
        val besideIt = column.fetchSemanticsNode().boundsInRoot.left - 4
        compose.onRoot().performTouchInput {
            swipeWithVelocity(Offset(besideIt, centerY), Offset(besideIt - 400f, centerY), endVelocity = 0f)
        }
        compose.runOnIdle { assertEquals("block" to false, pageId to open) }
    }

    @Test
    fun aSwipeUpAwayFromTheColumnStillOpensTheSearch() {
        show()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(1 to false, searches to open) }
    }

    private fun gestureAreas(pixels: Int) = compose.runOnUiThread {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(pixels, 0, pixels, 0))
            .build()
        checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
    }

    private fun assertStartsAtTheLastPixel(edge: IndexEdge) {
        pageId = "block"
        show(edge)
        gestureAreas(60)
        compose.waitForIdle()
        val index = column.getUnclippedBoundsInRoot()
        val page = compose.onNodeWithTag("block").getUnclippedBoundsInRoot()
        // What screen readers find stays in the margin of the page, because it hides from them what is below it.
        val expected = if (edge == IndexEdge.Right) 336f to 360f else 0f to 54f
        assertEquals(expected, index.left.value to index.right.value)
        // 60 pixels are 30 dp here, and the letters also react to the 24 dp beside them, and no further.
        for ((x, reacts) in if (edge ==
            IndexEdge.Right
        ) {
            listOf(305 to false, 307 to true)
        } else {
            listOf(55 to false, 53 to true)
        }) {
            compose.onRoot().performTouchInput {
                down(Offset(x.dp.toPx(), centerY))
                moveBy(Offset(0f, viewConfiguration.touchSlop + 1))
            }
            compose.waitForIdle()
            assertEquals("At $x", if (reacts) 1 else 0, compose.onAllNodesWithTag(FINGER).fetchSemanticsNodes().size)
            compose.onRoot().performTouchInput { up() }
            if (reacts) compose.runOnIdle { open = false }
        }
        // The letters are hidden, so the page keeps its own margins.
        assertEquals(60f to 336f, page.left.value to page.right.value)
        touch("K")
        assertFingerIsOn("K")
        val large = fingerLetter.getUnclippedBoundsInRoot()
        assertTrue(
            "Beside the finger",
            if (edge ==
                IndexEdge.Right
            ) {
                large.right < index.left
            } else {
                large.left > index.right
            }
        )
        lift()
    }

    @Test
    fun rightEdgeStartsAtTheLastPixelWithTheBackGesture() = assertStartsAtTheLastPixel(IndexEdge.Right)

    @Test
    fun leftEdgeStartsAtTheLastPixelWithTheBackGesture() = assertStartsAtTheLastPixel(IndexEdge.Left)

    /** What Android does with the swipe is its own. When it takes nothing, still nothing happens. */
    @Test
    fun aSidewaysSwipeOnTheBackGestureIsLeftToAndroid() {
        show()
        gestureAreas(60)
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            swipeWithVelocity(Offset(width - 1f, centerY), Offset(width - 400f, centerY + 40), endVelocity = 0f)
        }
        compose.runOnIdle { assertEquals(Triple(false, null, 0), Triple(open, pageId, searches)) }
        compose.onRoot().performTouchInput {
            down(Offset(width - 1f, centerY))
            moveBy(Offset(-30f, 0f))
            cancel()
        }
        compose.runOnIdle { assertEquals(Triple(false, null, 0), Triple(open, pageId, searches)) }
        // The next finger starts from nothing.
        touch("K")
        assertFingerIsOn("K")
        lift()
    }

    /** Android may leave a slow swipe to Breu. A finger that has moved is not one that stays, however long it takes. */
    @Test
    fun aSlowSidewaysSwipeOnTheBackGestureOpensNothing() {
        for (edge in listOf(IndexEdge.Right, IndexEdge.Left)) {
            if (edge == IndexEdge.Right) show() else compose.runOnIdle { shownEdge = edge }
            gestureAreas(60)
            compose.waitForIdle()
            val inwards = if (edge == IndexEdge.Right) -1 else 1
            compose.onRoot().performTouchInput {
                down(Offset(if (edge == IndexEdge.Right) width - 1f else 0f, centerY))
                moveBy(Offset(inwards * (viewConfiguration.touchSlop + 1), 0f))
                // Stays there, and then goes on.
                advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
                moveBy(Offset(inwards * 30f, 4f), delayMillis = viewConfiguration.longPressTimeoutMillis)
            }
            compose.runOnIdle { assertEquals("$edge", Triple(false, null, 0), Triple(open, pageId, searches)) }
            fingerLetter.assertDoesNotExist()
            compose.onRoot().performTouchInput { up() }
            compose.runOnIdle { assertEquals("$edge", Triple(false, null, 0), Triple(open, pageId, searches)) }
        }
    }

    /** A thumb turns as it slides, so it may begin a little sideways. */
    @Test
    fun aSlideThatBeginsSidewaysStillOpensTheLetters() {
        show()
        gestureAreas(60)
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            down(Offset(width - 1f, centerY))
            moveBy(Offset(-20f, -10f))
            moveBy(Offset(-10f, -60f))
        }
        compose.runOnIdle { assertTrue(open) }
        fingerLetter.assertIsDisplayed()
        compose.onRoot().performTouchInput { up() }
        assertEquals(0 to null, searches to pageId)
    }

    /** With few apps there is room above and below the letters. A slide up or down there opens them too. */
    @Test
    fun besideTheLettersOnlyASidewaysSwipeIsOfThePage() {
        show(apps = listOf("Agenda", "Banco"))
        for (end in listOf(0.1f, 0.85f)) {
            for (way in listOf(-1, 1)) {
                compose.onRoot().performTouchInput {
                    down(Offset(width - 1f, height * end))
                    repeat(4) { moveBy(Offset(0f, way * 30f)) }
                    up()
                }
                compose.runOnIdle { assertEquals(Triple(true, null, 0), Triple(open, pageId, searches)) }
                compose.runOnIdle { open = false }
            }
        }
        compose.onRoot().performTouchInput {
            val start = Offset(width - 1f, height * 0.85f)
            swipeWithVelocity(start, start - Offset(400f, 0f), endVelocity = 0f)
        }
        compose.runOnIdle { assertEquals("block" to false, pageId to open) }
    }

    @Test
    fun aTapOnTheEdgeDoesNotOpenTheLetters() {
        show()
        for (pixels in listOf(0, 60)) {
            gestureAreas(pixels)
            compose.waitForIdle()
            for (dp in listOf(0, 1, 4, 12)) {
                compose.onRoot().performTouchInput {
                    down(Offset(width - 1f - dp * density, centerY))
                    up()
                }
                compose.runOnIdle { assertFalse("$dp dp", open) }
            }
        }
    }

    @Test
    fun offLeavesThePageAsItWas() {
        pageId = "block"
        show(IndexEdge.Off)
        column.assertDoesNotExist()
        val page = compose.onNodeWithTag("block").getUnclippedBoundsInRoot()
        assertEquals(60f to 336f, page.left.value to page.right.value)
        compose.onRoot().performTouchInput { swipeLeft(startX = right - 4, endX = left) }
        assertFalse(open)
    }

    @Test
    fun screenReaderOpensTheListAndFindsAHeadingForEachLetter() {
        show()
        val action = column.fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Open the list of all apps", action.label)
        column.performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(open)
        assertListIsAt("#")
        heading("A").assertIsDisplayed()
        heading("B").assertIsDisplayed()
    }

    @Test
    fun withoutAppsThereAreNoLetters() {
        show(apps = emptyList())
        column.assertDoesNotExist()
        compose.runOnIdle { open = true }
        compose.onNodeWithText("No apps to show.").assertIsDisplayed()
    }

    private fun captureUnreadable(darkTheme: Boolean) {
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed") else null
        }
        open = true
        show(darkTheme = darkTheme, context = failing)
        compose.onNodeWithText("The apps could not be read.").assertIsDisplayed()
        capture("error", darkTheme)
    }

    @Test
    fun unreadableDark() = captureUnreadable(darkTheme = true)

    @Test
    fun unreadableLight() = captureUnreadable(darkTheme = false)

    private fun assertEveryLetterIsReachable() {
        show()
        touch(letters.first())
        letters.forEach {
            slideTo(it)
            assertFingerIsOn(it)
        }
        lift()
    }

    @Test
    fun everyLetterIsReachable() = assertEveryLetterIsReachable()

    @Test
    @Config(qualifiers = "w320dp-h400dp", fontScale = 2f)
    fun everyLetterIsReachableWithLargeTextOnASmallScreen() = assertEveryLetterIsReachable()

    private fun capture(name: String, darkTheme: Boolean) =
        compose.captureScreen("alphabet_index_${name}_${if (darkTheme) "dark" else "light"}")

    /** On the page with nothing but its dots, because the time on the clock changes. */
    private fun captureStates(darkTheme: Boolean, edge: IndexEdge, name: String) {
        pageId = "block"
        show(edge, darkTheme)
        capture("${name}rest", darkTheme)
        touch("M")
        capture("${name}in_use", darkTheme)
        lift()
        capture("${name}lifted", darkTheme)
    }

    @Test
    fun rightDark() = captureStates(darkTheme = true, IndexEdge.Right, name = "")

    @Test
    fun rightLight() = captureStates(darkTheme = false, IndexEdge.Right, name = "")

    @Test
    fun leftDark() = captureStates(darkTheme = true, IndexEdge.Left, name = "left_")

    @Test
    fun leftLight() = captureStates(darkTheme = false, IndexEdge.Left, name = "left_")

    private fun captureLargeText(darkTheme: Boolean) {
        show(darkTheme = darkTheme, navigation = NavigationStyle.Tabs)
        val index = compose.onAllNodesWithContentDescription("Letras na borda")[0]
        index.performTouchInput { slideFrom("M") }
        capture("large_text_pt", darkTheme)
        index.performTouchInput { up() }
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = captureLargeText(darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = captureLargeText(darkTheme = false)

    private companion object {
        const val FINGER = "letter beside the finger"
    }
}

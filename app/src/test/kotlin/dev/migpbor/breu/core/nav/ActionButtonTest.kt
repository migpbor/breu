package dev.migpbor.breu.core.nav

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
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
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.ButtonColor
import dev.migpbor.breu.data.apps.ButtonDistance
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.ButtonStyle
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.QuickAction.OpenApp
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shortcut button beside the dots or the tabs. The one in the whole launcher is in ShortcutButtonTest. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ActionButtonTest {
    @get:Rule
    val compose = createComposeRule()

    private object Clock : BreuModule {
        override val id = "clock"
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6), default = ModuleSize(6))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Text("09:41", modifier.fillMaxHeight(), style = BreuTheme.typography.clock)
    }

    private val agenda = OpenApp(App("com.agenda", "com.agenda.Main", "Agenda"))
    private val maps = OpenApp(App("com.mapas", "com.mapas.Main", "Mapas"))
    private val twoApps = ShortcutButton(ButtonSide.Right, tap = agenda, swipeUp = maps)

    private val done = mutableListOf<QuickAction>()
    private var searches = 0
    private var buttonSettings = 0
    private var pageId: String? = null

    private fun show(
        button: ShortcutButton = twoApps,
        style: NavigationStyle = NavigationStyle.Pages,
        pages: Int = 3,
        darkTheme: Boolean = true
    ) {
        val clock = ModuleInstance("clock_1", "clock", size = ModuleSize(6))
        val ids = listOf("reading", "everyday", "day") + (4..pages).map { "page_$it" }
        val layout = Layout(navigation = style, pages = ids.take(pages).map { Page(it, modules = listOf(clock)) })
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                NavigationHost(
                    layout = layout,
                    registry = ModuleRegistry(listOf(Clock)),
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onEdit = {},
                    onSetUp = {},
                    onSearch = { searches++ },
                    button = button,
                    onAction = { done += it },
                    onButtonSettings = { buttonSettings++ }
                )
            }
        }
    }

    private val button
        get() = compose.onNode(hasContentDescription("Shortcut button.", substring = true))

    private fun assertDone(vararg actions: QuickAction, searches: Int = 0) = compose.runOnIdle {
        assertEquals(actions.toList() to searches, done to this.searches)
    }

    @Test
    fun aTapAndASwipeUpDoTheirOwnAction() {
        show()
        button.performClick()
        assertDone(agenda)
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(agenda, maps)
        compose.runOnIdle { assertEquals(null to 0, pageId to buttonSettings) }
    }

    @Test
    fun aSwipeUpBesideTheButtonOpensTheSearch() {
        show()
        val edge = button.fetchSemanticsNode().boundsInRoot
        for (start in listOf(Offset(edge.left - 4, edge.center.y), Offset(edge.center.x, edge.top - 4))) {
            compose.onRoot().performTouchInput {
                down(start)
                repeat(10) { moveBy(Offset(0f, -40f)) }
                up()
            }
        }
        assertDone(searches = 2)
    }

    @Test
    fun aSwipeUpWorksInTabsToo() {
        show(style = NavigationStyle.Tabs)
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(maps)
        compose.onNodeWithText("Day").performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(maps, searches = 1)
    }

    @Test
    fun aLongPressOnlyOpensTheSettingsOfTheButton() {
        show()
        button.performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, buttonSettings) }
        assertDone()
        assertFalse(compose.isMenuOpen())
    }

    @Test
    fun otherMovesOnTheButtonAreOnesOfThePage() {
        show()
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 60f) }
        button.performTouchInput { swipeLeft(startX = centerX, endX = centerX - 400f) }
        assertDone()
        compose.runOnIdle { assertEquals("everyday", pageId) }
    }

    /** What NavigationHost gets is Nothing, and the launcher does nothing with it. It never becomes a search. */
    @Test
    fun aSwipeUpWithoutAnActionDoesNotOpenTheSearch() {
        show(ShortcutButton(ButtonSide.Left))
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(QuickAction.Nothing)
    }

    @Test
    fun screenReadersGetBothActionsWithTheNamesOfTheApps() {
        show()
        val node = compose.onNodeWithContentDescription("Shortcut button. Tap: Agenda. Swipe up: Mapas.")
            .fetchSemanticsNode().config
        assertEquals("Open Agenda", node[SemanticsActions.OnClick].label)
        assertEquals("Set up the button", node[SemanticsActions.OnLongClick].label)
        val swipe = node[SemanticsActions.CustomActions].single()
        assertEquals("Open Mapas", swipe.label)
        compose.runOnIdle { swipe.action() }
        assertDone(maps)
    }

    @Test
    fun screenReadersHearThatAnAppIsGone() {
        show(ShortcutButton(ButtonSide.Right, tap = QuickAction.Search, swipeUp = OpenApp("Mapas", app = null)))
        val node = compose.onNodeWithContentDescription(
            "Shortcut button. Tap: Search apps. Swipe up: Mapas, not installed."
        )
            .fetchSemanticsNode().config
        assertTrue(node[SemanticsActions.CustomActions].isEmpty())
    }

    @Test
    fun itIsLargeEnoughAndStaysClearOfThePage() {
        show()
        button.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val dots = compose.onNodeWithContentDescription("Page 1 of 3").getUnclippedBoundsInRoot()
        assertTrue(button.getUnclippedBoundsInRoot().top >= dots.top)
    }

    /** A single page has no dots or tabs, so the bar is only for the button. */
    @Test
    fun aSinglePageHasTheButtonToo() {
        show(pages = 1)
        button.assertIsDisplayed().performClick()
        assertDone(agenda)
        compose.onNodeWithContentDescription("Page 1 of 1").assertDoesNotExist()
        compose.captureScreen("shortcut_button_single_page_dark")
    }

    @Test
    fun itIsOffByDefault() {
        show(ShortcutButton())
        button.assertDoesNotExist()
    }

    /** What is on screen now, for the tests that change it. */
    private var shown by mutableStateOf(twoApps)
    private var navigation by mutableStateOf(NavigationStyle.Pages)
    private var theme by mutableStateOf(DefaultTheme)
    private var looks by mutableStateOf<AppLooks?>(null)

    private val red = 0xFFD32F2F.toInt()
    private val green = 0xFF2E9E44.toInt()

    /** Agenda is green and Mapas is red. */
    private fun colorful(colorPolicy: ColorPolicy = ColorPolicy()): AppLooks {
        val icons = AppIconSource(ApplicationProvider.getApplicationContext(), UiTestSources.dispatcher)
        listOf(agenda to green, maps to red).forEach { (action, color) ->
            installApp(checkNotNull(action.app), ColorDrawable(color))
        }
        return AppLooks(icons, colorPolicy)
    }

    @Composable
    private fun Host(button: ShortcutButton, style: NavigationStyle, modifier: Modifier = Modifier) {
        NavigationHost(
            layout = Layout(navigation = style, pages = listOf("reading", "everyday", "day").map(::Page)),
            registry = ModuleRegistry(listOf(Clock)),
            pageId = pageId,
            onPageChange = { pageId = it },
            onEdit = {},
            onSetUp = {},
            onSearch = { searches++ },
            modifier = modifier,
            button = button,
            onAction = { done += it },
            onButtonSettings = { buttonSettings++ },
            looks = looks
        )
    }

    private fun showWhatChanges(motion: Motion = Motion.None) = compose.setContent {
        BreuTheme(theme = theme) {
            CompositionLocalProvider(LocalMotion provides motion) { Host(shown, navigation) }
        }
    }

    private val themes = listOf(DefaultTheme, Reticula, Persiana)
    private val sides = ButtonSide.entries - ButtonSide.Off

    private fun assertTheButtonWorks(case: String) {
        done.clear()
        button.performClick()
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        // Also from its corners.
        button.performTouchInput { swipeUp(startY = bottom - 1, endY = bottom - 400f) }
        button.performTouchInput { swipe(topLeft, topLeft - Offset(0f, 400f)) }
        compose.runOnIdle { assertEquals(case, listOf(agenda, maps, maps, maps) to 0, done.toList() to searches) }
    }

    @Test
    fun aTapAndASwipeUpWorkInEveryPlaceAndSize() {
        showWhatChanges()
        for (style in NavigationStyle.entries) {
            for (side in sides) {
                for (distance in ButtonDistance.entries) {
                    for (size in ButtonSize.entries) {
                        navigation = style
                        shown = twoApps.copy(side = side, style = ButtonStyle(distance = distance, size = size))
                        assertTheButtonWorks("$style, ${shown.side}, ${shown.style}")
                    }
                }
            }
        }
    }

    @Test
    fun everyLookHasTheTouchAreaOfTheThemeAndWorks() {
        showWhatChanges()
        for (drawn in themes) {
            theme = drawn
            shown = twoApps
            val ofTheme = button.getUnclippedBoundsInRoot()
            for (look in ButtonLook.entries) {
                shown = twoApps.copy(style = ButtonStyle(look))
                assertEquals("${drawn.id}, $look", ofTheme, button.getUnclippedBoundsInRoot())
                assertTheButtonWorks("${drawn.id}, $look")
                button.performTouchInput { longClick() }
            }
        }
        compose.runOnIdle { assertEquals(themes.size * ButtonLook.entries.size, buttonSettings) }
    }

    @Test
    fun theTouchAreaIsLargeEnoughAndStaysBelowThePage() {
        showWhatChanges()
        for (drawn in themes) {
            for (side in sides) {
                for (distance in ButtonDistance.entries) {
                    for (size in ButtonSize.entries) {
                        theme = drawn
                        shown = twoApps.copy(side = side, style = ButtonStyle(distance = distance, size = size))
                        val case = "${drawn.id}, $side, ${shown.style}"
                        val area = button.getUnclippedBoundsInRoot()
                        assertTrue(case, area.width >= 56.dp && area.height >= 56.dp)
                        assertTrue(case, area.left >= 0.dp && area.right <= 360.dp && area.bottom <= 772.dp)
                        val bar = compose.onNodeWithContentDescription("Page 1 of 3").getUnclippedBoundsInRoot()
                        assertTrue(case, area.top >= bar.top)
                    }
                }
            }
        }
    }

    @Test
    fun eachDistanceIsFurtherFromTheSide() {
        showWhatChanges()
        for (side in listOf(ButtonSide.Left, ButtonSide.Right)) {
            val distances = ButtonDistance.entries.map {
                shown = twoApps.copy(side = side, style = ButtonStyle(distance = it))
                val area = button.getUnclippedBoundsInRoot()
                if (side == ButtonSide.Left) area.left else 360.dp - area.right
            }
            assertEquals(listOf(8.dp, 32.dp, 56.dp), distances)
        }
        shown = twoApps.copy(side = ButtonSide.Center)
        val area = button.getUnclippedBoundsInRoot()
        assertEquals(180.dp, area.left + area.width / 2)
    }

    /** Android takes a swipe up that begins there, so the button must be above it. */
    @Test
    fun itStaysAboveTheGesturesOfAndroid() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            BreuTheme { Host(shown, NavigationStyle.Pages) }
        }
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.mandatorySystemGestures(), Insets.of(0, 0, 0, 64))
                .build()
            checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
        }
        assertEquals((780 - 32).dp, button.getUnclippedBoundsInRoot().bottom)
        assertTheButtonWorks("with the gestures of Android")
    }

    /** The pixels of the touch area that are not the background, by color. */
    private fun colorsOnTheButton(): Map<Int, Int> {
        compose.waitForIdle()
        val area = button.fetchSemanticsNode().boundsInRoot
        val image = compose.screenImage()
        val pixels = IntArray(area.width.toInt() * area.height.toInt())
        val (left, top) = area.left.toInt() to area.top.toInt()
        image.getPixels(pixels, 0, area.width.toInt(), left, top, area.width.toInt(), area.height.toInt())
        image.recycle()
        return pixels.filter { it != AndroidColor.BLACK }.groupingBy { it }.eachCount()
    }

    private fun Map<Int, Int>.reds() = filterKeys { AndroidColor.red(it) > AndroidColor.green(it) }.values.sum()
    private fun Map<Int, Int>.greens() = filterKeys { AndroidColor.green(it) > AndroidColor.red(it) }.values.sum()
    private fun Map<Int, Int>.areGray() =
        keys.all { AndroidColor.red(it) == AndroidColor.green(it) && AndroidColor.green(it) == AndroidColor.blue(it) }

    @Test
    fun theUpperPartGrowsWhileTheFingerGoesUp() {
        looks = colorful()
        showWhatChanges(Motion.Subtle)
        for (drawn in themes) {
            theme = drawn
            val rest = colorsOnTheButton()
            assertTrue("The part of the tap is the larger one", rest.greens() > rest.reds() && rest.reds() > 0)
            button.performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(0f, -12f)) }
            }
            val swiped = colorsOnTheButton()
            assertTrue(drawn.id, swiped.reds() > swiped.greens() && swiped.reds() > rest.reds())
            button.performTouchInput { up() }
            assertEquals(drawn.id, rest, colorsOnTheButton())
        }
        assertDone(maps, maps, maps)
    }

    @Test
    fun nothingGrowsWithoutMotionOrWithoutAnAction() {
        looks = colorful()
        var motion by mutableStateOf(Motion.None)
        compose.setContent {
            BreuTheme { CompositionLocalProvider(LocalMotion provides motion) { Host(shown, navigation) } }
        }
        for ((moves, swipeUp) in listOf(Motion.None to maps, Motion.Subtle to QuickAction.Nothing)) {
            motion = moves
            shown = twoApps.copy(swipeUp = swipeUp)
            val rest = colorsOnTheButton()
            button.performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(0f, -12f)) }
            }
            assertEquals(rest, colorsOnTheButton())
            button.performTouchInput { up() }
        }
    }

    @Test
    fun itIsGrayWithoutAnAppAndWhenTheMarkersAre() {
        looks = colorful()
        showWhatChanges()
        assertFalse(colorsOnTheButton().areGray())
        shown = twoApps.copy(tap = QuickAction.Search)
        colorsOnTheButton().let { assertTrue(it.greens() == 0 && it.reds() > 0) }
        shown = twoApps.copy(tap = QuickAction.Search, swipeUp = OpenApp("Mapas", app = null))
        assertTrue(colorsOnTheButton().areGray())
        shown = twoApps
        looks = colorful(ColorPolicy(inColor = emptySet()))
        for (look in ButtonLook.entries - ButtonLook.Invisible) {
            shown = twoApps.copy(style = ButtonStyle(look, ButtonColor.App))
            colorsOnTheButton().let { assertTrue("$look", it.isNotEmpty() && it.areGray()) }
        }
    }

    @Test
    fun anInvisibleOneDrawsNothing() {
        looks = colorful()
        showWhatChanges()
        shown = twoApps.copy(style = ButtonStyle(ButtonLook.Invisible))
        assertEquals(emptyMap<Int, Int>(), colorsOnTheButton())
        compose.onNodeWithContentDescription("Shortcut button. Tap: Agenda. Swipe up: Mapas.").assertExists()
    }

    @Test
    fun theColorOfAQuietLookIsTheOneThatWasChosen() {
        looks = colorful()
        showWhatChanges()
        for (look in ButtonLook.entries.filter { it.hasColor }) {
            fun colors(color: ButtonColor): Map<Int, Int> {
                shown = twoApps.copy(style = ButtonStyle(look, color))
                return colorsOnTheButton()
            }
            assertTrue("$look", colors(ButtonColor.App).let { it.greens() > 0 && it.reds() == 0 })
            val white = colors(ButtonColor.White)
            val gray = colors(ButtonColor.Gray)
            assertTrue("$look", white.areGray() && gray.areGray())
            assertTrue("$look", white.keys.max() > gray.keys.max())
        }
    }

    /** Every position with pages and with tabs, one below the other, so that one picture has all of them. */
    private fun captureEveryPlace(name: String, look: ButtonLook, drawn: Theme, version: String) {
        looks = colorful()
        compose.setContent {
            BreuTheme(darkTheme = version == "dark", theme = drawn) {
                Column(Modifier.fillMaxSize()) {
                    NavigationStyle.entries.forEach { style ->
                        sides.forEach { side ->
                            val button = twoApps.copy(side = side, style = ButtonStyle(look))
                            Host(button, style, modifier = Modifier.weight(1f))
                            BreuDivider()
                        }
                    }
                }
            }
        }
        compose.captureScreen("shortcut_button_${name}_$version")
    }

    private fun captureLook(look: ButtonLook, version: String) =
        captureEveryPlace("look_${look.name.lowercase()}", look, DefaultTheme, version)

    @Test fun lookAsThemeDark() = captureLook(ButtonLook.AsTheme, "dark")

    @Test fun lookAsThemeLight() = captureLook(ButtonLook.AsTheme, "light")

    @Test fun lookLineDark() = captureLook(ButtonLook.Line, "dark")

    @Test fun lookLineLight() = captureLook(ButtonLook.Line, "light")

    @Test fun lookDotDark() = captureLook(ButtonLook.Dot, "dark")

    @Test fun lookDotLight() = captureLook(ButtonLook.Dot, "light")

    @Test fun lookArrowDark() = captureLook(ButtonLook.Arrow, "dark")

    @Test fun lookArrowLight() = captureLook(ButtonLook.Arrow, "light")

    @Test fun lookRingDark() = captureLook(ButtonLook.Ring, "dark")

    @Test fun lookRingLight() = captureLook(ButtonLook.Ring, "light")

    @Test fun lookNameDark() = captureLook(ButtonLook.Name, "dark")

    @Test fun lookNameLight() = captureLook(ButtonLook.Name, "light")

    @Test fun lookIconDark() = captureLook(ButtonLook.Icon, "dark")

    @Test fun lookIconLight() = captureLook(ButtonLook.Icon, "light")

    @Test fun lookInvisibleDark() = captureLook(ButtonLook.Invisible, "dark")

    @Test fun lookInvisibleLight() = captureLook(ButtonLook.Invisible, "light")

    @Test fun reticulaDark() = captureEveryPlace("reticula", ButtonLook.AsTheme, Reticula, "dark")

    @Test fun reticulaLight() = captureEveryPlace("reticula", ButtonLook.AsTheme, Reticula, "light")

    @Test fun persianaDark() = captureEveryPlace("persiana", ButtonLook.AsTheme, Persiana, "dark")

    @Test fun persianaLight() = captureEveryPlace("persiana", ButtonLook.AsTheme, Persiana, "light")

    private fun capture(style: NavigationStyle, side: ButtonSide, theme: String) {
        show(twoApps.copy(side = side), style, darkTheme = theme == "dark")
        val (navigation, end) = style.name.lowercase() to side.name.lowercase()
        compose.captureScreen("shortcut_button_${navigation}_${end}_$theme")
    }

    @Test
    fun pagesRightDark() = capture(NavigationStyle.Pages, ButtonSide.Right, "dark")

    @Test
    fun pagesRightLight() = capture(NavigationStyle.Pages, ButtonSide.Right, "light")

    @Test
    fun pagesLeftDark() = capture(NavigationStyle.Pages, ButtonSide.Left, "dark")

    @Test
    fun pagesLeftLight() = capture(NavigationStyle.Pages, ButtonSide.Left, "light")

    @Test
    fun tabsRightDark() = capture(NavigationStyle.Tabs, ButtonSide.Right, "dark")

    @Test
    fun tabsRightLight() = capture(NavigationStyle.Tabs, ButtonSide.Right, "light")

    @Test
    fun tabsLeftDark() = capture(NavigationStyle.Tabs, ButtonSide.Left, "dark")

    @Test
    fun tabsLeftLight() = capture(NavigationStyle.Tabs, ButtonSide.Left, "light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun eightTabsInLargeTextDark() {
        show(style = NavigationStyle.Tabs, pages = 8)
        compose.captureScreen("shortcut_button_large_text_pt_dark")
    }
}

package dev.migpbor.breu.modules.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutEditor
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

/** The slot in the whole launcher, on top of the real source and a fake of the system's widget service. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [FakeWidgetHost::class])
class WidgetModuleTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val manager = shadowOf(AppWidgetManager.getInstance(app))

    /** Before the activity starts, since it reads the layout at once. */
    @get:Rule(order = 0)
    val widgets =
        object : ExternalResource() {
            override fun before() {
                // Robolectric does not reset it between tests.
                FakeWidgetHost.reset()
                installWidget("com.mail", "Mail", "Inbox", Color.RED)
                installWidget("com.weather", "Weather", "Forecast", Color.BLUE, configurable = true)
                File(app.filesDir, "layout.json").writeText(layout(ThemeStyle.Dark).toJson())
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    /** Without the alphabet index, so that a slot of full width has the whole width of the page. */
    private fun layout(theme: ThemeStyle) = Layout(
        index = IndexEdge.Off,
        theme = theme,
        pages = listOf(
            Page("1", modules = listOf(ModuleInstance("a", "widget"), ModuleInstance("b", "widget"))),
            Page("2", modules = listOf(ModuleInstance("c", "app_list")))
        )
    )

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    private fun savedWidget(instance: String) =
        savedLayout().instances.first { it.id == instance }.settings[WidgetSetup.widgetId]?.toInt()

    private fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun lines() = compose.onAllNodesWithText(LINE).fetchSemanticsNodes().size

    private fun waitForLines(count: Int) = waitUntil("$count slots without a widget") { lines() == count }

    /** Opens the list from the first free slot and picks [label] in it. */
    private fun pick(label: String) {
        compose.onAllNodesWithText(LINE)[0].performClick()
        waitUntil("$label is in the list") {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun answer(screen: String, accepted: Boolean) {
        val request = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(screen, request.intent.action)
        val result = if (accepted) Activity.RESULT_OK else Activity.RESULT_CANCELED
        compose.runOnUiThread { shadowOf(compose.activity).callOnActivityResult(request.requestCode, result, null) }
        compose.waitForIdle()
    }

    private fun addBoth() {
        waitForLines(2)
        manager.setAllowedToBindAppWidgets(true)
        pick("Inbox")
        waitForLines(1)
        pick("Forecast")
        answer(CONFIGURE, accepted = true)
        waitForLines(0)
        shadowOf(app).clearNextStartedActivities()
    }

    private fun View.texts(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }

    /** What can be seen, from top to bottom, because a view that was added later comes last in its parent. */
    private fun shown() = compose.activity.window.decorView.texts().filter { it.isShown }.sortedBy(::top)

    private fun shownTexts() = shown().map { it.text.toString() }

    private fun tap(text: String) {
        val view = shown().first { it.text.toString() == text }
        val place = IntArray(2).also(view::getLocationInWindow)
        compose.onRoot().performTouchInput { click(Offset(place[0] + view.width / 2f, place[1] + view.height / 2f)) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun remove(instance: String) {
        runWithMainThread {
            LayoutEditor(app.layoutStore, app.modules).update { layout ->
                layout.copy(
                    pages = layout.pages.map { page ->
                        page.copy(
                            modules = page.modules.filter {
                                it.id !=
                                    instance
                            }
                        )
                    }
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun twoSlotsShowTwoWidgetsThatReactToATapAndSurviveARestart() {
        addBoth()
        assertEquals(listOf("Inbox", "Forecast"), shownTexts())
        compose.activityRule.scenario.recreate()
        waitUntil("Both are back") { shownTexts() == listOf("Inbox", "Forecast") }
        assertEquals(setOf(savedWidget("a"), savedWidget("b")), FakeWidgetHost.ids.toSet<Int?>())

        for (text in listOf("Forecast", "Inbox")) {
            tap(text)
            assertEquals(text, shadowOf(app).nextStartedActivity.action)
        }
    }

    @Test
    fun removingOneSlotFreesItsWidgetAndLeavesTheOther() {
        addBoth()
        remove("a")
        waitUntil("Only one is left") { shownTexts() == listOf("Forecast") }
        assertEquals(setOf(savedWidget("b")), FakeWidgetHost.ids.toSet<Int?>())
        assertTrue(FakeWidgetHost.listening)
        tap("Forecast")
        assertEquals("Forecast", shadowOf(app).nextStartedActivity.action)
    }

    /** Some widgets, such as Google's digital clock, draw nothing before they know it. */
    @Test
    fun theWidgetIsToldItsSize() {
        addBoth()
        val options = AppWidgetManager.getInstance(app).getAppWidgetOptions(checkNotNull(savedWidget("a")))
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        // The slot, less the margin that Android keeps around a widget.
        assertTrue("$width x $height", width in 250..276 && height in dp(DEFAULT) - MARGIN..dp(DEFAULT))
    }

    private fun change(instance: String, change: (ModuleSettings) -> ModuleSettings) {
        runWithMainThread { app.layoutStore.update { it.configuring(instance, change) } }
        compose.waitForIdle()
    }

    private fun resize(instance: String, rows: Int) = resize(instance, ModuleSize(rows))

    private fun resize(instance: String, size: ModuleSize) {
        runWithMainThread {
            app.layoutStore.update { layout ->
                layout.copy(
                    pages = layout.pages.map { page ->
                        page.copy(
                            modules = page.modules.map {
                                if (it.id == instance) it.copy(size = size) else it
                            }
                        )
                    }
                )
            }
        }
        compose.waitForIdle()
    }

    private fun sizeOf(instance: String) = savedLayout().instances.first { it.id == instance }.size

    private fun setColor(instance: String, color: Boolean = true) = change(instance) {
        it.with(WidgetModule.color, color)
    }

    private fun heightOf(text: String) = shown().first { it.text.toString() == text }.height

    private fun toldHeight(instance: String) = AppWidgetManager.getInstance(app)
        .getAppWidgetOptions(checkNotNull(savedWidget(instance)))
        .getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

    @Test
    fun eachSizeReachesTheWidgetAndOnlyThatSlot() {
        addBoth()
        val other = heightOf("Forecast")
        val sizes = listOf(6, 9, 15).map { rows ->
            resize("a", rows)
            waitUntil("$rows rows are shown") { toldHeight("a") in dp(rows) - MARGIN..dp(rows) }
            assertEquals(other, heightOf("Forecast"))
            heightOf("Inbox")
        }
        assertEquals(sizes.sorted().distinct(), sizes)
        assertTrue(toldHeight("b") in dp(DEFAULT) - MARGIN..dp(DEFAULT))
    }

    private fun openResize() {
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.9f)) }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Resize modules").performClick()
        waitUntil("Both widgets are drawn") { shownTexts() == listOf("Inbox", "Forecast") }
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Some rows further, in a page that is drawn smaller than it is. */
    @Test
    fun theWidgetIsToldItsNewSizeOnlyAfterTheDrag() {
        addBoth()
        openResize()
        val before = toldHeight("a")
        assertTrue("The page is drawn at its real size", before in dp(DEFAULT) - MARGIN..dp(DEFAULT))
        compose.onNodeWithTag("resize handle").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, 10f * density)) }
        }
        compose.onNodeWithText("$DEFAULT of 30 rows, full width").assertDoesNotExist()
        assertEquals("Not during the drag", before, toldHeight("a"))
        compose.onNodeWithTag("resize handle").performTouchInput { up() }
        waitUntil("The size is saved") { checkNotNull(sizeOf("a")).rows > DEFAULT }
        val rows = checkNotNull(sizeOf("a")).rows
        waitUntil("The widget knows") { toldHeight("a") in dp(rows) - MARGIN..dp(rows) }
        val inPreview = toldHeight("a")
        assertNull("The touch did not reach the widget", shadowOf(app).nextStartedActivity)

        repeat(2) { pressBack() }
        waitUntil("The page is back") { shownTexts() == listOf("Inbox", "Forecast") }
        assertTrue("$inPreview, then ${toldHeight("a")}", toldHeight("a") - inPreview in 0..1)
        compose.activityRule.scenario.recreate()
        waitUntil("Both are back") { shownTexts() == listOf("Inbox", "Forecast") }
        assertEquals(ModuleSize(rows), sizeOf("a"))
    }

    private fun declare(instance: String, change: AppWidgetProviderInfo.() -> Unit) =
        AppWidgetManager.getInstance(app).getAppWidgetInfo(checkNotNull(savedWidget(instance))).change()

    private fun px(dp: Int) = (dp * app.resources.displayMetrics.density).toInt()

    /** The slot grows, but the widget only up to what its app declares. */
    @Test
    fun aWidgetNeverGetsLargerThanItsAppAllows() {
        addBoth()
        declare("a") {
            resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
            minWidth = px(100)
            minHeight = px(100)
            maxResizeHeight = px(200)
        }
        resize("a", LARGE)
        waitUntil("It stops at 200") { heightOf("Inbox") in px(200 - MARGIN)..px(200 + MARGIN) }
        assertTrue("It has no limit in width", shown().first().width >= px(276 - MARGIN))

        // It cannot be resized at all, so it keeps the size it declares.
        declare("a") { resizeMode = AppWidgetProviderInfo.RESIZE_NONE }
        resize("a", 12)
        waitUntil("It stays at 100") { heightOf("Inbox") in px(100 - MARGIN)..px(100 + MARGIN) }
        assertTrue(shown().first().width in px(100 - MARGIN)..px(100 + MARGIN))
    }

    @Test
    fun aSlotCannotGetSmallerThanItsWidgetAllows() {
        addBoth()
        declare("a") {
            resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
            minWidth = px(300)
            minHeight = px(200)
            minResizeWidth = px(200)
            minResizeHeight = px(190)
        }
        openResize()
        // Nine rows are about 208 dp, eight are 183 and six are 134.
        compose.onNodeWithText("Smaller").assertIsNotEnabled()
        compose.onNodeWithText("Use half width").assertIsNotEnabled()
        declare("a") { minResizeHeight = px(100) }
        pressBack()
        compose.onNodeWithText("Resize modules").performClick()
        compose.onNodeWithText("Smaller").assertIsEnabled()
    }

    private fun captureResize(theme: ThemeStyle) {
        addBoth()
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme) } }
        openResize()
        compose.captureScreen("widget_resize_${theme.name.lowercase()}")
        assertGrayscale()
    }

    @Test
    fun resizeDark() = captureResize(ThemeStyle.Dark)

    @Test
    fun resizeLight() = captureResize(ThemeStyle.Light)

    /** The screen less the dots, in thirty rows with a gap of 16 between them. */
    private fun dp(rows: Int) = ((780 - 48 + 16) / 30f * rows - 16).roundToInt()

    @Test
    fun theSettingsSurviveARestartAndBelongToOneSlot() {
        addBoth()
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
        compose.chooseInMenu("Edit page")
        compose.onAllNodesWithText("Widget")[0].performClick()
        compose.onNodeWithText("Show in color").assertIsOff()
        compose.onNodeWithText("Live widgets can use more battery.").assertIsDisplayed()
        compose.onAllNodesWithText("Can use more battery.").assertCountEquals(1)

        compose.onNodeWithText("Show in color").performClick()
        waitUntil("It is saved") { settingsOf("a")[WidgetModule.color] }
        resize("a", LARGE)
        assertFalse(settingsOf("b")[WidgetModule.color])
        assertEquals(ModuleSize(DEFAULT), sizeOf("b"))

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.activityRule.scenario.recreate()
        waitUntil("Both are back") { shownTexts() == listOf("Inbox", "Forecast") }
        assertTrue(heightOf("Inbox") > heightOf("Forecast"))
        assertTrue("The first slot has color", coloredPixels(Color::red) > 0)
        assertEquals("The second slot has no color", 0, coloredPixels(Color::blue))
    }

    private fun settingsOf(instance: String) = savedLayout().instances.first { it.id == instance }.settings

    /** Without the grayscale layer, nothing but the slot keeps a widget inside its space. */
    @Test
    fun aWidgetTallerThanItsSlotCoversNothing() {
        FakeWidgetHost.content.getValue("com.mail")
            .setFloat(android.R.id.text1, "setScaleY", 3f)
        waitForLines(2)
        manager.setAllowedToBindAppWidgets(true)
        pick("Inbox")
        waitForLines(1)
        setColor("a")
        val density = app.resources.displayMetrics.density
        val image = compose.screenImage()
        val red = (0 until image.height).filter { Color.red(image.getPixel(image.width - 60, it)) > 200 }
        assertTrue("Red rows: ${red.size}", red.size in 1..((dp(DEFAULT) + 1) * density).toInt())
    }

    private fun assertNothingLeft() {
        waitForLines(2)
        waitUntil("No widget is reserved") { FakeWidgetHost.ids.isEmpty() }
        assertEquals(layout(ThemeStyle.Dark).fitted(app.modules), savedLayout())
    }

    @Test
    fun everyWayOutOfTheSetupFreesTheWidget() {
        waitForLines(2)
        compose.onAllNodesWithText(LINE)[0].performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertNothingLeft()

        pick("Forecast")
        assertEquals(1, FakeWidgetHost.ids.size)
        answer(AppWidgetManager.ACTION_APPWIDGET_BIND, accepted = false)
        assertNothingLeft()

        pick("Forecast")
        answer(AppWidgetManager.ACTION_APPWIDGET_BIND, accepted = true)
        answer(CONFIGURE, accepted = false)
        assertNothingLeft()
    }

    @Test
    fun aWidgetWhoseAppIsGoneLeavesOneLineAndTheRestOfThePage() {
        addBoth()
        val gone = checkNotNull(savedWidget("a"))
        compose.runOnUiThread { removeWidgetApp(gone) }
        waitUntil("The line is there") { shownTexts() == listOf("Forecast") }
        compose.onNodeWithText(GONE).assertIsDisplayed()
        tap("Forecast")
        assertEquals("Forecast", shadowOf(app).nextStartedActivity.action)

        // Also when the app went away while Breu was not listening.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.runOnUiThread { removeWidgetApp(checkNotNull(savedWidget("b"))) }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil("Both are gone") { compose.onAllNodesWithText(GONE).fetchSemanticsNodes().size == 2 }
    }

    @Test
    fun theLineOfAGoneWidgetReplacesItInPlace() {
        addBoth()
        resize("a", LARGE)
        val gone = checkNotNull(savedWidget("a"))
        compose.runOnUiThread { removeWidgetApp(gone) }
        waitUntil("The line is there") { shownTexts() == listOf("Forecast") }
        installWidget("com.notes", "Notes", "Shopping", Color.GREEN)
        replaceWith("Shopping") { compose.onNodeWithText(GONE).performClick() }
        assertReplaced(gone, "Shopping")
    }

    @Test
    fun replacingAWorkingWidgetKeepsThePlaceAndSettingsAndFreesTheOldOne() {
        addBoth()
        resize("a", LARGE)
        val old = checkNotNull(savedWidget("a"))
        installWidget("com.notes", "Notes", "Shopping", Color.GREEN)
        openSettingsOf(0)

        // Going back keeps the old widget.
        compose.onNodeWithText("Choose widget").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(old, savedWidget("a"))
        assertTrue(old in FakeWidgetHost.ids)

        replaceWith("Shopping") { compose.onNodeWithText("Choose widget").performClick() }
        repeat(2) {
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        assertReplaced(old, "Shopping")
    }

    private fun openSettingsOf(slot: Int) {
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.9f)) }
        compose.chooseInMenu("Edit page")
        compose.onAllNodesWithText("Widget")[slot].performClick()
        compose.waitForIdle()
    }

    private fun replaceWith(label: String, start: () -> Unit) {
        start()
        waitUntil("$label is in the list") { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun assertReplaced(old: Int, text: String) {
        waitUntil("$text is in the same place") { shownTexts() == listOf(text, "Forecast") }
        assertTrue(savedWidget("a") != old)
        assertEquals(ModuleSize(LARGE), sizeOf("a"))
        waitUntil("Only the two on the page are reserved") {
            FakeWidgetHost.ids.toSet<Int?>() == setOf(savedWidget("a"), savedWidget("b"))
        }
    }

    private fun centerOf(view: View): Offset {
        val place = IntArray(2).also(view::getLocationInWindow)
        return Offset(place[0] + view.width / 2f, place[1] + view.height / 2f)
    }

    private fun centerOf(text: String) = centerOf(shown().first { it.text.toString() == text })

    private fun isEditing() =
        compose.onAllNodesWithContentDescription("Edit: ", substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aLongPressOnAWidgetOpensTheMenuAndIsNoTap() {
        addBoth()
        val center = centerOf("Inbox")
        compose.onRoot().performTouchInput { longClick(center) }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
        assertFalse(isEditing())
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun theSettingsOpenFromAWidgetAndSoDoItsOwn() {
        addBoth()
        val center = centerOf("Forecast")
        compose.onRoot().performTouchInput { longClick(center) }
        compose.chooseInMenu("Breu settings")
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        pressBack()
        waitUntil("The page is back") { shownTexts() == listOf("Inbox", "Forecast") }

        compose.onRoot().performTouchInput { longClick(center) }
        compose.chooseInMenu("Settings of this module")
        compose.onNodeWithText("Show in color").performClick()
        waitUntil("It is saved") { settingsOf("b")[WidgetModule.color] }
        assertFalse(settingsOf("a")[WidgetModule.color])
        pressBack()
        waitUntil("The page is back") { shownTexts() == listOf("Inbox", "Forecast") }
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aLongPressOnAWidgetThatThenMovesKeepsThePage() {
        addBoth()
        val center = centerOf("Inbox")
        compose.onRoot().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            move()
            repeat(10) { moveBy(Offset(-30f, 0f)) }
            up()
        }
        assertTrue(compose.isMenuOpen())
        assertEquals(listOf("Inbox", "Forecast"), shownTexts())
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aSidewaysSwipeOverAWidgetChangesPageAndIsNoTap() {
        addBoth()
        val center = centerOf("Inbox")
        compose.onRoot().performTouchInput { swipe(center, center.copy(x = left)) }
        waitUntil("The page is left") { shownTexts().isEmpty() }
        assertFalse(isEditing())
        assertNull(shadowOf(app).nextStartedActivity)
    }

    /** Puts a list of 50 lines in the first slot and the clickable widget in the second, on a full page. */
    private fun addList(): ListView {
        FakeWidgetHost.content["com.mail"] = RemoteViews(app.packageName, android.R.layout.list_content)
        addBoth()
        resize("a", LARGE)
        resize("b", LARGE)
        val list = compose.activity.window.decorView.find<ListView>()
        compose.runOnUiThread {
            list.adapter = ArrayAdapter(app, android.R.layout.simple_list_item_1, List(50) { "Line $it" })
        }
        waitUntil("The list has lines") { list.childCount > 1 }
        return list
    }

    private inline fun <reified T : View> View.find(): T = all().filterIsInstance<T>().first()

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun top(view: View) = IntArray(2).also(view::getLocationInWindow)[1]

    @Test
    fun aListInAWidgetScrollsByItselfAndStillLeavesTheOtherGesturesToThePage() {
        val list = addList()
        val top = top(list)
        val center = centerOf(list)
        compose.onRoot().performTouchInput { swipeUp(startY = center.y, endY = center.y - 200) }
        compose.waitForIdle()
        assertTrue("The list scrolled", list.firstVisiblePosition > 0 || list.getChildAt(0).top < 0)
        assertEquals("The page did not", top, top(list))

        compose.onRoot().performTouchInput { swipe(center, center.copy(x = left)) }
        waitUntil("The page is left") { shownTexts().isEmpty() }
        compose.onRoot().performTouchInput { swipeRight() }
        waitUntil("The page is back") { "Forecast" in shownTexts() }
        val back = centerOf(compose.activity.window.decorView.find<ListView>())
        compose.onRoot().performTouchInput { longClick(back) }
        waitUntil("The menu is open") { compose.isMenuOpen() }
    }

    @Test
    fun thePageStaysInPlaceOverAWidgetThatDoesNotScroll() {
        val list = addList()
        val top = top(list)
        val start = centerOf("Forecast")
        compose.onRoot().performTouchInput { swipeDown(startY = start.y, endY = start.y + 200) }
        compose.waitForIdle()
        assertEquals("The page moved", top, top(list))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    private fun searchIsOpen() =
        compose.onAllNodesWithContentDescription("Search apps").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aSwipeUpOpensTheSearchOnlyOverAWidgetThatDoesNotScroll() {
        val list = addList()
        val onList = centerOf(list)
        compose.runOnUiThread { list.setSelection(49) }
        waitUntil("The list is at its end") { !list.canScrollVertically(1) }
        compose.onRoot().performTouchInput { swipeUp(startY = onList.y, endY = onList.y - 200) }
        compose.waitForIdle()
        assertFalse("The end of the list belongs to the widget", searchIsOpen())

        val start = centerOf("Forecast")
        compose.onRoot().performTouchInput { swipeUp(startY = start.y, endY = start.y - 200) }
        waitUntil("The search is open") { searchIsOpen() }
        assertNull(shadowOf(app).nextStartedActivity)
    }

    /** Some views ask for the whole gesture as soon as they are touched. */
    @Test
    fun aWidgetCannotKeepASidewaysSwipe() {
        addBoth()
        val inbox = shown().first { it.text.toString() == "Inbox" }
        val center = centerOf(inbox)
        compose.onRoot().performTouchInput { down(center) }
        compose.runOnUiThread { inbox.parent.requestDisallowInterceptTouchEvent(true) }
        compose.onRoot().performTouchInput {
            repeat(10) { moveBy(Offset(-30f, 0f)) }
            up()
        }
        waitUntil("The page is left") { shownTexts().isEmpty() }
    }

    @Test
    fun permissionThenConfigurationSavesTheWidget() {
        waitForLines(2)
        pick("Forecast")
        answer(AppWidgetManager.ACTION_APPWIDGET_BIND, accepted = true)
        answer(CONFIGURE, accepted = true)
        waitUntil("The widget is on the page") { shownTexts() == listOf("Forecast") }
        assertEquals(setOf(savedWidget("a")), FakeWidgetHost.ids.toSet<Int?>())
    }

    @Test
    fun listensOnlyWhileTheLauncherIsOnScreen() {
        addBoth()
        assertTrue(FakeWidgetHost.listening)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertFalse(FakeWidgetHost.listening)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil("It listens again") { FakeWidgetHost.listening }
        assertEquals(listOf("Inbox", "Forecast"), shownTexts())
    }

    /** The page stays ready, so that it is back at once, but its widgets rest: what is sent to them waits. */
    @Test
    fun listensOnlyWhileItsPageIsOpenAndDrawsWhatCameWhenItIsBack() {
        addBoth()
        val clears = FakeWidgetHost.clears
        compose.onRoot().performTouchInput { swipeLeft(startX = right * 0.9f, endX = left) }
        waitUntil("The page is left") { shownTexts().isEmpty() }
        assertFalse(FakeWidgetHost.listening)
        assertEquals("The views stay for the way back", clears, FakeWidgetHost.clears)
        val view = FakeWidgetHost.views.getValue(checkNotNull(savedWidget("a")))
        fun mail() = view.texts().map { it.text.toString() }
        val news = RemoteViews(app.packageName, android.R.layout.simple_list_item_1)
        news.setTextViewText(android.R.id.text1, "One new message")
        compose.runOnUiThread { view.updateAppWidget(news) }
        assertEquals(listOf("Inbox"), mail())

        compose.onRoot().performTouchInput { swipeRight() }
        waitUntil("Both are back") { shownTexts() == listOf("One new message", "Forecast") }
        assertTrue(FakeWidgetHost.listening)
    }

    /** Edit mode can show the same widgets, and the system updates only the last view of each. */
    @Test
    fun editModeLetsTheViewsGo() {
        addBoth()
        val clears = FakeWidgetHost.clears
        compose.onRoot().performTouchInput { longClick(bottomCenter - Offset(0f, 60f)) }
        compose.chooseInMenu("Edit page")
        waitUntil("The views are gone") { FakeWidgetHost.clears == clears + 1 }
        assertFalse(FakeWidgetHost.listening)
    }

    /** As after Android stopped Breu in the middle of a setup: a new process does not know what the old one reserved. */
    @Test
    fun aNewStartFreesOnlyWhatNoSlotUses() {
        addBoth()
        val used = FakeWidgetHost.ids.toSet()
        FakeWidgetHost.ids += 99
        val module = WidgetModule(WidgetSource(app, UiTestSources.dispatcher))
        val inUse = savedLayout().instances.filter { it.moduleId == "widget" }.map { it.settings }
        compose.runOnUiThread { runBlocking { module.freeLeftovers(inUse) } }
        assertEquals(used, FakeWidgetHost.ids.toSet())
    }

    /** The answer of a setup may still be on its way to the file. */
    @Test
    fun whatThisProcessReservedIsNeverALeftover() {
        val source = WidgetSource(app, UiTestSources.dispatcher)
        compose.runOnUiThread {
            source.reserve()
            runBlocking { source.freeAllExcept(emptySet()) }
        }
        assertEquals(1, FakeWidgetHost.ids.size)
    }

    private fun capture(theme: ThemeStyle) {
        waitForLines(2)
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme) } }
        val name = theme.name.lowercase()
        compose.captureScreen("widget_empty_$name")
        compose.onAllNodesWithText(LINE)[0].performClick()
        waitUntil("The list is read") { compose.onAllNodesWithText("Inbox").fetchSemanticsNodes().isNotEmpty() }
        compose.captureScreen("widget_list_$name")
        compose.onNodeWithText("Cancel").performClick()
        addBoth()
        compose.captureScreen("widget_$name")
        assertGrayscale()
    }

    private fun pixels(): IntArray {
        val image = compose.screenImage()
        return IntArray(image.width * image.height).also {
            image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
        }
    }

    private fun assertGrayscale() {
        val colored = pixels().filter {
            val channels = listOf(Color.red(it), Color.green(it), Color.blue(it))
            channels.max() - channels.min() > 2
        }
        assertEquals("Pixels with color", 0, colored.size)
    }

    /** How many pixels have nothing but [channel]. */
    private fun coloredPixels(channel: (Int) -> Int) = pixels().count {
        channel(it) > 200 && Color.red(it) + Color.green(it) + Color.blue(it) < channel(it) + 20
    }

    private fun captureSettings(theme: ThemeStyle) {
        addBoth()
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme) } }
        val name = theme.name.lowercase()
        resize("a", 2)
        resize("b", LARGE)
        compose.captureScreen("widget_heights_$name")
        setColor("a")
        setColor("b")
        assertTrue(coloredPixels(Color::red) > 0 && coloredPixels(Color::blue) > 0)
        compose.captureScreen("widget_color_$name")
        setColor("a", color = false)
        setColor("b", color = false)
        assertGrayscale()

        setColor("b")
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
        compose.chooseInMenu("Edit page")
        compose.onAllNodesWithText("Widget")[1].performClick()
        compose.captureScreen("widget_settings_$name")
    }

    @Test
    fun settingsDark() = captureSettings(ThemeStyle.Dark)

    @Test
    fun settingsLight() = captureSettings(ThemeStyle.Light)

    @Test
    fun dark() = capture(ThemeStyle.Dark)

    @Test
    fun light() = capture(ThemeStyle.Light)

    /** The widget fills its slot at every size, down to the minimum, which has half of the width. */
    private fun captureSizes(theme: ThemeStyle) {
        addBoth()
        remove("b")
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme) } }
        val sizes = checkNotNull(app.modules.find("widget")).sizes
        assertEquals(ModuleSize(6, ModuleWidth.Half), sizes.minimum)
        for ((name, size) in listOf(
            "minimum" to sizes.minimum,
            "default" to sizes.default,
            "large" to ModuleSize(18)
        )) {
            resize("a", size)
            assertEquals(size, sizeOf("a"))
            val slot = shown().single { it.text.toString() == "Inbox" }.parent as View
            val width = if (size.width == ModuleWidth.Half) (276 - 16) / 2 else 276
            assertEquals("The width at the $name size", px(width), slot.width)
            assertEquals("The height at the $name size", px(dp(size.rows)).toFloat(), slot.height.toFloat(), 2f)
            compose.captureScreen("size_widget_${name}_${theme.name.lowercase()}")
        }
    }

    @Test
    fun sizesDark() = captureSizes(ThemeStyle.Dark)

    @Test
    fun sizesLight() = captureSizes(ThemeStyle.Light)

    private fun captureUnavailable(theme: ThemeStyle) {
        waitForLines(2)
        // The system does not know this number, as after the widget's app was uninstalled.
        val gone = layout(theme).let { layout ->
            layout.copy(
                pages = layout.pages.map { page ->
                    page.copy(
                        modules = page.modules.map {
                            if (it.id ==
                                "a"
                            ) {
                                it.copy(settings = it.settings.with(WidgetSetup.widgetId, "7"))
                            } else {
                                it
                            }
                        }
                    )
                }
            )
        }
        runWithMainThread { app.layoutStore.update { gone } }
        waitForLines(1)
        compose.onNodeWithText(GONE).assertIsDisplayed()
        compose.captureScreen("widget_error_${theme.name.lowercase()}")
    }

    @Test
    fun unavailableDark() = captureUnavailable(ThemeStyle.Dark)

    @Test
    fun unavailableLight() = captureUnavailable(ThemeStyle.Light)

    /** The system fails to show the widget, which is not the fault of the user, but another one may work. */
    private fun showUnreadable(theme: ThemeStyle) {
        waitForLines(2)
        manager.setAllowedToBindAppWidgets(true)
        pick("Inbox")
        waitForLines(1)
        FakeWidgetHost.failing = true
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme) } }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil("The line is there") { compose.onAllNodesWithText(FAILED).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun theLineOfAWidgetThatFailedLeadsToAnotherOne() {
        showUnreadable(ThemeStyle.Dark)
        val failed = checkNotNull(savedWidget("a"))
        FakeWidgetHost.failing = false
        compose.onNodeWithText(FAILED).performClick()
        waitUntil("The list is there") { compose.onAllNodesWithText("Forecast").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Inbox").performClick()
        waitUntil("Another one is saved") { savedWidget("a") != failed }
    }

    private fun captureUnreadable(theme: ThemeStyle) {
        showUnreadable(theme)
        compose.captureScreen("widget_unreadable_${theme.name.lowercase()}")
    }

    @Test
    fun unreadableDark() = captureUnreadable(ThemeStyle.Dark)

    @Test
    fun unreadableLight() = captureUnreadable(ThemeStyle.Light)

    private companion object {
        /** What Android keeps free above and below a widget, together. */
        const val MARGIN = 20

        /** Rows of a slot. */
        const val DEFAULT = 9
        const val LARGE = 15
        const val GONE = "Widget unavailable. Tap to choose another."
        const val FAILED = "The widget could not be shown. Tap to choose another."
        const val LINE = "Tap to choose a widget."
        const val CONFIGURE = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
    }
}

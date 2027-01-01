package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher.Companion.expectValue
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.ButtonStyle
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.Toggle
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class SlotsTest {
    @get:Rule
    val compose = createComposeRule()

    /** Writes what it was asked to draw, so that a test sees that the theme chose it. */
    private object Written :
        ProgressVariant,
        CheckboxVariant,
        DividerVariant,
        PageIndicatorVariant,
        ModuleFrameVariant,
        PageBackgroundVariant,
        PageArrangementVariant,
        AppMarkerVariant,
        NumbersVariant,
        CoverVariant,
        LettersVariant,
        FilterVariant,
        ShortcutButtonVariant,
        CalendarDayVariant {
        override val id = "written"

        @Composable
        override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) =
            Text("progress $fraction $finished $size", modifier)

        @Composable
        override fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier) =
            Text("checkbox $checked $kind", modifier)

        @Composable
        override fun Divider(modifier: Modifier) = Text("divider", modifier)

        @Composable
        override fun Row(count: Int, current: Int, size: PageIndicatorSize, atLeft: Boolean, modifier: Modifier) =
            Text("pages $current of $count $size", modifier)

        @Composable
        override fun Tab(current: Boolean, modifier: Modifier) = Text("tab $current", modifier)

        @Composable
        override fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit) = Column {
            Text("frame")
            content()
        }

        @Composable
        override fun Background(marks: PageMarks, content: @Composable () -> Unit) = Column {
            Text("background")
            content()
        }

        override fun open(modules: List<ArrangedModule>, opened: String?) = emptySet<String>()

        @Composable
        override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) = Text("marker", modifier)

        @Composable
        override fun Time(time: String, dayPeriod: IntRange, modifier: Modifier, position: ContentPosition) =
            Text("time $time", modifier)

        @Composable
        override fun Number(text: String, modifier: Modifier) = Text("number $text", modifier)

        @Composable
        override fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier) = Text("cover", modifier)

        @Composable
        override fun CoverInList(
            cover: Bitmap?,
            title: String?,
            colorPolicy: ColorPolicy,
            work: CoverWork,
            modifier: Modifier
        ) = Text("listed", modifier)

        @Composable
        override fun InFocus(letter: String, besideLeftEdge: Boolean, modifier: Modifier) =
            Text("letter $letter", modifier)

        @Composable
        override fun AtTheEdge(
            place: LettersPlace,
            openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
            modifier: Modifier,
            chosen: Modifier
        ) = Text("edge ${place.chosen}", modifier.then(chosen))

        override val gap: Dp
            @Composable get() = 0.dp

        @Composable
        override fun Filter(label: String, chosen: Boolean) = Text(label)

        override val size = DpSize(24.dp, 24.dp)

        @Composable
        override fun Button(tap: Color, swipeUp: Color, scale: Float, swiped: () -> Float, modifier: Modifier) =
            Text("button", modifier)

        @Composable
        override fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier) =
            Text("day", modifier)

        @Composable
        override fun WeekCell(
            day: CalendarDay,
            letter: String,
            width: Dp,
            marks: @Composable () -> List<Color>,
            modifier: Modifier
        ) = Text("day of a week", modifier)
    }

    private object Sample : BreuModule {
        override val id = "sample"
        override val name = R.string.clock
        override val description = R.string.clock
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6), default = ModuleSize(9))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.Line("sample summary")

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Text("sample", modifier)
    }

    private val registry =
        SlotRegistry(
            progress = BuiltInSlots.progress + Written,
            checkbox = BuiltInSlots.checkbox + Written,
            divider = BuiltInSlots.divider + Written,
            pageIndicator = BuiltInSlots.pageIndicator + Written,
            moduleFrame = BuiltInSlots.moduleFrame + Written,
            pageBackground = BuiltInSlots.pageBackground + Written,
            pageArrangement = BuiltInSlots.pageArrangement + Written,
            appMarker = BuiltInSlots.appMarker + Written,
            numbers = BuiltInSlots.numbers + Written,
            cover = BuiltInSlots.cover + Written,
            letters = BuiltInSlots.letters + Written,
            filter = BuiltInSlots.filter + Written,
            shortcutButton = BuiltInSlots.shortcutButton + Written,
            calendarDay = BuiltInSlots.calendarDay + Written
        )

    private val written =
        DefaultTheme.copy(
            id = "written",
            slots = Written.id.let { SlotIds(it, it, it, it, it, it, it, it, it, it, it, it, it, it) }
        )

    /** Each slot of [this] with another id. */
    private fun SlotIds.eachWith(id: String) = listOf(
        copy(progress = id),
        copy(checkbox = id),
        copy(divider = id),
        copy(pageIndicator = id),
        copy(moduleFrame = id),
        copy(pageBackground = id),
        copy(pageArrangement = id),
        copy(appMarker = id),
        copy(numbers = id),
        copy(cover = id),
        copy(letters = id),
        copy(filter = id),
        copy(shortcutButton = id),
        copy(calendarDay = id)
    )

    private fun show(
        darkTheme: Boolean = true,
        theme: Theme = DefaultTheme,
        registry: SlotRegistry = this.registry,
        content: @Composable ColumnScope.() -> Unit
    ) = compose.setContent {
        BreuTheme(darkTheme = darkTheme, theme = theme, registry = registry) {
            BreuPageBackground(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(
                        BreuTheme.spacing.medium
                    ).pageContent(BreuTheme.spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
                    content = content
                )
            }
        }
    }

    @Test
    fun anUnknownVariantInAnySlotGivesTheDefaultTheme() {
        val named = DefaultTheme.copy(id = "named", spacing = DefaultTheme.spacing.copy(medium = 12.dp))
        assertEquals(named, named.orDefault())
        listOf("", "unknown", "Line").forEach { id ->
            named.slots.eachWith(id).forEach { slots ->
                val theme = named.copy(slots = slots)
                assertEquals("$slots", DefaultTheme, theme.orDefault())
                assertEquals("$slots, read from JSON", DataResult.Invalid, themeFromJson(theme.toJson()))
            }
        }
    }

    @Test
    fun aThemeWithoutASlotIsInvalid() {
        val json = DefaultTheme.copy(id = "named").toJson()
        val without = json.replace("\"divider\":\"line\",", "")
        assertEquals(json.length - "\"divider\":\"line\",".length, without.length)
        assertEquals(DataResult.Invalid, themeFromJson(without))
    }

    /** The progress of Fresta is drawn by its page background, so nothing would show it on another one. */
    @Test
    fun aProgressWithoutThePageBackgroundThatDrawsItGivesTheDefaultTheme() {
        val named = DefaultTheme.copy(id = "named")
        assertEquals(LinePageBackground.id, LineProgress.drawnByBackground)
        val apart = named.copy(slots = named.slots.copy(pageBackground = PlainPageBackground.id))
        assertEquals(DefaultTheme, apart.orDefault())
        assertEquals(DataResult.Invalid, themeFromJson(apart.toJson()))
        // A progress that draws itself works on both.
        listOf(PlainPageBackground, LinePageBackground).forEach { background ->
            val other = named.copy(slots = named.slots.copy(progress = Written.id, pageBackground = background.id))
            assertEquals(other, other.orDefault(registry))
        }
    }

    @Test
    fun aVariantCountsOnlyInItsOwnSlot() {
        assertNotNull(BuiltInSlots.find(DefaultTheme.slots))
        assertNull(BuiltInSlots.find(DefaultTheme.slots.copy(checkbox = DotsPageIndicator.id)))
    }

    @Test
    fun theVariantsOfASlotHaveDifferentIds() = with(BuiltInSlots) {
        listOf(
            progress,
            checkbox,
            divider,
            pageIndicator,
            moduleFrame,
            pageBackground,
            pageArrangement,
            appMarker,
            numbers,
            cover,
            letters,
            filter,
            shortcutButton,
            calendarDay
        ).forEach { variants ->
            assertEquals(variants.map { it.id }.distinct(), variants.map { it.id })
        }
    }

    @Test
    fun anUnknownVariantDrawsTheWholeDefaultTheme() {
        var spacing: Spacing? = null
        val unknown = written.copy(
            spacing = written.spacing.copy(medium = 12.dp),
            slots = written.slots.copy(divider = "unknown")
        )
        show(theme = unknown) {
            spacing = BreuTheme.spacing
            BreuModuleFrame { Text("module") }
        }
        compose.onNodeWithText("module").assertExists()
        // The frame that the theme names is registered, but nothing of the theme is mixed with the default one.
        compose.onNodeWithText("frame").assertDoesNotExist()
        assertEquals(DefaultTheme.spacing, spacing)
    }

    private val everyPart: @Composable ColumnScope.() -> Unit = {
        BreuProgress(0.47, finished = false, ProgressSize.Full, Modifier.testTag("started"))
        BreuProgress(0.8, finished = true, ProgressSize.Compact, Modifier.testTag("finished"))
        BreuCheckbox(checked = true, CheckboxKind.OnOff, Modifier.testTag("on"))
        BreuCheckbox(checked = false, CheckboxKind.OnOff, Modifier.testTag("off"))
        BreuCheckbox(checked = true, CheckboxKind.OneOfSeveral, Modifier.testTag("one"))
        BreuDivider(Modifier.testTag("divider"))
        BreuPageIndicator(3, current = 1, "Page 2 of 3", PageIndicatorSize.Page)
        BreuTabMark(current = true, Modifier.testTag("tab"))
        BreuAppMarker(Color.Red, Modifier.testTag("marker"))
        BreuTime("21:47", Modifier.heightIn(max = 48.dp))
        BreuNumber("47%", spoken = "47% read")
        BreuCover(null, Modifier.testTag("cover").size(24.dp))
        BreuCoverInList(null, title = null, { it() }, Modifier.testTag("listed").size(24.dp))
        Row {
            BreuFilter("Every", chosen = true, onChoose = {})
            BreuFilter("Some", chosen = false, onChoose = {})
        }
        BreuLetterInFocus("#", spoken = "Numbers and symbols", Modifier.heightIn(max = 48.dp))
        Box(Modifier.size(200.dp, 24.dp)) {
            BreuLetters(LettersPlace(listOf("A", "B"), 1, spacing = 12.dp, right = true, reach = 24.dp), { null })
        }
        BreuCalendarDay(CalendarDay(LocalDate.of(2026, 12, 31), isToday = true, items = List(2) { CalendarItem(null) }))
        BreuModuleFrame { Text("module") }
    }

    private fun assertEveryPartDescribesItself() {
        fun progress(tag: String, fraction: Float, state: String) = compose.onNodeWithTag(tag)
            .assert(expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(fraction, 0f..1f)))
            .assert(expectValue(SemanticsProperties.StateDescription, state))
        progress("started", 0.47f, "47% read")
        progress("finished", 1f, "Read")
        fun SemanticsNodeInteraction.assertRole(role: Role) = assert(expectValue(SemanticsProperties.Role, role))
        compose.onNodeWithTag("on").assertRole(Role.Checkbox).assertIsOn()
        compose.onNodeWithTag("off").assertRole(Role.Checkbox).assertIsOff()
        compose.onNodeWithTag("one").assertRole(Role.RadioButton).assertIsSelected()
        compose.onNodeWithContentDescription("Page 2 of 3").assertExists()
        listOf("21:47", "47% read").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Every").assertRole(Role.Tab).assertIsSelected()
        compose.onNodeWithText("Some").assertRole(Role.Tab).assertIsNotSelected()
        compose.onNodeWithContentDescription("Numbers and symbols").assert(isHeading())
        compose.onNodeWithTag("letter beside the finger").assertContentDescriptionEquals("B")
        compose.onNodeWithContentDescription("Thursday, December 31, 2026, today, 2 items").assertIsNotSelected()
        listOf("divider", "tab", "marker", "cover", "listed").forEach { tag ->
            val spoken = compose.onNodeWithTag(tag).fetchSemanticsNode().config.map { it.key }
            assertEquals(tag, listOf(SemanticsProperties.TestTag), spoken)
        }
        compose.onNodeWithText("module").assertExists()
    }

    @Test
    fun theFirstVariantsDescribeThemselves() {
        show(content = everyPart)
        assertEveryPartDescribesItself()
    }

    @Test
    fun anotherVariantDescribesItselfInTheSameWay() {
        show(theme = written, content = everyPart)
        assertEveryPartDescribesItself()
        // Its own text never reaches a screen reader.
        listOf("progress", "checkbox", "divider", "pages", "tab", "marker", "time", "number", "cover", "day").forEach {
            compose.onAllNodesWithText(it, substring = true, useUnmergedTree = true).assertCountEquals(0)
        }
        // These two only surround what the module and the page say.
        compose.onNodeWithText("frame").assertExists()
        compose.onNodeWithText("background").assertExists()
    }

    /** What the text beside a progress says, and whether the variant is asked for a finished book. */
    @Test
    fun theTextAndTheDrawingAgreeOnWhatIsFinished() {
        val texts = mutableMapOf<String, String?>()
        val drawn = mutableListOf<Pair<Float, Boolean>>()
        val recorded = object : ProgressVariant {
            override val id = "recorded"

            @Composable
            override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) {
                drawn += fraction to finished
            }
        }
        show(
            theme = DefaultTheme.copy(id = "recorded", slots = DefaultTheme.slots.copy(progress = recorded.id)),
            registry = BuiltInSlots.copy(progress = BuiltInSlots.progress + recorded)
        ) {
            texts["nothing"] = bookProgressText(null, finished = false)
            texts["only on hold"] = bookProgressText(null, finished = false, onHold = true)
            texts["only finished"] = bookProgressText(null, finished = true)
            texts["80% on hold"] = bookProgressText(0.8, finished = false, onHold = true)
            texts["100% on hold"] = bookProgressText(1.0, finished = false, onHold = true)
            texts["80% finished"] = bookProgressText(0.8, finished = true)
            texts["99.4%"] = bookProgressText(0.994, finished = false)
            texts["99.5%"] = bookProgressText(0.995, finished = false)
            BreuProgress(0.8, finished = true, ProgressSize.Full)
            BreuProgress(0.994, finished = false, ProgressSize.Full)
            BreuProgress(0.995, finished = false, ProgressSize.Full)
        }
        compose.waitForIdle()
        assertEquals(
            mapOf(
                "nothing" to null,
                "only on hold" to "On hold",
                "only finished" to "Read",
                "80% on hold" to "80% read, on hold",
                "100% on hold" to "Read",
                "80% finished" to "Read",
                "99.4%" to "99% read",
                "99.5%" to "Read"
            ),
            texts
        )
        assertEquals(listOf(1f to true, 0.994f to false, 1f to true), drawn)
    }

    @Test
    fun aRowIsReadOnceWithItsMark() {
        show {
            Toggle("Suggest apps", checked = true, onChange = {})
            Option("Pages", selected = true, onSelect = {})
        }
        compose.onNodeWithText("Suggest apps")
            .assert(expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
            .assert(keyIsDefined(SemanticsActions.OnClick))
        compose.onNodeWithText("Pages").assertIsSelected()
        compose.onAllNodes(keyIsDefined(SemanticsProperties.Role)).assertCountEquals(2)
    }

    @Test
    fun theNavigationDrawsWhatTheThemeNames() {
        compose.setContent {
            BreuTheme(theme = written, registry = registry) {
                NavigationHost(
                    Layout(pages = listOf(Page("one", modules = listOf(ModuleInstance("1", Sample.id))), Page("two"))),
                    ModuleRegistry(listOf(Sample)),
                    null,
                    {},
                    {},
                    {},
                    {}
                )
            }
        }
        listOf("background", "frame", "sample summary").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithContentDescription("Page 1 of 2").assertExists()
    }

    /** Every pixel of a screen with only [content]. */
    private fun drawn(content: @Composable () -> Unit): List<Int> {
        shapes.value = content
        compose.waitForIdle()
        val image = compose.screenImage()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        image.recycle()
        return pixels.toList()
    }

    private val shapes = mutableStateOf<@Composable () -> Unit>({})

    @Test
    fun oneOfSeveralLooksDifferentFromOnOrOff() {
        show { shapes.value() }
        val states = CheckboxKind.entries.flatMap { kind -> listOf(false, true).map { it to kind } }
        val looks = states.map { (checked, kind) -> drawn { BreuCheckbox(checked, kind) } }
        assertEquals(states.size, looks.distinct().size)
    }

    /** @param name of the slot and its variant. */
    private fun capture(name: String, drawn: Theme = DefaultTheme, content: @Composable ColumnScope.() -> Unit) =
        { theme: String ->
            show(darkTheme = theme == "dark", theme = drawn, content = content)
            compose.captureScreen("slot_${name}_$theme")
        }

    @Composable
    private fun Labeled(label: String, content: @Composable () -> Unit) = Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = BreuTheme.typography.bodySmall)
        Box(Modifier.weight(1f)) { content() }
    }

    private val progress = capture("progress_line") {
        BookStates { fraction, finished -> BreuProgress(fraction, finished, ProgressSize.Compact) }
        // The full size is beside each module.
        BookStates { fraction, finished ->
            Box(Modifier.height(BreuTheme.spacing.large)) { BreuProgress(fraction, finished, ProgressSize.Full) }
        }
    }

    private val progressBeside = capture("progress_line_beside") {
        listOf(0.0 to false, 0.01 to false, 0.47 to false, 1.0 to false, 0.8 to true).forEach { (fraction, finished) ->
            Labeled("${(fraction * 100).toInt()}%" + if (finished) ", finished" else "") {
                BreuProgress(fraction, finished, ProgressSize.Beside, Modifier.height(BreuTheme.spacing.large * 2))
            }
        }
    }

    @Test fun progressBesideACoverDark() = progressBeside("dark")

    @Test fun progressBesideACoverLight() = progressBeside("light")

    /** What lists show that no theme draws in its own way: a filter, and the cover of a book that has none. */
    private val listParts = capture("list_parts") {
        Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
            BreuFilter("Chosen", chosen = true, onChoose = {})
            BreuFilter("Another", chosen = false, onChoose = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
            listOf("O Alienista", "A title that is much too long for the cover of a book in a grid", null).forEach {
                BreuPlainCover(it, Modifier.size(74.dp, 111.dp))
            }
        }
    }

    private fun captureFilter(variant: FilterVariant, theme: String) = capture(
        "filter_${variant.id}",
        Reticula.copy(slots = Reticula.slots.copy(filter = variant.id))
    ) {
        listOf("All", "Being read", "Read").forEach { chosen ->
            Row(horizontalArrangement = Arrangement.spacedBy(filterGap)) {
                listOf("All", "Being read", "Read").forEach { BreuFilter(it, it == chosen, onChoose = {}) }
            }
        }
    }(theme)

    @Test fun lineFilterDark() = captureFilter(LineFilter, "dark")

    @Test fun lineFilterLight() = captureFilter(LineFilter, "light")

    @Test fun weightFilterDark() = captureFilter(WeightFilter, "dark")

    @Test fun weightFilterLight() = captureFilter(WeightFilter, "light")

    @Test fun pillFilterDark() = captureFilter(PillFilter, "dark")

    @Test fun pillFilterLight() = captureFilter(PillFilter, "light")

    @Test fun listPartsDark() = listParts("dark")

    @Test fun listPartsLight() = listParts("light")

    @Composable
    private fun BookStates(progress: @Composable (fraction: Double, finished: Boolean) -> Unit) =
        listOf(0.0 to false, 0.01 to false, 0.47 to false, 1.0 to false, 0.8 to true).forEach { (fraction, finished) ->
            BreuModuleFrame {
                Labeled("${(fraction * 100).toInt()}%" + if (finished) ", finished" else "") {
                    progress(fraction, finished)
                }
            }
        }

    private val checkbox = capture("checkbox_square") {
        CheckboxKind.entries.forEach { kind ->
            listOf(false, true).forEach { checked -> Labeled("$kind, $checked") { BreuCheckbox(checked, kind) } }
        }
    }

    private val divider = capture("divider_line") {
        Text("Above", style = BreuTheme.typography.body)
        BreuDivider()
        Text("Below", style = BreuTheme.typography.body)
    }

    private val pageIndicator = capture("page_indicator_lines") { PageIndicators() }

    private fun captureButton(variant: ShortcutButtonVariant, theme: String) = capture(
        "shortcut_button_${variant.id}",
        DefaultTheme.copy(slots = DefaultTheme.slots.copy(shortcutButton = variant.id))
    ) {
        val tap = ButtonApp(Color(0xFF3DDC6A))
        val swipeUp = ButtonApp(Color(0xFFD97757))
        listOf(0f, 0.5f, 1f).forEach { swiped ->
            Labeled("Swiped $swiped") { BreuShortcutButton(ButtonStyle(), tap, swipeUp, "", swiped = { swiped }) }
        }
        Labeled("Without apps") { BreuShortcutButton(ButtonStyle(), null, null, "") }
        listOf(ButtonSize.Smaller, ButtonSize.Larger).forEach {
            Labeled("$it") { BreuShortcutButton(ButtonStyle(size = it), tap, swipeUp, "") }
        }
    }(theme)

    @Test
    @Config(qualifiers = "+h600dp")
    fun slitsButtonDark() = captureButton(SlitsButton, "dark")

    @Test
    @Config(qualifiers = "+h600dp")
    fun slitsButtonLight() = captureButton(SlitsButton, "light")

    @Test
    @Config(qualifiers = "+h600dp")
    fun dotsButtonDark() = captureButton(DotsButton, "dark")

    @Test
    @Config(qualifiers = "+h600dp")
    fun dotsButtonLight() = captureButton(DotsButton, "light")

    @Test
    @Config(qualifiers = "+h600dp")
    fun slatsButtonDark() = captureButton(SlatsButton, "dark")

    @Test
    @Config(qualifiers = "+h600dp")
    fun slatsButtonLight() = captureButton(SlatsButton, "light")

    /** With the shortcut button in the center, many pages have little room for their marks. */
    @Test
    fun theMarksOfManyPagesStayInTheirRoom() {
        for (side in listOf(AbsoluteAlignment.Left, Alignment.CenterHorizontally)) {
            val places = IntArray(20)
            with(MarksInRoom(gap = 8.dp, side)) {
                Density(1f).arrange(totalSize = 84, IntArray(20) { 2 }, LayoutDirection.Ltr, places)
            }
            assertEquals(places.sorted().distinct(), places.toList())
            assertEquals(0 to 82, places.first() to places.last())
            with(MarksInRoom(gap = 8.dp, side)) {
                Density(1f).arrange(totalSize = 84, IntArray(3) { 2 }, LayoutDirection.Ltr, places)
            }
            val start = if (side == Alignment.CenterHorizontally) 31 else 0
            assertEquals(listOf(start, start + 10, start + 20), places.take(3))
        }
    }

    private val dots = DefaultTheme.copy(slots = DefaultTheme.slots.copy(pageIndicator = DotsPageIndicator.id))

    private val dotsPageIndicator = capture("page_indicator_dots", dots) { PageIndicators() }

    @Composable
    private fun PageIndicators() {
        PageIndicatorSize.entries.forEach { size ->
            repeat(3) { current ->
                Labeled("$size, ${current + 1} of 3") {
                    BreuPageIndicator(3, current, description = null, size, Modifier.fillMaxWidth())
                }
            }
        }
        listOf(true, false).forEach { current -> Labeled("Tab, $current") { BreuTabMark(current) } }
    }

    private val moduleFrame = capture("module_frame_none") {
        BreuModuleFrame { Text("A module", style = BreuTheme.typography.body) }
        // One that hides itself.
        BreuModuleFrame { Box(Modifier.size(0.dp)) }
        BreuModuleFrame { Text("The next module", style = BreuTheme.typography.body) }
    }

    /** Only with a progress that draws itself. */
    private val plain =
        DefaultTheme.copy(
            slots = DefaultTheme.slots.copy(progress = Written.id, pageBackground = PlainPageBackground.id)
        )

    private val pageBackground = capture("page_background_plain", plain) {
        Text("A page", style = BreuTheme.typography.body)
    }

    private val linePageBackground = capture("page_background_line") {
        Text("A page", style = BreuTheme.typography.body)
        Text("What matters now", Modifier.mattersNow(MattersNow.Next), style = BreuTheme.typography.body)
    }

    /** The same modules, as [openModules] says for the current theme. */
    @Composable
    private fun Arranged(modules: List<ArrangedModule>, opened: String? = null) {
        val open = openModules(modules, opened)
        modules.forEach { module ->
            if (module.id in open) {
                Text("${module.id}: full content", style = BreuTheme.typography.articleTitle)
            } else {
                BreuClosedLine(module.id, summary = "closed")
            }
        }
    }

    private val arranged = listOf(
        ArrangedModule("Can close", neverCloses = false, asksToStartOpen = false),
        ArrangedModule("Asks to start open", neverCloses = false, asksToStartOpen = true),
        ArrangedModule("Never closes", neverCloses = true, asksToStartOpen = false)
    )

    /** Every module in full, whatever each one says about being open. */
    private val pageArrangement = capture("page_arrangement_all_open") { Arranged(arranged) }

    private val oneOpen = DefaultTheme.copy(slots = DefaultTheme.slots.copy(pageArrangement = OneOpen.id))

    /** A page as it starts, and the same one after the user opened the first module. */
    private val oneOpenArrangement = capture("page_arrangement_one_open", oneOpen) {
        Arranged(arranged)
        BreuDivider()
        Arranged(arranged, opened = "Can close")
    }

    @Test
    fun oneOpenChoosesOneModuleThatCanClose() {
        fun module(id: String, neverCloses: Boolean = false, asks: Boolean = false) =
            ArrangedModule(id, neverCloses, asks)
        val plain = listOf(module("list", neverCloses = true), module("a"), module("b"))
        val asking = plain + module("c", asks = true) + module("d", asks = true)
        assertEquals(setOf("a"), OneOpen.open(plain, opened = null))
        assertEquals(setOf("c"), OneOpen.open(asking, opened = null))
        assertEquals(setOf("b"), OneOpen.open(asking, opened = "b"))
        // One that never closes is not the open one, and one that is gone counts as none.
        assertEquals(setOf("c"), OneOpen.open(asking, opened = "list"))
        assertEquals(setOf("c"), OneOpen.open(asking, opened = "gone"))
        assertEquals(setOf("a"), OneOpen.open(plain + module("e", neverCloses = true, asks = true), opened = null))
        assertEquals(emptySet<String>(), OneOpen.open(plain.take(1), opened = null))
        assertEquals(emptySet<String>(), OneOpen.open(emptyList(), opened = null))
    }

    private val closedLine = capture("closed_line") {
        BreuClosedLine("Clock", summary = "9:41 PM")
        BreuClosedLine("Widget", summary = null)
        BreuClosedLine("Current book", summary = "A title that is much too long for a single line, 47% read")
        BreuClosedLine("A module whose name is much too long for a single line", summary = "Summary")
    }

    @Test fun pageArrangementDark() = pageArrangement("dark")

    @Test fun pageArrangementLight() = pageArrangement("light")

    @Test fun oneOpenArrangementDark() = oneOpenArrangement("dark")

    @Test fun oneOpenArrangementLight() = oneOpenArrangement("light")

    @Test fun closedLineDark() = closedLine("dark")

    @Test fun closedLineLight() = closedLine("light")

    @Test fun progressDark() = progress("dark")

    @Test fun progressLight() = progress("light")

    @Test fun checkboxDark() = checkbox("dark")

    @Test fun checkboxLight() = checkbox("light")

    @Test fun dividerDark() = divider("dark")

    @Test fun dividerLight() = divider("light")

    @Test fun pageIndicatorDark() = pageIndicator("dark")

    @Test fun pageIndicatorLight() = pageIndicator("light")

    @Test fun dotsPageIndicatorDark() = dotsPageIndicator("dark")

    @Test fun dotsPageIndicatorLight() = dotsPageIndicator("light")

    @Test fun moduleFrameDark() = moduleFrame("dark")

    @Test fun moduleFrameLight() = moduleFrame("light")

    @Test fun linePageBackgroundDark() = linePageBackground("dark")

    @Test fun linePageBackgroundLight() = linePageBackground("light")

    @Test fun pageBackgroundDark() = pageBackground("dark")

    @Test fun pageBackgroundLight() = pageBackground("light")
}

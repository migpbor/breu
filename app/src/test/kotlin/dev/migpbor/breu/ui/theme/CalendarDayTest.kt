package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.screenImage
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The days of a month in the three themes. In Persiana they are also in the open slat, where the grays are inverted. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class CalendarDayTest {
    @get:Rule
    val compose = createComposeRule()

    private val part = mutableStateOf<@Composable () -> Unit>({})

    /** @param openSlat whether the content is in the open module of Persiana. */
    private data class Place(val theme: Theme, val dark: Boolean, val openSlat: Boolean)

    private val places = listOf(true, false).flatMap { dark ->
        BuiltInThemes.map { Place(it, dark, openSlat = false) } + Place(Persiana, dark, openSlat = true)
    }

    @Composable
    private fun Shown(place: Place, content: @Composable () -> Unit) =
        BreuTheme(darkTheme = place.dark, theme = place.theme) {
            BreuScreen(Modifier.fillMaxSize()) {
                BreuModuleFrame(if (place.openSlat) ModuleState.Open else ModuleState.NeverCloses) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }

    /** What [content] looks like alone in [place]. */
    private fun image(place: Place, content: @Composable () -> Unit): Bitmap {
        part.value = { Shown(place, content) }
        compose.waitForIdle()
        return compose.screenImage()
    }

    private val date = LocalDate.of(2026, 12, 31)

    /** Without titles, and with them in each form. */
    private val forms = listOf(null) + DayTitles.entries

    private fun day(items: List<Color?>, today: Boolean = false, selected: Boolean = false, other: Boolean = false) =
        CalendarDay(
            date,
            today,
            selected,
            other,
            items.mapIndexed { index, it ->
                CalendarItem(it, "Item ${index + 1}")
            }
        )

    /** Every state that a day can have, with [items]. */
    private fun states(items: List<Color?>) = listOf(false, true).flatMap { today ->
        listOf(false, true).flatMap { selected ->
            listOf(false, true).map { other -> day(items, today, selected, other) }
        }
    }

    @Test
    fun everyStateLooksDifferentInEveryTheme() {
        compose.setContent { part.value() }
        for ((place, titles) in places.flatMap { place -> forms.map { place to it } }) {
            for (items in listOf(emptyList(), listOf<Color?>(null))) {
                val looks = states(items).map { day ->
                    val image = image(place) { BreuCalendarDay(day, Modifier.width(44.dp), titles = titles) }
                    IntArray(image.width * image.height).also {
                        image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
                        image.recycle()
                    }.toList()
                }
                assertEquals("$place, $titles", looks.size, looks.distinct().size)
            }
        }
    }

    @Test
    fun everyStateOfAWeekLooksDifferentInEveryTheme() {
        compose.setContent { part.value() }
        for (place in places) {
            for (items in listOf(emptyList(), listOf<Color?>(null))) {
                // A week has no days of another month.
                val looks = states(items).filterNot { it.isInOtherMonth }.map { day ->
                    val image = image(place) { BreuCalendarWeekDay(day, "Q", 44.dp, Modifier.width(44.dp)) }
                    IntArray(image.width * image.height).also {
                        image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
                        image.recycle()
                    }.toList()
                }
                assertEquals("$place", looks.size, looks.distinct().size)
            }
        }
    }

    /** The measures of docs/design/calendar/week.html, in a day that is 42.3 dp wide there. */
    @Test
    fun aDayOfTheWeekInFrestaHasTheMeasuresOfTheDrawing() {
        compose.setContent { part.value() }
        val place = Place(DefaultTheme, dark = true, openSlat = false)
        val colors = listOf(Color(0xFF3F78E0), Color(0xFFE0782D), Color(0xFFD9A514), Color(0xFF34A06A))
        val lines = mapOf(false to (DefaultTheme.dark.faintOutline to 1), true to (Color.White to 3))
        for ((isSelected, line) in lines) {
            val (color, width) = line
            // Without letters, so that only what is around them is there.
            val image = image(place) {
                BreuCalendarWeekDay(day(colors, selected = isSelected), "", 42.dp, Modifier.width(42.dp))
            }
            val rows = (0 until image.height).filter { image.getPixel(4 * 2, it) == color.toArgb() }
            // Android may round a line of text up to a whole pixel.
            assertEquals("The line is 76 dp tall", 76f * 2, rows.size.toFloat(), 1f)
            assertEquals("From the top", rows.indices.toList(), rows)
            assertEquals(listOf(Color.Black to 4 * 2, color to width * 2), image.runs(1.dp))
            val marks = image.runs(64.dp).filter { it.first in colors }
            assertEquals("Three marks of 8 dp", colors.take(3).map { it to 16 }, marks)
            val left = (0 until image.width).first { Color(image.getPixel(it, 64 * 2)) == colors.first() }
            assertEquals("12 dp from the edge", 12 * 2, left)
            val below = (0 until image.height).filter { Color(image.getPixel(left, it)) == colors.first() }
            assertEquals("4 dp tall", 4 * 2, below.size)
            assertEquals("62 dp from the top", 62f * 2, below.first().toFloat(), 1f)
            image.recycle()
        }
    }

    /** What the marks are seen on is the slat of the day, which the selected one has inverted. */
    @Test
    fun theMarksOfTheOpenSlatAreSeenOnIt() {
        compose.setContent { part.value() }
        val yellow = Color(0xFFD9A514)
        for (place in places.filter { it.theme == Persiana }) {
            for (isSelected in listOf(false, true)) {
                val image = image(place) {
                    BreuCalendarWeekDay(day(listOf(yellow), selected = isSelected), "", 44.dp, Modifier.width(44.dp))
                }
                val top = if (place.openSlat) openSlatSpace(Persiana.spacing, Persiana.spacing.medium) else 0.dp
                val edge = if (place.openSlat) 2 * 2 else 2
                val ground = Color(image.getPixel(edge, ((top + 2.dp).value * 2).toInt()))
                val isDark = place.dark != place.openSlat != isSelected
                assertEquals("$place", (if (isDark) Persiana.dark else Persiana.paper).background, ground)
                val pixels = IntArray(image.width * image.height)
                    .also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }.toSet()
                assertTrue("$place, $isSelected", yellow.seenOn(ground).toArgb() in pixels)
                image.recycle()
            }
        }
    }

    /** The colors in the row of pixels at [y], each with how many pixels it takes, without the background at the ends. */
    private fun Bitmap.runs(y: Dp): List<Pair<Color, Int>> {
        val row = List(width) { getPixel(it, (y.value * 2).toInt()) }
        val runs = mutableListOf<Pair<Color, Int>>()
        row.forEach { pixel ->
            val color = Color(pixel)
            if (runs.lastOrNull()?.first == color) runs += color to runs.removeAt(runs.lastIndex).second + 1
            if (runs.lastOrNull()?.first != color) runs += color to 1
        }
        return runs.dropLast(1)
    }

    /** One small segment for each item and three at most, with the measures of docs/design/calendar/month-marks.html. */
    @Test
    fun aDayHasOneSegmentForEachItemUpToThree() {
        compose.setContent { part.value() }
        val colors = listOf(Color(0xFF3F78E0), Color(0xFFE0782D), Color(0xFFD9A514), Color(0xFF34A06A))
        val middles = listOf(Place(DefaultTheme, dark = true, openSlat = false) to 24.dp) +
            (Place(Persiana, dark = true, openSlat = false) to 28.dp)
        for ((place, middle) in middles) {
            for (count in 0..4) {
                val day = day(colors.take(count))
                val image = image(place) { BreuCalendarDay(day, Modifier.width(41.dp)) }
                val marks = image.runs(middle).filter { it.first != Color.Black }
                assertEquals("$place, $count", colors.take(minOf(count, 3)).map { it to 16 }, marks)
                image.recycle()
            }
        }
    }

    /** Beside the day in Fresta and above it in Persiana, with the measures of the drawings. */
    @Test
    fun theLineOfTheSelectedDayHasTheMeasuresOfTheDrawing() {
        compose.setContent { part.value() }
        val day = CalendarDay(date, isSelected = true)
        val fresta = image(Place(DefaultTheme, dark = true, openSlat = false)) {
            BreuCalendarDay(day, Modifier.width(40.dp))
        }
        val beside = (0 until fresta.height).filter { fresta.getPixel(0, it) == Color.White.toArgb() }
        assertEquals((2..81).toList(), beside)
        assertEquals(Color.White to 6, fresta.runs(40.dp).first())
        val persiana = image(Place(Persiana, dark = true, openSlat = false)) {
            BreuCalendarDay(day, Modifier.width(43.dp))
        }
        val above = (0 until 20).filter { persiana.getPixel(60, it) == Persiana.dark.text.toArgb() }
        assertEquals(listOf(2, 3, 4, 5), above)
        assertEquals(Persiana.dark.text to 84, persiana.runs(2.dp).first())
    }

    /** The measures of docs/design/reticula/day.html: the dot, and a ring of 2 dp that starts 4 dp around it. */
    @Test
    fun theDotGrowsWithTheItemsAndHasTheColorOfTheFirst() {
        compose.setContent { part.value() }
        val place = Place(Reticula, dark = true, openSlat = false)
        val first = Color(0xFFF2A33A)
        listOf(0 to 5, 1 to 12, 2 to 20, 3 to 28, 4 to 38, 12 to 38).forEach { (count, size) ->
            val items = List(count) { if (it == 0) first else Color.Blue }
            val image = image(place) {
                BreuCalendarDay(
                    day(items, selected = true),
                    Modifier.padding(start = 20.dp).width(44.dp)
                )
            }
            val row = List(image.width) { Color(image.getPixel(it, 44)) }
            val dot = if (count == 0) Reticula.dark.faintOutline else first
            // The pixels at the edge of a circle are a mix.
            assertEquals("$count items", size * 2f, row.count { it == dot }.toFloat(), 2f)
            assertEquals("The ring with $count items", 2 * 2 * 2f, row.count { it == Reticula.dark.text }.toFloat(), 2f)
            assertEquals(
                "The ring with $count items",
                (size + 12) * 2f,
                row.run {
                    indexOfLast { it != Color.Black } - indexOfFirst { it != Color.Black } + 1
                }.toFloat(),
                1f
            )
            image.recycle()
        }
    }

    /** What a variant is asked to draw, in the colors around it. */
    private class Asked(
        val marks: List<Color>,
        val block: Color,
        val bar: Color,
        val background: Color,
        val dimmed: Color
    )

    @Test
    fun theTextAndTheMarksAreSeenInEveryPlace() {
        val asked = mutableListOf<Asked>()
        val recorded = object : CalendarDayVariant {
            override val id = "recorded"

            @Composable
            override fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier) {
                val colors = MaterialTheme.colorScheme
                val (block, bar) = checkNotNull(titles).blocks.map { it.color }
                asked += Asked(marks, block, bar, colors.background, colors.dimmedText())
            }

            @Composable
            override fun WeekCell(
                day: CalendarDay,
                letter: String,
                width: Dp,
                marks: @Composable () -> List<Color>,
                modifier: Modifier
            ) = error("Only a month here")
        }
        val levels = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val colors = levels.flatMap { red -> levels.flatMap { green -> levels.map { Color(red, green, it) } } } + null
        val registry = BuiltInSlots.copy(calendarDay = BuiltInSlots.calendarDay + recorded)
        val shown = mutableStateOf<Pair<Place, ColorPolicy>?>(null)
        compose.setContent {
            val (place, policy) = shown.value ?: return@setContent
            val theme = place.theme.copy(slots = place.theme.slots.copy(calendarDay = recorded.id))
            BreuTheme(darkTheme = place.dark, theme = theme, colorPolicy = policy, registry = registry) {
                BreuModuleFrame(if (place.openSlat) ModuleState.Open else ModuleState.NeverCloses) {
                    colors.forEach {
                        val both = listOf(CalendarItem(it), CalendarItem(it, kind = CalendarItemKind.Task))
                        BreuCalendarDay(CalendarDay(date, items = both), titles = DayTitles.Whole)
                    }
                }
            }
        }
        for (place in places) {
            for (policy in listOf(ColorPolicy(), ColorPolicy(emptySet()))) {
                asked.clear()
                shown.value = place to policy
                compose.waitForIdle()
                assertEquals("$place", colors.size, asked.size)
                val grays = if (place.dark != place.openSlat) place.theme.dark else place.theme.paper
                asked.forEach {
                    assertEquals("$place", grays.background, it.background)
                    assertTrue("$place: ${it.marks}", contrast(it.marks.first(), it.background) >= 3f)
                    assertTrue("$place: ${it.dimmed}", contrast(it.dimmed, it.background) >= 4.5f)
                    if (!policy.allowsColor(ColorContent.CalendarItem)) {
                        val mark = it.marks.first()
                        assertTrue("$place: $mark", mark.red == mark.green && mark.green == mark.blue)
                        assertTrue(
                            "$place: ${it.block}",
                            it.block.red == it.block.blue && it.block.red == it.block.green
                        )
                    }
                    assertEquals("$place: the bar of a task is as its mark", it.marks.last(), it.bar)
                    assertTrue("$place: ${it.block}", contrast(Color.White, it.block) >= 4.5f)
                    assertTrue("$place: ${it.block} is not seen", contrast(it.block, it.background) >= 3f)
                }
            }
        }
    }

    /** Without a color, and with the same title, in every theme. */
    @Test
    fun eventsTasksAndFinishedTasksLookDifferentInGray() {
        compose.setContent { part.value() }
        for (place in places) {
            for (titles in DayTitles.entries) {
                val looks = CalendarItemKind.entries.map { kind ->
                    val day = CalendarDay(date, items = listOf(CalendarItem(null, "Same", kind)))
                    val image = image(place) { BreuCalendarDay(day, Modifier.width(44.dp), titles = titles) }
                    IntArray(image.width * image.height).also {
                        image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
                        image.recycle()
                    }.toList()
                }
                assertEquals("$place, $titles", looks.size, looks.distinct().size)
            }
        }
    }

    /** With the measures of docs/design/calendar/month-titles.html: a bar of 3 dp, and nothing behind the title. */
    @Test
    fun aTaskHasABarInPlaceOfTheBlock() {
        compose.setContent { part.value() }
        val place = Place(DefaultTheme, dark = true, openSlat = false)
        val green = Color(0xFF34A06A)
        fun rowOf(kind: CalendarItemKind): List<Pair<Color, Int>> {
            // Without letters, so that only what is around them is there.
            val day = CalendarDay(date, items = listOf(CalendarItem(green, "", kind)))
            val image = image(place) { BreuCalendarDay(day, Modifier.width(42.dp), titles = DayTitles.Whole) }
            return image.runs(26.dp).filter { it.first != Color.Black }.also { image.recycle() }
        }
        val block = green.behindTitle(Color.Black)
        assertEquals(listOf(block to 34 * 2), rowOf(CalendarItemKind.Event))
        assertEquals(listOf(green to 3 * 2), rowOf(CalendarItemKind.Task))
        assertEquals(listOf(green to 3 * 2), rowOf(CalendarItemKind.FinishedTask))
    }

    private fun spoken(place: Place, content: @Composable () -> Unit): Map<String, Any?> {
        part.value = { Shown(place, content) }
        compose.waitForIdle()
        // Nothing below the day has anything to say, not even its number as text.
        val day = compose.onNode(keyIsDefined(SemanticsProperties.ContentDescription))
        compose.onAllNodes(keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
        return day.fetchSemanticsNode().config.associate { it.key.name to it.value }
    }

    private fun assertSpoken(vararg expected: Pair<CalendarDay, String>) {
        compose.setContent { part.value() }
        for ((day, text) in expected) {
            for ((place, titles) in places.flatMap { place -> forms.map { place to it } }) {
                val says = mapOf(
                    SemanticsProperties.ContentDescription.name to listOf(text),
                    SemanticsProperties.Selected.name to day.isSelected
                )
                val spoken = spoken(place) { BreuCalendarDay(day, Modifier.width(44.dp), titles = titles) }
                assertEquals("$place, $titles", says, spoken)
                val inWeek = spoken(place) { BreuCalendarWeekDay(day, "Q", 44.dp, Modifier.width(44.dp)) }
                assertEquals("$place, in a week", says, inWeek)
            }
        }
    }

    @Test
    fun screenReadersReadTheSameInEveryTheme() = assertSpoken(
        CalendarDay(date) to "Thursday, December 31, 2026, no items",
        CalendarDay(date, isToday = true, items = List(1) { CalendarItem(null, "Secret") }) to
            "Thursday, December 31, 2026, today, 1 item",
        CalendarDay(date, isSelected = true, items = List(12) { CalendarItem(null, "Secret") }) to
            "Thursday, December 31, 2026, 12 items",
        CalendarDay(date, isToday = true, isSelected = true) to "Thursday, December 31, 2026, today, no items",
        CalendarDay(date.plusDays(1), isInOtherMonth = true) to "Friday, January 1, 2027, no items"
    )

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h400dp-xhdpi")
    fun screenReadersReadItInPortuguese() = assertSpoken(
        CalendarDay(date, isToday = true) to "quinta-feira, 31 de dezembro de 2026, hoje, nenhum item",
        CalendarDay(date, items = List(1) { CalendarItem(null) }) to "quinta-feira, 31 de dezembro de 2026, 1 item",
        CalendarDay(date, items = List(2) { CalendarItem(null) }) to "quinta-feira, 31 de dezembro de 2026, 2 itens"
    )

    /** The items of the drawings, which are made up. */
    private val items = Color(0xFF3F78E0).let { blue ->
        val green = Color(0xFF34A06A)
        val titles = listOf("Reunião", "Aniversário", "Prova", "Entregar")
        val purple = Color(0xFF8C5BD6)
        val orange = Color(0xFFE0782D)
        val red = Color(0xFFD0383F)
        val yellow = Color(0xFFD9A514)
        // By the day and the place in it.
        val tasks = mapOf(
            (7 to 2) to CalendarItemKind.Task,
            (11 to 1) to CalendarItemKind.Task,
            (14 to 0) to CalendarItemKind.FinishedTask,
            (16 to 1) to CalendarItemKind.FinishedTask,
            (28 to 2) to CalendarItemKind.Task,
            (28 to 3) to CalendarItemKind.FinishedTask,
            (30 to 0) to CalendarItemKind.Task,
            (31 to 1) to CalendarItemKind.Task
        )
        mapOf(
            1 to listOf(blue, blue), 3 to listOf(purple), 7 to listOf(red, red, green), 9 to listOf(red),
            11 to listOf(red, green), 14 to listOf(green), 16 to listOf(red, green), 18 to listOf(orange),
            22 to listOf(green), 25 to listOf(purple), 28 to listOf(blue, orange, yellow, yellow),
            30 to listOf(yellow), 31 to listOf(purple, orange), 32 to listOf(purple)
        ).mapValues { (day, colors) ->
            colors.mapIndexed { index, it ->
                CalendarItem(it, titles[index], tasks[day to index] ?: CalendarItemKind.Event)
            }
        }
    }

    /** The month of the drawings, with 31 selected, and then two more weeks: today is selected, or is in another month. */
    @Composable
    private fun Month(titles: DayTitles?) = Column {
        val first = LocalDate.of(2026, 11, 29)
        fun day(index: Int, today: Int, selected: Int, month: Int = 12) = first.plusDays(index.toLong()).let {
            CalendarDay(it, index == today, index == selected, it.monthValue != month, items[index - 1].orEmpty())
        }
        val month = List(35) { day(it, today = 29, selected = 32) }
        val todaySelected = List(7) { day(28 + it, today = 29, selected = 29) }
        val nextMonth = List(7) { day(28 + it, today = 29, selected = 30, month = 1) }
        (month + todaySelected + nextMonth).chunked(7).forEachIndexed { index, week ->
            if (index == 5) Text("Today selected, then in another month", style = BreuTheme.typography.caption)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEach { BreuCalendarDay(it, Modifier.weight(1f), titles = titles) }
            }
        }
    }

    private fun capture(
        name: String,
        theme: Theme,
        version: String,
        states: List<ModuleState>,
        titles: DayTitles? = null
    ) {
        compose.setContent {
            BreuTheme(darkTheme = version == "dark", theme = theme) {
                BreuScreen(Modifier.fillMaxSize()) {
                    BreuPageEdges(theme.margins) {
                        // As the drawings, whose days begin 4 dp before the other modules and end 8 dp from the edge.
                        val margins = when {
                            modulesAreSlats -> Modifier.absolutePadding(left = 0.dp)
                            theme.id == "fresta" -> Modifier.absolutePadding(left = 56.dp, right = 8.dp)
                            else -> Modifier.absolutePadding(left = 24.dp, right = 24.dp)
                        }
                        Column(margins.padding(vertical = 16.dp)) {
                            states.forEach { state -> BreuModuleFrame(state) { Month(titles) } }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_calendar_day_${name}_$version")
    }

    private val onPage = listOf(ModuleState.NeverCloses)
    private val onPageAndInSlat = listOf(ModuleState.NeverCloses, ModuleState.Open)

    @Test
    fun lineDark() = capture("line", DefaultTheme, "dark", onPage)

    @Test
    fun lineLight() = capture("line", DefaultTheme, "light", onPage)

    @Test
    @Config(qualifiers = "+h480dp")
    fun dotsDark() = capture("dots", Reticula, "dark", onPage)

    @Test
    @Config(qualifiers = "+h480dp")
    fun dotsLight() = capture("dots", Reticula, "light", onPage)

    @Test
    @Config(qualifiers = "+h760dp")
    fun slatDark() = capture("slat", Persiana, "dark", onPageAndInSlat)

    @Test
    @Config(qualifiers = "+h760dp")
    fun slatLight() = capture("slat", Persiana, "light", onPageAndInSlat)

    @Test
    @Config(qualifiers = "+h520dp")
    fun lineWithTitlesDark() = capture("line_titles", DefaultTheme, "dark", onPage, DayTitles.Whole)

    @Test
    @Config(qualifiers = "+h520dp")
    fun lineWithTitlesLight() = capture("line_titles", DefaultTheme, "light", onPage, DayTitles.Whole)

    @Test
    @Config(qualifiers = "+h520dp")
    fun dotsWithTitlesDark() = capture("dots_titles", Reticula, "dark", onPage, DayTitles.Whole)

    @Test
    @Config(qualifiers = "+h520dp")
    fun dotsWithTitlesLight() = capture("dots_titles", Reticula, "light", onPage, DayTitles.Whole)

    @Test
    @Config(qualifiers = "+h980dp")
    fun slatWithTitlesDark() = capture("slat_titles", Persiana, "dark", onPageAndInSlat, DayTitles.Whole)

    @Test
    @Config(qualifiers = "+h980dp")
    fun slatWithTitlesLight() = capture("slat_titles", Persiana, "light", onPageAndInSlat, DayTitles.Whole)

    /** In Fresta. The days of the other themes are wider, and all have room for whole numbers. */
    private val weekDayWidth = 42.dp

    /** The week of the drawing: today is selected, then another day is, and then today is in another week. */
    @Composable
    private fun Weeks() = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        for ((today, selected) in listOf(1 to 1, 1 to 4, -1 to 3)) {
            Row(Modifier.fillMaxWidth().wider(calendarWeekBeyond)) {
                "DSTQQSS".forEachIndexed { index, letter ->
                    val date = LocalDate.of(2026, 12, 27).plusDays(index.toLong())
                    val day = CalendarDay(date, index == today, index == selected, items = items[27 + index].orEmpty())
                    BreuCalendarWeekDay(day, letter.toString(), weekDayWidth, Modifier.weight(1f))
                }
            }
        }
    }

    private fun captureWeeks(name: String, theme: Theme, version: String, states: List<ModuleState> = onPage) {
        compose.setContent {
            BreuTheme(darkTheme = version == "dark", theme = theme) {
                BreuScreen(Modifier.fillMaxSize()) {
                    BreuPageEdges(theme.margins) {
                        val margins = theme.margins.run {
                            if (modulesAreSlats) Modifier else Modifier.absolutePadding(left = left, right = right)
                        }
                        Column(margins.padding(vertical = 16.dp)) {
                            states.forEach { state -> BreuModuleFrame(state) { Weeks() } }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_calendar_week_${name}_$version")
    }

    @Test
    fun weekOfLinesDark() = captureWeeks("line", DefaultTheme, "dark")

    @Test
    fun weekOfLinesLight() = captureWeeks("line", DefaultTheme, "light")

    @Test
    fun weekOfDotsDark() = captureWeeks("dots", Reticula, "dark")

    @Test
    fun weekOfDotsLight() = captureWeeks("dots", Reticula, "light")

    @Test
    @Config(qualifiers = "+h640dp")
    fun weekOfSlatsDark() = captureWeeks("slat", Persiana, "dark", onPageAndInSlat)

    @Test
    @Config(qualifiers = "+h640dp")
    fun weekOfSlatsLight() = captureWeeks("slat", Persiana, "light", onPageAndInSlat)

    /** The texts below the number of the day, from the top down. */
    private fun textsOf(place: Place, day: CalendarDay, titles: DayTitles): List<String> {
        part.value = { Shown(place) { BreuCalendarDay(day, Modifier.width(42.dp), titles = titles) } }
        compose.waitForIdle()
        return compose.onAllNodes(keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .sortedWith(compareBy({ it.positionInRoot.y.toInt() / 20 }, { it.positionInRoot.x }))
            .map { it.config[SemanticsProperties.Text].single().text }
    }

    @Test
    fun aDayHasUpToTwoTitlesAndThenTheNumberOfTheOthers() {
        compose.setContent { part.value() }
        val expected = mapOf(
            DayTitles.Whole to mapOf(
                0 to listOf("31"),
                1 to listOf("31", "Item 1"),
                2 to listOf("31", "Item 1", "Item 2"),
                3 to listOf("31", "Item 1", "Item 2", "+1"),
                12 to listOf("31", "Item 1", "Item 2", "+10")
            ),
            DayTitles.Low to mapOf(
                0 to listOf("31"),
                1 to listOf("31", "Item 1"),
                2 to listOf("31", "Item 1", "Item 2"),
                3 to listOf("31", "+1", "Item 1", "Item 2"),
                12 to listOf("31", "+10", "Item 1", "Item 2")
            ),
            DayTitles.Lowest to mapOf(
                0 to listOf("31"),
                1 to listOf("31", "Item 1"),
                2 to listOf("31", "+1", "Item 1"),
                3 to listOf("31", "+2", "Item 1"),
                12 to listOf("31", "+11", "Item 1")
            )
        )
        for (place in places) {
            for ((titles, days) in expected) {
                for ((count, texts) in days) {
                    assertEquals("$place, $titles", texts, textsOf(place, day(List(count) { null }), titles))
                }
            }
        }
    }

    /** The measures of docs/design/calendar/month-titles.html, where the 2 dp up to the next day are not in the day. */
    @Test
    fun theBlocksHaveTheMeasuresOfTheDrawingAndAreTheSameInEveryTheme() {
        compose.setContent { part.value() }
        // Without letters, so that every pixel of the block is its color.
        val blue = Color(0xFF3F78E0)
        val shown = CalendarDay(date, items = List(2) { CalendarItem(blue) })
        for (place in places.filterNot { it.openSlat }) {
            val image = image(place) { BreuCalendarDay(shown, Modifier.width(42.dp), titles = DayTitles.Whole) }
            val above = if (place.theme == Persiana) 4 else 0
            val block = blue.behindTitle(place.theme.run { if (place.dark) dark else paper }.background).toArgb()
            assertEquals("Darker in the drawing too", 0xFF3B72D4.toInt() and 0xF0F0F0, block and 0xF0F0F0)
            val rows = (0 until 160).filter { image.getPixel(40, it) == block }
            val expected = ((19 + above) * 2 until (33 + above) * 2) + ((34 + above) * 2 until (48 + above) * 2)
            assertEquals("$place", expected, rows)
            val columns = (0 until image.width).filter { image.getPixel(it, (20 + above) * 2) == block }
            assertEquals("$place", (5 * 2 until 39 * 2).toList(), columns)
            image.recycle()
        }
    }

    /** In days as wide as the ones of Fresta on the S25, whatever their height. */
    @Test
    fun titlesFitOnlyWhereAFewLettersOfThemDo() {
        val fit = mutableMapOf<Float, List<DayTitles>>()
        compose.setContent {
            BreuTheme(darkTheme = true) {
                for (scale in listOf(1f, 1.3f, 1.5f, 1.7f, 2f)) {
                    CompositionLocalProvider(LocalDensity provides Density(2f, scale)) {
                        fit[scale] = DayTitles.entries.filter { calendarTitlesFit(it, 42.dp) }
                    }
                }
            }
        }
        compose.waitForIdle()
        val expected = mapOf(
            1f to DayTitles.entries.toList(),
            1.3f to listOf(DayTitles.Whole),
            1.5f to listOf(DayTitles.Whole),
            1.7f to emptyList(),
            2f to emptyList()
        )
        assertEquals(expected, fit)
    }

    @Test
    fun aColorThatIsTooLightGetsDarkerWithTheSameHueAndTheOthersStay() {
        val seen = Color(0xFFD0383F)
        assertEquals(seen, seen.behindTitle(Color.Black))
        val levels = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        for (background in listOf(Color.Black, Color(0xFFF5F5F5))) {
            for (color in levels.flatMap { red -> levels.flatMap { green -> levels.map { Color(red, green, it) } } }) {
                val block = color.behindTitle(background)
                if (contrast(Color.White, color) < 4.5f) {
                    assertTrue("$color", block.luminance() < color.luminance())
                }
                val (before, after) = listOf(color, block).map { hslOf(it) }
                // A gray has no hue.
                if (before[1] > 0f) {
                    val turn = abs(before[0] - after[0]).let { minOf(it, 360 - it) }
                    assertTrue("$color became $block", turn <= 3f)
                }
            }
        }
    }

    private fun hslOf(color: Color) = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }

    /** The numbers get larger and every day stays whole. */
    @Test
    @Config(qualifiers = "+h640dp", fontScale = 2f)
    fun largeTextDark() = captureLargeText("dark")

    @Test
    @Config(qualifiers = "+h640dp", fontScale = 2f)
    fun largeTextLight() = captureLargeText("light")

    private fun captureLargeText(version: String) {
        compose.setContent {
            Column {
                BuiltInThemes.forEach { theme ->
                    BreuTheme(darkTheme = version == "dark", theme = theme) {
                        BreuScreen {
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                                val days = List(7) {
                                    val day = LocalDate.of(2026, 12, 27).plusDays(it.toLong())
                                    CalendarDay(day, it == 1, it == 4, it > 4, items[27 + it].orEmpty())
                                }
                                Row { days.forEach { BreuCalendarDay(it, Modifier.weight(1f)) } }
                            }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_calendar_day_large_text_$version")
    }
}

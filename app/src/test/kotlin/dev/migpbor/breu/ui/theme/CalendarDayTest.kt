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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.screenImage
import java.time.LocalDate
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

    /** Every state that a day can have, with [items]. */
    private fun states(items: List<Color?>) = listOf(false, true).flatMap { today ->
        listOf(false, true).flatMap { selected ->
            listOf(false, true).map { other -> CalendarDay(date, today, selected, other, items) }
        }
    }

    @Test
    fun everyStateLooksDifferentInEveryTheme() {
        compose.setContent { part.value() }
        for (place in places) {
            for (items in listOf(emptyList(), listOf<Color?>(null))) {
                val looks = states(items).map { day ->
                    val image = image(place) { BreuCalendarDay(day, Modifier.width(44.dp)) }
                    IntArray(image.width * image.height).also {
                        image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
                        image.recycle()
                    }.toList()
                }
                assertEquals("$place", looks.size, looks.distinct().size)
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
                val day = CalendarDay(date, items = colors.take(count))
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
                    CalendarDay(date, isSelected = true, items = items),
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
    private class Asked(val marks: List<Color>, val background: Color, val dimmed: Color)

    @Test
    fun theTextAndTheMarksAreSeenInEveryPlace() {
        val asked = mutableListOf<Asked>()
        val recorded = object : CalendarDayVariant {
            override val id = "recorded"

            @Composable
            override fun MonthCell(day: CalendarDay, marks: List<Color>, modifier: Modifier) {
                val colors = MaterialTheme.colorScheme
                asked += Asked(marks, colors.background, colors.dimmedText())
            }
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
                    colors.forEach { BreuCalendarDay(CalendarDay(date, items = listOf(it))) }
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
                    assertTrue("$place: ${it.marks}", contrast(it.marks.single(), it.background) >= 3f)
                    assertTrue("$place: ${it.dimmed}", contrast(it.dimmed, it.background) >= 4.5f)
                    if (!policy.allowsColor(ColorContent.CalendarItem)) {
                        val mark = it.marks.single()
                        assertTrue("$place: $mark", mark.red == mark.green && mark.green == mark.blue)
                    }
                }
            }
        }
    }

    private fun spoken(place: Place, shown: CalendarDay): Map<String, Any?> {
        part.value = { Shown(place) { BreuCalendarDay(shown, Modifier.width(44.dp)) } }
        compose.waitForIdle()
        // Nothing below the day has anything to say, not even its number as text.
        val day = compose.onNode(keyIsDefined(SemanticsProperties.ContentDescription))
        compose.onAllNodes(keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
        return day.fetchSemanticsNode().config.associate { it.key.name to it.value }
    }

    private fun assertSpoken(vararg expected: Pair<CalendarDay, String>) {
        compose.setContent { part.value() }
        for ((day, text) in expected) {
            for (place in places) {
                val says = mapOf(
                    SemanticsProperties.ContentDescription.name to listOf(text),
                    SemanticsProperties.Selected.name to day.isSelected
                )
                assertEquals("$place", says, spoken(place, day))
            }
        }
    }

    @Test
    fun screenReadersReadTheSameInEveryTheme() = assertSpoken(
        CalendarDay(date) to "Thursday, December 31, 2026, no items",
        CalendarDay(date, isToday = true, items = List(1) { null }) to "Thursday, December 31, 2026, today, 1 item",
        CalendarDay(date, isSelected = true, items = List(12) { null }) to "Thursday, December 31, 2026, 12 items",
        CalendarDay(date, isToday = true, isSelected = true) to "Thursday, December 31, 2026, today, no items",
        CalendarDay(date.plusDays(1), isInOtherMonth = true) to "Friday, January 1, 2027, no items"
    )

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h400dp-xhdpi")
    fun screenReadersReadItInPortuguese() = assertSpoken(
        CalendarDay(date, isToday = true) to "quinta-feira, 31 de dezembro de 2026, hoje, nenhum item",
        CalendarDay(date, items = List(1) { null }) to "quinta-feira, 31 de dezembro de 2026, 1 item",
        CalendarDay(date, items = List(2) { null }) to "quinta-feira, 31 de dezembro de 2026, 2 itens"
    )

    /** The items of the drawings, which are made up. */
    private val items = Color(0xFF3F78E0).let { blue ->
        val green = Color(0xFF34A06A)
        val purple = Color(0xFF8C5BD6)
        val orange = Color(0xFFE0782D)
        val red = Color(0xFFD0383F)
        val yellow = Color(0xFFD9A514)
        mapOf(
            1 to listOf(blue, blue), 3 to listOf(purple), 7 to listOf(red, red, green), 9 to listOf(red),
            11 to listOf(red, green), 14 to listOf(green), 16 to listOf(red, green), 18 to listOf(orange),
            22 to listOf(green), 25 to listOf(purple), 28 to listOf(blue, orange, yellow, yellow),
            30 to listOf(yellow), 31 to listOf(purple, orange), 32 to listOf(purple)
        )
    }

    /** The month of the drawings, with 31 selected, and then two more weeks: today is selected, or is in another month. */
    @Composable
    private fun Month() = Column {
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
                week.forEach { BreuCalendarDay(it, Modifier.weight(1f)) }
            }
        }
    }

    private fun capture(name: String, theme: Theme, version: String, states: List<ModuleState>) {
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
                            states.forEach { state -> BreuModuleFrame(state) { Month() } }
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

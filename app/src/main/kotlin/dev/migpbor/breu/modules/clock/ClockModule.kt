package dev.migpbor.breu.modules.clock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalMarksAbove
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTime
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.WideLine
import dev.migpbor.breu.ui.theme.numbersAreDrawn
import dev.migpbor.breu.ui.theme.tallestTime
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The time and the date, in the phone's language and 12 or 24 hour format. */
class ClockModule(clock: ClockSource) : BreuModule {
    override val id = "clock"
    override val name = R.string.clock
    override val description = R.string.clock_description
    override val settings = listOf(showDate)
    override val sizes = ModuleSizes(minimum = ModuleSize(6, ModuleWidth.Half), default = ModuleSize(6))
    override val permissions = emptySet<String>()

    @Composable
    override fun usefulHeight(settings: ModuleSettings): ((width: Int) -> Int)? {
        if (!numbersAreDrawn) return null
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val styles = BreuTheme.typography
        val locale = LocalConfiguration.current.locales[0]
        val date = (time.value() as? DataResult.Ok)?.value?.takeIf { settings[showDate] }?.toText(locale)?.date
        val tallest = tallestTime()
        return { width ->
            val below = date?.let {
                measurer.fitDate(it, styles, width).size.height +
                    with(density) { DateGap.roundToPx() }
            }
            ceil(tallest(width)).toInt() + (below ?: 0)
        }
    }

    private val time = LastKnown(clock.time)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // Null until the time is read. Stops listening while the module is not on screen.
        when (val current = time.value()) {
            null -> Loading(modifier)

            is DataResult.Ok -> if (numbersAreDrawn) {
                DrawnClock(current.value, settings[showDate], modifier)
            } else {
                Clock(current.value, settings[showDate], modifier)
            }

            DataResult.Missing, DataResult.Invalid -> Text(
                text = stringResource(R.string.clock_unreadable),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.padding(vertical = BreuTheme.spacing.small)
            )
        }
    }

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        stringResource(if (settings[showDate]) R.string.clock_with_date else R.string.clock_without_date)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val result = time.value()
        val locale = LocalConfiguration.current.locales[0]
        return when (val current = result) {
            null -> ModuleSummary.NameOnly

            is DataResult.Ok -> {
                val text = remember(current.value, locale) { current.value.toText(locale) }
                val date = text.shortDate.takeIf { settings[showDate] }
                ModuleSummary.Line(text.time, wide = WideLine(text.time, date, large = true))
            }

            DataResult.Missing, DataResult.Invalid -> ModuleSummary.Line(stringResource(R.string.clock_unreadable))
        }
    }

    companion object {
        val showDate =
            Setting.Toggle(key = "show_date", label = R.string.show_date, default = true, batteryImpact = false)
    }
}

/**
 * The time is as large as the module allows, and the date takes the space it needs first. What is left is above them, up
 * to a limit, so that they keep away from what is over the module and are not far from what is below it.
 */
@Composable
private fun Clock(time: ClockTime, showDate: Boolean, modifier: Modifier = Modifier) =
    BoxWithConstraints(modifier.padding(vertical = BreuTheme.spacing.small)) {
        val locale = LocalConfiguration.current.locales[0]
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val styles = BreuTheme.typography
        val gap = BreuTheme.spacing.small + BreuTheme.spacing.extraSmall
        val mostAbove = BreuTheme.spacing.medium
        val text = remember(time, locale) { time.toText(locale) }
        val date = remember(text.date, showDate, constraints, density, styles) {
            if (showDate) measurer.fitDate(text.date, styles, constraints.maxWidth) else null
        }
        val timeStyle = remember(text, date, constraints, density, styles, gap) {
            val dateHeight = with(density) { date?.let { it.size.height + gap.roundToPx() } ?: 0 }
            measurer.fitTime(
                text,
                styles,
                density,
                constraints.maxWidth,
                height = minOf(constraints.maxHeight - dateHeight, (constraints.maxHeight * DIGITS_SHARE).toInt())
            )
        }
        val above = with(density) {
            val content = timeStyle.digitsHeight(density) + (date?.let { it.size.height + gap.roundToPx() } ?: 0)
            (constraints.maxHeight - content).toDp().coerceIn(0.dp, mostAbove)
        }
        Column(modifier = Modifier.padding(top = above), verticalArrangement = Arrangement.spacedBy(gap)) {
            Text(
                text = text.styledTime(styles),
                style = timeStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.asTallAsDigits(timeStyle)
            )
            date?.let { Date(text.date, it) }
        }
    }

/** For a theme that draws the numbers itself, as wide as the module. The date takes the space it needs first. */
@Composable
private fun DrawnClock(time: ClockTime, showDate: Boolean, modifier: Modifier = Modifier) =
    BoxWithConstraints(modifier.padding(top = if (LocalMarksAbove.current) BreuTheme.spacing.small else 0.dp)) {
        val locale = LocalConfiguration.current.locales[0]
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val styles = BreuTheme.typography
        val text = remember(time, locale) { time.toText(locale) }
        val date = remember(text.date, showDate, constraints, density, styles) {
            if (showDate) measurer.fitDate(text.date, styles, constraints.maxWidth) else null
        }
        val left = with(density) { maxHeight - (date?.let { it.size.height.toDp() + DateGap } ?: 0.dp) }
        Column(verticalArrangement = Arrangement.spacedBy(DateGap)) {
            BreuTime(text.time, Modifier.heightIn(max = left.coerceAtLeast(0.dp)), text.dayPeriod)
            date?.let { Date(text.date, it) }
        }
    }

@Composable
private fun Date(date: String, layout: TextLayoutResult) = Text(
    text = date,
    style = layout.layoutInput.style,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = DATE_LINES,
    overflow = TextOverflow.Ellipsis
)

/** AM and PM are smaller than the digits, in the same proportion at every size. */
private fun ClockText.styledTime(styles: BreuTypography, prefix: String = "") = buildAnnotatedString {
    append(prefix + time)
    val small = SpanStyle(fontSize = (styles.bookTitle.fontSize.value / styles.clock.fontSize.value).em)
    addStyle(small, prefix.length + dayPeriod.first, prefix.length + dayPeriod.last + 1)
}

/** The style of the clock with the largest digits that fit in [width] and [height], in pixels. */
private fun TextMeasurer.fitTime(
    text: ClockText,
    styles: BreuTypography,
    density: Density,
    width: Int,
    height: Int
): TextStyle = with(density) {
    // An hour of one digit leaves room for the second one, so that the size does not change at ten.
    val missingDigits = "0".repeat((TIME_DIGITS - text.time.count(Char::isDigit)).coerceAtLeast(0))
    val widest = measure(text.styledTime(styles, prefix = missingDigits), styles.clock, softWrap = false).size.width
    val byWidth = styles.clock.fontSize.toPx() * width / widest
    val byHeight = height / DIGIT_HEIGHT
    val size = floor(minOf(byWidth, byHeight).toSp().value).coerceAtLeast(1f)
    styles.clock.copy(fontSize = size.sp, lineHeight = TextUnit.Unspecified)
}

/** The date in one line, or in two when it is too long. With large text it gets smaller before a word is broken. */
private fun TextMeasurer.fitDate(date: String, styles: BreuTypography, width: Int): TextLayoutResult {
    val largest = styles.body.fontSize.value
    val layouts = generateSequence(largest) { it - 1 }
        .takeWhile { it >= styles.caption.fontSize.value }
        .map { measure(date, styles.body.copy(fontSize = it.sp), constraints = Constraints(maxWidth = width)) }
    return layouts.firstOrNull { it.lineCount <= DATE_LINES && it.multiParagraph.minIntrinsicWidth <= width }
        ?: measure(
            date,
            styles.body.copy(fontSize = styles.caption.fontSize),
            overflow = TextOverflow.Ellipsis,
            maxLines = DATE_LINES,
            constraints = Constraints(maxWidth = width)
        )
}

/** Leaves out the empty space that the font has above and below the digits, so that they start where a cover does. */
private fun Modifier.asTallAsDigits(style: TextStyle) = layout { measurable, constraints ->
    val text = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = style.digitsHeight(this)
    layout(text.width, height) { text.place(0, height - text[FirstBaseline]) }
}

private fun TextStyle.digitsHeight(density: Density) = with(density) { (fontSize.toPx() * DIGIT_HEIGHT).roundToInt() }

/** How tall the digits of Literata are, compared with the size of the font. */
private const val DIGIT_HEIGHT = 0.76f

/** The most of the height that the digits take, so that they do not touch the edges of the module. */
private const val DIGITS_SHARE = 0.55f
private const val TIME_DIGITS = 4
private const val DATE_LINES = 2

/** Below numbers that the theme draws, as in docs/design/reticula/home. */
private val DateGap = 6.dp

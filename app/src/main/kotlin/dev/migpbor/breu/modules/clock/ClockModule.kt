package dev.migpbor.breu.modules.clock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The time and the date, in the phone's language and 12 or 24 hour format. */
class ClockModule(private val clock: ClockSource) : BreuModule {
    override val id = "clock"
    override val name = R.string.clock
    override val description = R.string.clock_description
    override val settings = listOf(showDate)
    override val sizes = ModuleSizes(minimum = ModuleSize(2), default = ModuleSize(2))
    override val permissions = emptySet<String>()

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // Null until the time is read. Stops listening while the launcher is not on screen.
        val result by clock.time.collectAsStateWithLifecycle(initialValue = null)
        when (val current = result) {
            null -> Unit

            is DataResult.Ok -> Clock(current.value, settings[showDate], modifier)

            DataResult.Missing, DataResult.Invalid -> Text(
                text = stringResource(R.string.clock_unreadable),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.padding(vertical = Spacing.small)
            )
        }
    }

    companion object {
        val showDate =
            Setting.Toggle(key = "show_date", label = R.string.show_date, default = true, batteryImpact = false)
    }
}

@Composable
private fun Clock(time: ClockTime, showDate: Boolean, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val text = remember(time, locale) { time.toText(locale) }
    Column(modifier = modifier) {
        // AM and PM are smaller, so that the time fits in one line.
        val dayPeriod = SpanStyle(fontSize = BreuTheme.typography.bookTitle.fontSize)
        val style = BreuTheme.typography.clock
        val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
        Text(
            text = buildAnnotatedString {
                append(text.time)
                addStyle(dayPeriod, text.dayPeriod.first, text.dayPeriod.last + 1)
            },
            style = style,
            maxLines = 1,
            // One line of text is as tall as its font, not its line height, which would leave too little for the date.
            modifier = Modifier.height(lineHeight).wrapContentHeight(unbounded = true)
        )
        if (showDate) {
            val dateStyle = BreuTheme.typography.articleTitle
            Text(
                text = text.date,
                style = dateStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // A second line would be cut, so a long date in large text gets a little smaller.
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = BreuTheme.typography.caption.fontSize,
                    maxFontSize = dateStyle.fontSize
                )
            )
        }
    }
}

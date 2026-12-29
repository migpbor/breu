package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuThemePreview
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.redrawsCovers
import dev.migpbor.breu.ui.theme.themeWithId

/**
 * The theme and its dark or paper version. A tap changes the whole launcher at once.
 *
 * @param themeId as it is saved. One that this version does not know is shown as the default theme, which is what the
 * launcher then draws.
 * @param coversInDots is only shown for a theme that draws covers in dots.
 */
@Composable
fun ThemeScreen(
    themeId: String,
    onThemeChange: (themeId: String) -> Unit,
    coversInDots: Boolean,
    onCoversInDotsChange: (Boolean) -> Unit,
    style: ThemeStyle,
    onStyleChange: (ThemeStyle) -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shown = themeWithId(themeId)
    ScreenFrame(saveFailures, modifier) { size ->
        val besidePreview = size.width / LocalDensity.current.fontScale >= RoomForTextBeside
        BackHandler(onBack = onClose)
        ScreenColumn {
            ScreenHeader(stringResource(R.string.theme), back = stringResource(R.string.appearance), onClose)
            Column(Modifier.selectableGroup()) {
                ThemeStyle.entries.forEach {
                    Option(
                        label = stringResource(it.label),
                        selected = it == style,
                        onSelect = { onStyleChange(it) },
                        // Light pixels cost battery on an OLED screen.
                        note = if (it == ThemeStyle.Light) stringResource(R.string.battery_note) else null
                    )
                }
            }
            Column(Modifier.selectableGroup()) {
                BuiltInThemes.forEach { theme ->
                    ThemeChoice(
                        theme = theme,
                        style = style,
                        chosen = theme.id == shown.id,
                        coversInDots = coversInDots,
                        textBeside = besidePreview,
                        onChoose = { onThemeChange(theme.id) }
                    )
                    if (theme.id == shown.id && theme.redrawsCovers) {
                        Toggle(stringResource(R.string.covers_in_dots), coversInDots, onCoversInDotsChange)
                    }
                }
            }
        }
    }
}

/** @param textBeside whether the name goes beside the preview, or else above it. */
@Composable
private fun ThemeChoice(
    theme: Theme,
    style: ThemeStyle,
    chosen: Boolean,
    coversInDots: Boolean,
    textBeside: Boolean,
    onChoose: () -> Unit
) {
    val space = BreuTheme.spacing
    val preview = @Composable {
        BreuThemePreview(theme, darkTheme = style == ThemeStyle.Dark, coversInDots = coversInDots)
    }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .choice(chosen, CheckboxKind.OneOfSeveral, onChoose)
                .padding(vertical = space.small),
        verticalArrangement = Arrangement.spacedBy(space.small)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BreuCheckbox(checked = chosen, kind = CheckboxKind.OneOfSeveral)
            if (textBeside) preview()
            Column {
                Text(text = stringResource(theme.label), style = BreuTheme.typography.body)
                // Its open slat has the light pixels of the other version.
                if (theme.id == Persiana.id) Note(stringResource(R.string.battery_note))
            }
        }
        if (!textBeside) preview()
    }
}

/** Of a built-in theme. */
internal val Theme.label: Int
    get() = when (id) {
        Reticula.id -> R.string.theme_reticula
        Persiana.id -> R.string.theme_persiana
        else -> R.string.theme_fresta
    }

internal val ThemeStyle.label: Int
    get() = when (this) {
        ThemeStyle.Dark -> R.string.theme_dark
        ThemeStyle.Light -> R.string.theme_light
    }

/** The width of a screen that has room for a preview and its text side by side, with text of the usual size. */
private val RoomForTextBeside = 340.dp

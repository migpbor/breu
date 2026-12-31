package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.start.FirstRunStep
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuThemePreview
import dev.migpbor.breu.ui.theme.themeWithId

/**
 * One [step] of the setup of a new install. What the user chooses is saved in the layout at once, as in the settings, so
 * leaving at any point keeps it.
 *
 * @param appStyles the choices of [FirstRunStep.Apps], and [colors] the ones of [FirstRunStep.Color], which know how apps
 * look. Each gets whether the names go beside the previews, or else above them.
 * @param onGoTo opens another step.
 * @param onFinish ends the setup, from its last step or before.
 */
@Composable
fun FirstRunScreen(
    step: FirstRunStep,
    layout: Layout,
    onChange: ((Layout) -> Layout) -> Unit,
    appStyles: @Composable (textBeside: Boolean) -> Unit,
    colors: @Composable (textBeside: Boolean) -> Unit,
    onGoTo: (FirstRunStep) -> Unit,
    onFinish: () -> Unit,
    saveFailures: Int,
    modifier: Modifier = Modifier
) = ScreenFrame(saveFailures, modifier) { size ->
    val previous = FirstRunStep.entries.getOrNull(step.ordinal - 1)
    val next = FirstRunStep.entries.getOrNull(step.ordinal + 1)
    BackHandler(enabled = previous != null) { previous?.let(onGoTo) }
    Column {
        Box(Modifier.weight(1f)) {
            ScreenColumn {
                if (previous == null) {
                    ScreenTitle(stringResource(step.title))
                    // Only here, so that both small pages of the next step fit on a phone.
                    Note(stringResource(R.string.first_run_note))
                } else {
                    ScreenHeader(stringResource(step.title), stringResource(R.string.back), { onGoTo(previous) })
                }
                val besidePreview = hasRoomBesidePreview(size.width)
                when (step) {
                    FirstRunStep.Theme -> ThemeChoices(
                        themeId = layout.themeId,
                        onThemeChange = { id -> onChange { it.copy(themeId = id) } },
                        style = layout.theme,
                        onStyleChange = { style -> onChange { it.copy(theme = style) } },
                        coversInDots = layout.coversInDots,
                        textBeside = besidePreview
                    )

                    FirstRunStep.Navigation -> NavigationChoices(
                        layout = layout,
                        onNavigationChange = { navigation -> onChange { it.copy(navigation = navigation) } },
                        textBeside = besidePreview
                    )

                    FirstRunStep.Apps -> appStyles(besidePreview)

                    FirstRunStep.Color -> colors(besidePreview)
                }
            }
        }
        // The pages come next, so it must be seen without scrolling.
        if (next == null) {
            Box(Modifier.padding(vertical = BreuTheme.spacing.medium)) {
                Note(stringResource(R.string.first_run_edit_hint))
            }
        }
        // Always on screen, because the choices may be longer than it.
        BreuDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Entry(stringResource(R.string.skip), onFinish, fillsWidth = false)
            Entry(
                label = stringResource(if (next == null) R.string.done else R.string.next),
                onClick = { if (next == null) onFinish() else onGoTo(next) },
                fillsWidth = false,
                strong = true
            )
        }
    }
}

/** Pages or tabs, each in the theme that the user chose. */
@Composable
private fun NavigationChoices(layout: Layout, onNavigationChange: (NavigationStyle) -> Unit, textBeside: Boolean) =
    Column(Modifier.selectableGroup()) {
        NavigationStyle.entries.forEach { navigation ->
            PreviewChoice(
                label = stringResource(navigation.label),
                chosen = navigation == layout.navigation,
                textBeside = textBeside,
                onChoose = { onNavigationChange(navigation) }
            ) {
                BreuThemePreview(
                    theme = themeWithId(layout.themeId),
                    darkTheme = layout.theme == ThemeStyle.Dark,
                    coversInDots = layout.coversInDots,
                    withTabs = navigation == NavigationStyle.Tabs
                )
            }
        }
    }

private val FirstRunStep.title: Int
    get() = when (this) {
        FirstRunStep.Theme -> R.string.first_run_theme
        FirstRunStep.Navigation -> R.string.first_run_navigation
        FirstRunStep.Apps -> R.string.first_run_apps
        FirstRunStep.Color -> R.string.first_run_color
    }

internal val NavigationStyle.label: Int
    get() = when (this) {
        NavigationStyle.Pages -> R.string.navigation_pages
        NavigationStyle.Tabs -> R.string.navigation_tabs
    }

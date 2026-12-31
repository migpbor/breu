package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.positionOf
import dev.migpbor.breu.core.nav.leastSpaces
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.theme.BreuPositionPreview
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.SamplePositions
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * Where the modules have their content, and how much space is between them and between their lines, in every theme. The
 * position of a module is one of its shared settings, so its own settings change the same saved answer.
 *
 * @param button the size of the shortcut button below the pages, which leaves them less room, or null while it is off.
 */
@Composable
fun PositionScreen(
    layout: Layout,
    registry: ModuleRegistry,
    button: ButtonSize?,
    onChange: (change: (Layout) -> Layout) -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) = ScreenFrame(saveFailures, modifier) { size ->
    BackHandler(onBack = onClose)
    val modules = registry.modulesThatMove()
    val fitting = leastSpaces(layout, registry, size, button)
    ScreenColumn {
        ScreenHeader(
            stringResource(R.string.position_and_space),
            back = stringResource(R.string.appearance),
            onBack = onClose
        )
        BreuPositionPreview(layout.samplePositions(registry), layout.spaces)
        modules.forEachIndexed { index, (module, position) ->
            Group(stringResource(module.name)) {
                ChoiceButtons(
                    position.options.map { option ->
                        Choice(stringResource(option.label), option.id == layout.shared[position]) {
                            onChange { it.copy(shared = it.shared.with(position, option.id)) }
                        }
                    },
                    if (index == 0) Modifier.mattersNow(MattersNow.Focus) else Modifier
                )
            }
        }
        Group(stringResource(R.string.space_between_modules)) {
            SpaceButtons(layout.moduleSpace) { choice -> onChange { it.copy(moduleSpace = choice) } }
            if (fitting.modules < layout.moduleSpace.factor) Note(stringResource(R.string.space_limited))
        }
        Group(stringResource(R.string.space_between_lines)) {
            SpaceButtons(layout.lineSpace) { choice -> onChange { it.copy(lineSpace = choice) } }
            if (fitting.lines < layout.lineSpace.factor) Note(stringResource(R.string.space_limited))
        }
    }
}

/** Some choices below their quiet [title]. */
@Composable
internal fun Group(title: String, content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)) {
        GroupTitle(title)
        content()
    }

@Composable
private fun SpaceButtons(chosen: SpaceChoice, onChoose: (SpaceChoice) -> Unit) = ChoiceButtons(
    SpaceChoice.entries.map { Choice(stringResource(it.label), it == chosen) { onChoose(it) } }
)

private val SpaceChoice.label: Int
    get() = when (this) {
        SpaceChoice.Tight -> R.string.space_tight
        SpaceChoice.AsTheme -> R.string.space_as_theme
        SpaceChoice.Loose -> R.string.space_loose
    }

/** In the order of the first page of a new install, and then any other. */
private fun ModuleRegistry.modulesThatMove(): List<Pair<BreuModule, Setting.Choice>> {
    val first = listOf(ModuleIds.CLOCK, ModuleIds.CURRENT_BOOK, ModuleIds.FAVORITES).mapNotNull(::find)
    return (first + (modules - first.toSet())).mapNotNull { module -> module.position?.let { module to it } }
}

/** Of the modules that a small sample of a page has. */
internal fun Layout.samplePositions(registry: ModuleRegistry) = SamplePositions(
    clock = positionIn(registry, ModuleIds.CLOCK),
    book = positionIn(registry, ModuleIds.CURRENT_BOOK),
    favorites = positionIn(registry, ModuleIds.FAVORITES)
)

private fun Layout.positionIn(registry: ModuleRegistry, moduleId: String): ContentPosition =
    registry.find(moduleId)?.position?.let(shared::positionOf) ?: ContentPosition.Left

/** Whether anything there is not as in the theme. */
internal fun Layout.hasOwnPositions(registry: ModuleRegistry): Boolean =
    moduleSpace != SpaceChoice.AsTheme || lineSpace != SpaceChoice.AsTheme ||
        registry.modulesThatMove().any { (_, position) -> shared[position] != position.default }

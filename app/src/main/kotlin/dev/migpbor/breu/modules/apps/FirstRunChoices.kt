package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.coloring
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.ui.settings.PreviewChoice
import dev.migpbor.breu.ui.theme.BreuAppsPreview
import dev.migpbor.breu.ui.theme.BreuThemePreview
import dev.migpbor.breu.ui.theme.SampleLook
import dev.migpbor.breu.ui.theme.SampleMark
import dev.migpbor.breu.ui.theme.themeWithId

/** The style of the favorites, for the setup of a new install. The parameters are those of [ColorChoices]. */
@Composable
fun AppStyleChoices(
    layout: Layout,
    registry: ModuleRegistry,
    onChange: ((Layout) -> Layout) -> Unit,
    textBeside: Boolean
) = Column(Modifier.selectableGroup()) {
    val chosen = AppStyle.chosenIn(layout)
    AppStyle.entries.forEach { style ->
        PreviewChoice(
            label = stringResource(style.label),
            chosen = style == chosen,
            textBeside = textBeside,
            onChoose = { onChange { it.choosingStyle(style, registry) } },
            note = if (style.isInColor) stringResource(R.string.battery_note) else null
        ) {
            BreuAppsPreview(
                theme = themeWithId(layout.themeId),
                darkTheme = layout.theme == ThemeStyle.Dark,
                mark = style.sampleMark,
                inColor = style.isInColor
            )
        }
    }
}

/**
 * Color or grayscale for everything that can have color, for the setup of a new install. Each small page has the apps as
 * they would be with that answer.
 *
 * @param onChange saves a change to the layout.
 * @param textBeside whether the names go beside the previews, or else above them.
 */
@Composable
fun ColorChoices(
    layout: Layout,
    registry: ModuleRegistry,
    onChange: ((Layout) -> Layout) -> Unit,
    textBeside: Boolean
) = Column(Modifier.selectableGroup()) {
    // What had color before the user chose grayscale here, so that choosing color again brings the same style back.
    var madeGray by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val inColorNow = remember(layout, registry) { layout.idsInColor(registry) }
    for (inColor in listOf(true, false)) {
        val style = remember(layout, registry, inColor, madeGray) {
            AppStyle.chosenIn(layout.choosingColor(inColor, registry, madeGray))
        }
        PreviewChoice(
            label = stringResource(if (inColor) R.string.first_run_in_color else R.string.first_run_in_gray),
            chosen = inColor == inColorNow.isNotEmpty(),
            textBeside = textBeside,
            onChoose = {
                if (!inColor && inColorNow.isNotEmpty()) madeGray = inColorNow
                val before = madeGray
                onChange { it.choosingColor(inColor, registry, before) }
            },
            note = if (inColor) stringResource(R.string.battery_note) else null
        ) {
            BreuThemePreview(
                theme = themeWithId(layout.themeId),
                darkTheme = layout.theme == ThemeStyle.Dark,
                coversInDots = layout.coversInDots,
                withTabs = layout.navigation == NavigationStyle.Tabs,
                look = SampleLook(style.sampleMark, appsInColor = style.isInColor, inColor = inColor)
            )
        }
    }
}

private fun Layout.idsInColor(registry: ModuleRegistry): List<String> =
    colors(registry).filter { it.color.isOn }.map { it.placed.instance.id }

/**
 * All the favorites in this [style]. One in color while everything is gray turns every color on, because otherwise this
 * answer and the one about color would disagree.
 */
internal fun Layout.choosingStyle(style: AppStyle, registry: ModuleRegistry): Layout {
    val styled = instances.filter { it.moduleId == ModuleIds.FAVORITES && AppStyle.of(it.settings) != style }
        .fold(this) { layout, favorites ->
            layout.configuring(favorites.id) { it.with(AppStyle.setting, style.id) }
        }
    val turnsColorOn = style.isInColor && idsInColor(registry).isEmpty()
    return if (turnsColorOn) styled.coloring(instances.map { it.id }, on = true, registry) else styled
}

/**
 * Everything that can have color with or without it. Changes nothing when that is already the answer: with color, the
 * apps may still be gray, as their style says.
 *
 * @param madeGray the modules that choosing grayscale took the color from, which get it back. Without them, as after a
 * restart, the apps keep the gray style that they have now.
 */
internal fun Layout.choosingColor(
    inColor: Boolean,
    registry: ModuleRegistry,
    madeGray: List<String> = emptyList()
): Layout {
    val now = idsInColor(registry)
    return when {
        inColor == now.isNotEmpty() -> this

        !inColor -> coloring(now, on = false, registry)

        else -> {
            val others = instances.filter { it.moduleId != ModuleIds.FAVORITES }.map { it.id }
            coloring(madeGray.ifEmpty { others }, on = true, registry)
        }
    }
}

internal val AppStyle.sampleMark: SampleMark
    get() = when {
        hasIcon -> SampleMark.Icon
        hasMarker -> SampleMark.Marker
        else -> SampleMark.None
    }

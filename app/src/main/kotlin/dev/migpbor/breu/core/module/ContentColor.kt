package dev.migpbor.breu.core.module

import androidx.annotation.StringRes

/**
 * The color of what one module shows, which its settings turn on and off.
 *
 * @param label what has the color, such as the covers of the recent books.
 * @param turned the settings of the module with the color on or off.
 */
class ContentColor(@param:StringRes val label: Int, val isOn: Boolean, val turned: (on: Boolean) -> ModuleSettings) {
    /** For a module with one setting that is on or off. */
    constructor(@StringRes label: Int, setting: Setting.Toggle, settings: ModuleSettings) :
        this(label, settings[setting], { settings.with(setting, it) })
}

/** @param pageIndex where the page of the module is among the pages of the layout. */
class PlacedColor(val placed: PlacedModule, val pageIndex: Int, val color: ContentColor)

/** Every module with something that can have color, in the order of the pages. */
fun Layout.colors(registry: ModuleRegistry): List<PlacedColor> = pages.flatMapIndexed { index, page ->
    registry.resolve(page).mapNotNull { placed ->
        placed.module.colorOf(placed.instance.settings)?.let { PlacedColor(placed, index, it) }
    }
}

/** Turns the color of these modules on or off. A module that is gone, or that has nothing in color now, stays as it is. */
fun Layout.coloring(instanceIds: Collection<String>, on: Boolean, registry: ModuleRegistry): Layout =
    colors(registry).filter { it.placed.instance.id in instanceIds }
        .fold(this) { layout, item -> layout.configuring(item.placed.instance.id) { item.color.turned(on) } }

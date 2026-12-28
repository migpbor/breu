package dev.migpbor.breu.modules.apps

import androidx.annotation.StringRes
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Setting

/** How an app looks in a list. The [id] is saved in the layout, so it must never change once released. */
enum class AppStyle(val id: String, @get:StringRes val label: Int) {
    ColorIcons("color_icons", R.string.app_style_color_icons),
    GrayIcons("gray_icons", R.string.app_style_gray_icons),
    TextOnly("text", R.string.app_style_text),

    /** With the marker that [AppMarkerChoice] says. Its id is from when that was always a dot. */
    Dots("dots", R.string.app_style_dots),
    GrayDots("gray_dots", R.string.app_style_gray_dots);

    /** Whether an app can be told apart without its name. */
    val hasIcon: Boolean
        get() = this == ColorIcons || this == GrayIcons

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val setting = Setting.Choice(
            key = "style",
            label = R.string.app_style,
            default = ColorIcons.id,
            batteryImpact = true,
            options = entries.map { Setting.Option(it.id, it.label) }
        )

        fun of(id: String): AppStyle = entries.first { it.id == id }

        /** For apps that show outside a module: the style of the first app list, or else of the first favorites. */
        fun chosenIn(layout: Layout): AppStyle {
            val module = listOf(ModuleIds.APP_LIST, ModuleIds.FAVORITES)
                .firstNotNullOfOrNull { id -> layout.instances.find { it.moduleId == id } }
            return of((module?.settings ?: ModuleSettings())[setting])
        }
    }
}

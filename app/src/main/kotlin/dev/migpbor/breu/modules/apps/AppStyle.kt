package dev.migpbor.breu.modules.apps

import androidx.annotation.StringRes
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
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

    /** Whether the choice of a marker changes anything. */
    val hasMarker: Boolean
        get() = this == Dots || this == GrayDots

    val isInColor: Boolean
        get() = this == ColorIcons || this == Dots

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

        fun of(settings: ModuleSettings): AppStyle = of(settings[setting])

        /** For the modules whose only setting without effect is the marker, in a style that has none. */
        fun hasEffect(setting: Setting<*>, settings: ModuleSettings): Boolean =
            setting.key != AppMarkerChoice.setting.key || of(settings).hasMarker

        /**
         * The module whose style the apps outside a module have, as in the search and the list of the letters: the first
         * app list, or else the first favorites.
         */
        fun deciderIn(layout: Layout): ModuleInstance? = listOf(ModuleIds.APP_LIST, ModuleIds.FAVORITES)
            .firstNotNullOfOrNull { id -> layout.instances.find { it.moduleId == id } }

        fun chosenIn(layout: Layout): AppStyle = of(deciderIn(layout)?.settings ?: ModuleSettings())

        /** @param icons what has the color in a style with icons, and [markers] in one with markers. */
        fun colorIn(settings: ModuleSettings, @StringRes icons: Int, @StringRes markers: Int): ContentColor? {
            fun color(label: Int, inColor: AppStyle, inGray: AppStyle) =
                ContentColor(label, isOn = of(settings) == inColor) { on ->
                    settings.with(setting, (if (on) inColor else inGray).id)
                }
            return when (of(settings)) {
                ColorIcons, GrayIcons -> color(icons, ColorIcons, GrayIcons)
                Dots, GrayDots -> color(markers, Dots, GrayDots)
                TextOnly -> null
            }
        }
    }
}

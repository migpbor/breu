package dev.migpbor.breu.modules.apps

import androidx.annotation.StringRes
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Setting

/** How an app looks in a list. The [id] is saved in the layout, so it must never change once released. */
enum class AppStyle(val id: String, @get:StringRes val label: Int) {
    ColorIcons("color_icons", R.string.app_style_color_icons),
    GrayIcons("gray_icons", R.string.app_style_gray_icons),
    TextOnly("text", R.string.app_style_text),
    Dots("dots", R.string.app_style_dots),
    GrayDots("gray_dots", R.string.app_style_gray_dots);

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
    }
}

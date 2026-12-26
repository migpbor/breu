package dev.migpbor.breu.modules.widget

import androidx.annotation.StringRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Setting

/** How tall a slot is. The [id] is saved in the layout, so it must never change once released. */
enum class WidgetHeight(val id: String, @get:StringRes val label: Int, val height: Dp) {
    Small(id = "small", R.string.widget_height_small, 96.dp),
    Medium(id = "medium", R.string.widget_height_medium, 160.dp),
    Large(id = "large", R.string.widget_height_large, 320.dp);

    companion object {
        val setting = Setting.Choice(
            key = "height",
            label = R.string.widget_height,
            default = Medium.id,
            batteryImpact = false,
            options = entries.map { Setting.Option(it.id, it.label) }
        )

        fun of(id: String): WidgetHeight = entries.first { it.id == id }
    }
}

package dev.migpbor.breu.modules.apps

import androidx.annotation.StringRes
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.Setting

/**
 * The marker beside the names of the apps, in the styles that have one. It is one choice for the app list, the
 * favorites, the search and the alphabet index. The [id] is saved in the layout, so it must never change once released.
 */
enum class AppMarkerChoice(val id: String, @get:StringRes val label: Int) {
    OfTheTheme("theme", R.string.app_marker_theme),
    Slit("slit", R.string.app_marker_slit),
    Beam("beam", R.string.app_marker_beam),
    Diamond("diamond", R.string.app_marker_diamond),
    Square("square", R.string.app_marker_square),
    Dot("dot", R.string.app_marker_dot);

    companion object {
        val setting = Setting.Choice(
            key = "app_marker",
            label = R.string.app_marker,
            default = OfTheTheme.id,
            batteryImpact = false,
            options = entries.map { Setting.Option(it.id, it.label) },
            note = R.string.app_marker_note
        )

        /** The id of the variant to draw, or null for the one of the theme. */
        fun chosenIn(layout: Layout): String? = layout.shared[setting].takeUnless { it == OfTheTheme.id }
    }
}

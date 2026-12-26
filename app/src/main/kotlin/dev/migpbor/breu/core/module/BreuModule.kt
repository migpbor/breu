package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** One feature on screen. The user places it on a page, as many times as they want. */
interface BreuModule {
    /** Saved in the layout, so it must never change once released. */
    val id: String

    @get:StringRes
    val name: Int

    /** One short line for the list where the user picks a module. */
    @get:StringRes
    val description: Int

    val settings: List<Setting<*>>

    /** Android runtime permissions, requested when the user adds the module. */
    val permissions: Set<String>

    /**
     * The user pressed Home with the launcher on screen. The first page may have been open already, so a module that
     * keeps something the user typed drops it here.
     */
    fun onHome() = Unit

    /**
     * Renders the module inside the space its page gives. The height is always limited, so a module that can grow
     * past it must scroll by itself.
     */
    @Composable
    fun Content(settings: ModuleSettings, modifier: Modifier)
}

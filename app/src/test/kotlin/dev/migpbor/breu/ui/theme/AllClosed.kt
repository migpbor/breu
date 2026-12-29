package dev.migpbor.breu.ui.theme

import dev.migpbor.breu.core.module.BreuModule

/** Closes every module that can close, so that a test sees the closed lines. */
object AllClosed : PageArrangementVariant {
    override val id = "all_closed"

    override fun open(modules: List<ArrangedModule>, opened: String?) = emptySet<String>()

    val theme = DefaultTheme.copy(id = id, slots = DefaultTheme.slots.copy(pageArrangement = id))
    val registry = BuiltInSlots.copy(pageArrangement = BuiltInSlots.pageArrangement + this)
}

/**
 * The same module, as if it could close. Every module has a closed line, also one that never closes on a page, so that
 * the line is ready if that changes.
 */
fun BreuModule.thatCanClose(): BreuModule = CanClose(this)

private class CanClose(module: BreuModule) : BreuModule by module {
    override val neverCloses = false
}

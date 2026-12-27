package dev.migpbor.breu.ui.theme

/** Closes every module that can close, so that a test sees the closed lines. */
object AllClosed : PageArrangementVariant {
    override val id = "all_closed"

    override fun open(modules: List<ArrangedModule>, opened: String?) = emptySet<String>()

    val theme = DefaultTheme.copy(id = id, slots = DefaultTheme.slots.copy(pageArrangement = id))
    val registry = BuiltInSlots.copy(pageArrangement = BuiltInSlots.pageArrangement + this)
}

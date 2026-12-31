package dev.migpbor.breu.core.module

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.export.LayoutToImport
import kotlinx.serialization.Serializable

/**
 * The last import that can still be undone. The modules of [before] count as still in the layout until another import
 * takes its place, so they keep what they hold of the system, such as a widget.
 */
@Serializable
data class Imported(
    /** Tells this import from every other one. The data outside the layout is kept with the same key. */
    val key: String,
    /** The whole layout from before, or null when the import had none and changed nothing in it. */
    val before: Layout? = null
)

/**
 * Puts the layout [file], or nothing when it is null, in the place of this one, which is kept for [undoingImport]. What
 * was kept for an older import and for the undo of a removal ends here.
 */
fun Layout.importing(file: Layout?, key: String): Layout {
    if (file == null) return copy(imported = Imported(key))
    // As in every layout, no two modules may share an id, and one that gets the id of another would not be cleaned up.
    val taken = keptInstances.map { it.id }.toMutableSet()
    val numbers = mutableMapOf<String, Int>()
    fun newId(moduleId: String): String {
        while (true) {
            val number = (numbers[moduleId] ?: 0) + 1
            numbers[moduleId] = number
            val id = "${moduleId}_$number"
            if (taken.add(id)) return id
        }
    }
    return file.copy(
        pages = file.pages.map { page ->
            page.copy(modules = page.modules.map { it.copy(id = newId(it.moduleId)) })
        },
        imported = Imported(key, copy(removed = null, imported = null))
    )
}

/** Brings back all of the layout from before the import with this [key]. What changed since then is lost. */
fun Layout.undoingImport(key: String): Layout {
    val imported = imported?.takeIf { it.key == key } ?: return this
    return imported.before ?: copy(imported = null)
}

/** The layout of the app for an import. */
class LayoutImport(private val store: LayoutStore, private val registry: () -> ModuleRegistry) : LayoutToImport {
    override fun pagesIn(saved: String): Int? = read(saved)?.pages?.size

    override suspend fun importKey(): DataResult<String> {
        val layout = store.saved() ?: return DataResult.Invalid
        return layout.imported?.let { DataResult.Ok(it.key) } ?: DataResult.Missing
    }

    override suspend fun replace(saved: String?, key: String): Boolean {
        val file = saved?.let { read(it) ?: return false }
        return save { it.importing(file, key) }
    }

    override suspend fun putBack(key: String): Boolean = save { it.undoingImport(key) }

    private suspend fun save(change: (Layout) -> Layout) = LayoutEditor(store, registry()).update(change) != null

    /** Null when [saved] is no layout that Breu can show. */
    private fun read(saved: String): Layout? {
        val layout = try {
            Layout.fromJson(saved)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val ids = layout.pages.map { it.id }
        // Breu never saves a layout without pages, nor two pages with one id.
        if (ids.isEmpty() || ids.distinct() != ids) return null
        return layout.migrated().onlyForAnyPhone(registry())
    }
}

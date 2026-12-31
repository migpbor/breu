package dev.migpbor.breu.core.module

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The text of this layout for a file that leaves the phone, with only what [onlyForAnyPhone] leaves. */
fun Layout.toExport(registry: ModuleRegistry): String {
    val fields = Json.parseToJsonElement(onlyForAnyPhone(registry).toJson()).jsonObject
    return JsonObject(fields - setOf("previous", "removed", "imported")).toString()
}

/**
 * This layout without the answers of a setup, such as the id of a widget, which are valid only on one phone, and without
 * what is kept only to undo something. A module that this version does not know has no settings, because nobody can tell
 * which of them are answers.
 */
internal fun Layout.onlyForAnyPhone(registry: ModuleRegistry): Layout = copy(
    version = maxOf(version, Layout.CURRENT_VERSION),
    pages = pages.map { page ->
        page.copy(
            modules = page.modules.map { instance ->
                val module = registry.find(instance.moduleId)
                val settings = module?.let { instance.settings.without(it.setup?.answers.orEmpty()) }
                instance.copy(settings = settings ?: ModuleSettings())
            }
        )
    },
    previous = null,
    removed = null,
    imported = null
)

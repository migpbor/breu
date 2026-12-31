package dev.migpbor.breu.core.module

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * The text of this layout for a file that leaves the phone. It has no answers of a setup, such as the id of a widget,
 * which are valid only here, and nothing that is kept only to undo something. A module that this version does not know
 * has no settings, because nobody can tell which of them are answers.
 */
fun Layout.toExport(registry: ModuleRegistry): String {
    val exported = copy(
        version = maxOf(version, Layout.CURRENT_VERSION),
        pages = pages.map { page ->
            page.copy(
                modules = page.modules.map { instance ->
                    val module = registry.find(instance.moduleId)
                    val settings = module?.let { instance.settings.without(it.setup?.answers.orEmpty()) }
                    instance.copy(settings = settings ?: ModuleSettings())
                }
            )
        }
    )
    val fields = Json.parseToJsonElement(exported.toJson()).jsonObject
    return JsonObject(fields - setOf("previous", "removed")).toString()
}

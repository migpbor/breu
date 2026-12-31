package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** A value that a module instance keeps in the layout. */
sealed interface SavedValue<T> {
    /** Saved in the layout, so it must never change once released. */
    val key: String

    val default: T

    /** The saved value, or null when it is not valid. */
    fun decode(json: JsonElement): T?

    fun encode(value: T): JsonElement
}

/** What a module's setup saves. Null until the setup is done. The settings screen does not show it. */
data class SetupAnswer(override val key: String) : SavedValue<String?> {
    override val default = null

    override fun decode(json: JsonElement): String? = json.asText()

    override fun encode(value: String?): JsonElement = value.asJson()
}

/**
 * What the user chose on the page itself among things that only the content of the module knows, such as the tags of the
 * books. Null until then. The settings screen cannot list them, so it does not show it.
 */
data class ChoiceOnPage(override val key: String) : SavedValue<String?> {
    override val default = null

    override fun decode(json: JsonElement): String? = json.asText()

    override fun encode(value: String?): JsonElement = value.asJson()
}

private fun JsonElement.asText(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun String?.asJson(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

/** One entry of a module's settings schema. */
sealed interface Setting<T> : SavedValue<T> {
    @get:StringRes
    val label: Int

    /** True when the setting can raise battery use, so the settings screen shows the battery note. */
    val batteryImpact: Boolean

    data class Toggle(
        override val key: String,
        @get:StringRes override val label: Int,
        override val default: Boolean,
        override val batteryImpact: Boolean
    ) : Setting<Boolean> {
        override fun decode(json: JsonElement): Boolean? =
            (json as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

        override fun encode(value: Boolean): JsonElement = JsonPrimitive(value)
    }

    /** One value out of [options], identified by its id. */
    data class Choice(
        override val key: String,
        @get:StringRes override val label: Int,
        override val default: String,
        override val batteryImpact: Boolean,
        val options: List<Option>,
        /** One line that says where the choice counts, or null. */
        @get:StringRes val note: Int? = null,
        /** Where each change also saves the option from before it, or null for a choice that does not need it. */
        val before: ChoiceOnPage? = null
    ) : Setting<String> {
        init {
            require(options.any { it.id == default }) { "The default of $key is not one of its options" }
        }

        override fun decode(json: JsonElement): String? =
            (json as? JsonPrimitive)?.content?.takeIf { id -> options.any { it.id == id } }

        override fun encode(value: String): JsonElement = JsonPrimitive(value)
    }

    data class Option(val id: String, @get:StringRes val label: Int)
}

/**
 * Saves a change to the settings of the module instance being drawn, for a choice that the user can also make on the
 * page. The page provides it, and draws the module again with the new settings.
 */
val LocalChangeSettings = staticCompositionLocalOf<(change: (ModuleSettings) -> ModuleSettings) -> Unit> { {} }

/** The values the user changed in one module instance, and the answers of its setup. Anything missing or invalid reads as its default. */
@Serializable
@JvmInline
value class ModuleSettings(private val values: Map<String, JsonElement> = emptyMap()) {
    operator fun <T> get(saved: SavedValue<T>): T = values[saved.key]?.let(saved::decode) ?: saved.default

    fun <T> with(saved: SavedValue<T>, value: T): ModuleSettings =
        ModuleSettings(values + optionBefore(saved, value) + (saved.key to saved.encode(value)))

    private fun <T> optionBefore(saved: SavedValue<T>, value: T): Map<String, JsonElement> {
        val before = (saved as? Setting.Choice)?.before
        return if (before == null || get(saved) == value) emptyMap() else mapOf(before.key to before.encode(get(saved)))
    }

    /** For a migration: keeps the saved value when there is one. */
    internal fun withDefault(key: String, value: JsonElement) = ModuleSettings(mapOf(key to value) + values)

    /**
     * For a migration: without the setting [old], and with [new] in its place when it was [oldValue]. Keeps the saved
     * value of [new] when there is one.
     */
    internal fun replacing(old: String, oldValue: JsonElement, new: String, newValue: JsonElement): ModuleSettings {
        val kept = ModuleSettings(values - old)
        return if (values[old] == oldValue) kept.withDefault(new, newValue) else kept
    }

    internal fun without(answers: List<SetupAnswer>) = ModuleSettings(values - answers.map { it.key }.toSet())

    /** Replaces only the [answers] that [from] has. */
    internal fun withAnswers(answers: List<SetupAnswer>, from: ModuleSettings): ModuleSettings {
        val keys = answers.map { it.key }.toSet()
        return ModuleSettings(values + from.values.filterKeys { it in keys })
    }
}

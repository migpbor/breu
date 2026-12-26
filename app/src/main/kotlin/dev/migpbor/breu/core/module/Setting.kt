package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** One entry of a module's settings schema. */
sealed interface Setting<T> {
    /** Saved in the layout, so it must never change once released. */
    val key: String

    @get:StringRes
    val label: Int

    val default: T

    /** True when the setting can raise battery use, so the settings screen shows the battery note. */
    val batteryImpact: Boolean

    /** The saved value, or null when it is not valid for this setting. */
    fun decode(json: JsonElement): T?

    fun encode(value: T): JsonElement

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
        val options: List<Option>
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

/** The values the user changed in one module instance. Anything missing or invalid reads as its default. */
@Serializable
@JvmInline
value class ModuleSettings(private val values: Map<String, JsonElement> = emptyMap()) {
    operator fun <T> get(setting: Setting<T>): T = values[setting.key]?.let(setting::decode) ?: setting.default

    fun <T> with(setting: Setting<T>, value: T): ModuleSettings =
        ModuleSettings(values + (setting.key to setting.encode(value)))
}

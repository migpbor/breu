package dev.migpbor.breu.core.module

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModuleSettingsTest {
    private val toggle = Setting.Toggle(key = "live", label = 0, default = true, batteryImpact = true)
    private val choice =
        Setting.Choice(
            key = "style",
            label = 0,
            default = "text",
            batteryImpact = false,
            options = listOf(Setting.Option("text", 0), Setting.Option("icons", 0))
        )

    @Test
    fun missingValuesReadAsTheDefault() {
        assertEquals(true, ModuleSettings()[toggle])
        assertEquals("text", ModuleSettings()[choice])
    }

    @Test
    fun invalidValuesReadAsTheDefault() {
        listOf(JsonPrimitive("gone"), JsonPrimitive(3), JsonNull, JsonObject(emptyMap())).forEach { value ->
            val settings = ModuleSettings(mapOf("live" to value, "style" to value))
            assertEquals(true, settings[toggle])
            assertEquals("text", settings[choice])
        }
    }

    @Test
    fun changedValuesAreReadBack() {
        val settings = ModuleSettings().with(toggle, false).with(choice, "icons")
        assertEquals(false, settings[toggle])
        assertEquals("icons", settings[choice])
    }

    @Test
    fun schemaTellsWhichSettingsCostBattery() {
        val schema: List<Setting<*>> = listOf(toggle, choice)
        assertEquals(listOf("live"), schema.filter { it.batteryImpact }.map { it.key })
    }

    @Test
    fun choiceDefaultMustBeAnOption() {
        assertThrows(IllegalArgumentException::class.java) { choice.copy(default = "gone") }
    }
}

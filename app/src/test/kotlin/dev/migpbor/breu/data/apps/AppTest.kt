package dev.migpbor.breu.data.apps

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AppTest {
    private val systemLocale = Locale.getDefault()

    @Before
    fun usePortuguese() = Locale.setDefault(Locale.forLanguageTag("pt-BR"))

    @After
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun sorted(vararg labels: String) =
        labels.mapIndexed { i, label -> App("app$i", "Main", label) }.sortedByLabel().map { it.label }

    @Test
    fun sortsByLabelIgnoringCase() =
        assertEquals(listOf("banco", "Camera", "maps", "Zoom"), sorted("Zoom", "maps", "banco", "Camera"))

    @Test
    fun accentsDoNotMoveAnAppToTheEnd() = assertEquals(
        listOf("Agenda", "Água", "Banco", "Câmera", "Casa", "Época", "Fotos"),
        sorted("Fotos", "Época", "Casa", "Câmera", "Banco", "Água", "Agenda")
    )

    @Test
    fun appsWithTheSameLabelAreAllKeptInAFixedOrder() {
        val expected = listOf(
            App("com.a", "First", "Clock"),
            App("com.a", "Second", "Clock"),
            App("com.b", "First", "Clock"),
            App("com.a", "Other", "Notes")
        )

        assertEquals(expected, expected.reversed().sortedByLabel())
        assertEquals(expected, expected.shuffled().sortedByLabel())
    }
}

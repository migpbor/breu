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

    private fun initials(vararg labels: String) =
        labels.map { App(it, "Main", it) }.sortedByLabel().byInitial().map { group ->
            group.initial to group.apps.map { it.label }
        }

    @Test
    fun accentsAndCaseShareTheLetter() = assertEquals(
        listOf(
            "A" to listOf("Agenda", "Água"),
            "B" to listOf("banco"),
            "C" to listOf("Câmera", "Çelik"),
            "E" to listOf("Época")
        ),
        initials("Época", "Çelik", "banco", "Água", "Câmera", "Agenda")
    )

    @Test
    fun numbersAndSymbolsShareTheFirstGroup() {
        val groups = initials("Zoom", "99", "+Milionária", "1Password", "Agenda", " ", "")
        assertEquals(listOf(OTHER_INITIALS, "A", "Z"), groups.map { it.first })
        assertEquals(setOf("99", "+Milionária", "1Password", " ", ""), groups.first().second.toSet())
    }

    @Test
    fun otherAlphabetsKeepTheirLetters() = assertEquals(
        listOf("A" to listOf("Agenda"), "Я" to listOf("яндекс"), "\uD801\uDC00" to listOf("\uD801\uDC28")),
        initials("\uD801\uDC28", "яндекс", "Agenda")
    )

    private fun matching(query: String) = listOf("Agenda", "Água", "CÂMERA", "İstanbul", "Maçã").map {
        App(it, "Main", it)
    }.matching(query).map { it.label }

    @Test
    fun matchingIgnoresCaseAndAccentsOnBothSides() {
        assertEquals(listOf("Água"), matching("agua"))
        assertEquals(listOf("Água"), matching("ÁGUA"))
        assertEquals(listOf("CÂMERA"), matching("câmera"))
        assertEquals(listOf("Agenda"), matching("àgên"))
        assertEquals(listOf("Maçã"), matching("maca"))
        assertEquals(listOf("İstanbul"), matching("ist"))
        assertEquals(listOf("Água"), matching("a\u0301gua"))
    }

    @Test
    fun startOfTheNameComesFirstThenStartOfAWordThenTheRest() {
        val labels = listOf("Bumper", "Google Maps", "Maçã", "Open-Map", "Roadmap: map", "Zmap", "mapas")
        val found = labels.map { App(it, "Main", it) }.matching("MÁ").map { it.label }
        assertEquals(listOf("Maçã", "mapas", "Google Maps", "Open-Map", "Roadmap: map", "Zmap"), found)
    }

    @Test
    fun matchingLooksAnywhereInTheLabelAndKeepsTheOrder() {
        assertEquals(listOf("Agenda", "Água"), matching("ag"))
        assertEquals(listOf("CÂMERA"), matching("mera"))
    }

    @Test
    fun blankQueryMatchesEverythingAndSpacesAroundItDoNotCount() {
        assertEquals(5, matching("  ").size)
        assertEquals(listOf("Água"), matching(" agua "))
        assertEquals(emptyList<String>(), matching("xyz"))
    }
}

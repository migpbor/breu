package dev.migpbor.breu.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class SameNameTest {
    private fun details(vararg packages: String) =
        packages.map { App(it, "$it.Main", "Clock") }.tellingApartSameNames().map { it.detail }

    @Test
    fun onlyAppsWithTheSameNameHaveASecondText() {
        val apps = listOf("Clock", "Clocks", "clock ", "Notes").mapIndexed { i, label -> App("com.a$i", "Main", label) }
        assertEquals(listOf("A0", null, "A2", null), apps.tellingApartSameNames().map { it.detail })
    }

    @Test
    fun itIsWhoMadeTheApp() {
        assertEquals(
            listOf("Azure", "Google"),
            details("com.azure.authenticator", "com.google.android.apps.authenticator2")
        )
        assertEquals(listOf("Samsung", "Google"), details("com.sec.android.app.clock", "com.google.android.deskclock"))
        assertEquals(listOf("Itau", "Caixa", "Bbc"), details("br.com.itau", "br.gov.caixa.tem", "uk.co.bbc.iplayer"))
        assertEquals(listOf("Someone", "Clock"), details("io.github.someone.clock", "clock"))
    }

    @Test
    fun fromTheSameMakerItIsThePartOfThePackageThatDiffers() {
        assertEquals(listOf("reader", "reader.beta"), details("com.maker.reader", "com.maker.reader.beta"))
        assertEquals(
            listOf("android.clock", "app.clock", "Other"),
            details("com.maker.android.clock", "com.maker.app.clock", "com.other.clock")
        )
    }

    @Test
    fun fromTheSameAppItIsTheEntry() {
        val entries = listOf("com.a.Main", "com.a.Second").map { App("com.a", it, "Clock") }
        assertEquals(listOf("Main", "Second"), entries.tellingApartSameNames().map { it.detail })
        val lite = App("com.a.lite", "com.a.Main", "Clock")
        assertEquals(
            listOf("Main", "Second", "Lite"),
            (entries + App("org.lite", "Main", "Clock")).tellingApartSameNames().map { it.detail }
        )
        assertEquals(3, (entries + lite).tellingApartSameNames().map { it.detail }.toSet().size)
    }
}

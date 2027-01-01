package dev.migpbor.breu.data.themes

import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.CustomThemeFormat
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.copyNamed
import dev.migpbor.breu.ui.theme.shown
import dev.migpbor.breu.ui.theme.toJson
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

@RunWith(AndroidJUnit4::class)
class ThemesSourceTest {
    @get:Rule
    val breu = TemporaryFolder()

    private val folder
        get() = File(breu.root, "themes")
    private val night = DefaultTheme.copy(
        id = "night",
        name = "Noite",
        spacing = DefaultTheme.spacing.copy(medium = 12.dp)
    )
    private val day = night.copy(id = "day", name = "Dia")

    /** As the next process has it. */
    private fun source() = ThemesSource(folder, CustomThemeFormat, Dispatchers.IO)

    private fun put(name: String, text: String) {
        folder.mkdirs()
        File(folder, name).writeText(text)
    }

    private val files
        get() = folder.list().orEmpty().sorted()

    private suspend fun ThemesSource<Theme>.byId() = all.first().associate { it.id to it.theme }

    @Test
    fun aCopyOfEachBuiltInThemeHasAllOfItsDataAfterARestart() = runBlocking {
        val copies = BuiltInThemes.map { it.copyNamed("Copy of ${it.id}") }
        copies.forEach { assertTrue(source().save(it)) }
        for ((original, copy) in BuiltInThemes zip copies) {
            assertNotEquals(original.id, copy.id)
            val read = source().shown(copy.id).first()
            assertEquals("Copy of ${original.id}", read.name)
            assertEquals(original, read.copy(id = original.id, name = null))
        }
        assertEquals(copies.associate { it.id to DataResult.Ok(it) }, source().byId())
    }

    @Test
    fun whatCannotBeDrawnIsReportedAndStopsNoOther() = runBlocking {
        val red = night.toJson().replace("#B3B3B3", "#FF0000")
        assertNotEquals(night.toJson(), red)
        val bad = mapOf(
            "cut" to night.copy(id = "cut").toJson().dropLast(9),
            "empty" to "",
            "red" to red.replace("\"night\"", "\"red\""),
            "unnamed" to night.copy(id = "unnamed", name = null).toJson(),
            "of-another" to night.toJson(),
            "fresta" to night.copy(id = "fresta").toJson()
        )
        bad.forEach { (id, text) -> put("$id.json", text) }
        put("night.json", night.toJson())
        assertEquals(bad.mapValues { DataResult.Invalid } + ("night" to DataResult.Ok(night)), source().byId())
        source().all.first()
        bad.forEach { (id, text) ->
            assertEquals(id, text, File(folder, "$id.json").readText())
            assertEquals("Its copy", text, File(folder, "$id.json.corrupt").readText())
            assertFalse("The same copy again", File(folder, "$id.json.corrupt.2").exists())
            if (id != "fresta") assertEquals(id, DefaultTheme, source().shown(id).first())
        }
        assertEquals(night, source().shown("night").first())
        assertEquals("Gone", DefaultTheme, source().shown("gone").first())
        assertEquals("One cannot be in the export", DataResult.Invalid, source().saved())
    }

    /** A copy of a damaged file says that it was read. */
    @Test
    fun theChosenThemeIsTheOnlyOneRead() = runBlocking {
        put("night.json", night.toJson())
        put("other.json", "{")
        assertEquals(night, source().shown("night").first())
        assertEquals("fresta", source().shown("fresta").first().id)
        assertEquals(listOf("night.json", "other.json"), files)
        source().all.first()
        assertEquals(listOf("night.json", "other.json", "other.json.corrupt"), files)
    }

    /** Each change waits until the one before was seen, because only the last value counts. */
    @Test
    fun whoeverDrawsAThemeSeesItsChanges() = runBlocking {
        val source = source()
        source.save(night)
        source.save(day)
        val seen = MutableStateFlow<Theme?>(null)
        val drawing = launch(Dispatchers.IO) { source.shown("night").collect { seen.value = it } }
        withTimeout(10_000) {
            seen.first { it == night }
            assertTrue(source.change("night") { it.copy(name = "Madrugada") })
            seen.first { it?.name == "Madrugada" }
            assertTrue(source.delete("night"))
            seen.first { it == DefaultTheme }
            assertTrue(source.replace("[${night.toJson()}]"))
            seen.first { it == night }
        }
        drawing.cancelAndJoin()
        assertEquals(setOf("night"), source.byId().keys)
    }

    @Test
    fun deletingADamagedThemeLeavesItsCopy() = runBlocking {
        put("bad.json", "{")
        put("night.json", night.toJson())
        val source = source()
        assertTrue(source.delete("bad"))
        assertEquals(listOf("bad.json.corrupt", "night.json"), files)
        assertEquals(setOf("night"), source.byId().keys)
        assertFalse("There is nothing to change", source.change("bad") { night })
    }

    @Test
    fun anIdNeverLeadsToAnotherFolder() = runBlocking {
        val outside = File(breu.root, "layout.json").apply { writeText("{}") }
        folder.mkdirs()
        for (id in listOf("../layout", "", ".", "a/b", "x".repeat(65))) {
            assertEquals(id, DefaultTheme, source().shown(id).first())
            source().delete(id)
            assertFalse(id, source().isValid("[${night.copy(id = id).toJson()}]"))
        }
        assertEquals("{}", outside.readText())
        assertEquals(emptyList<String>(), files)
    }

    @Test
    fun allOfThemAreReplacedAndComeBack() = runBlocking {
        source().save(night)
        val before = (source().saved() as DataResult.Ok).value
        val source = source()
        assertTrue(source.replace("[${day.toJson()}]"))
        assertEquals(listOf("day.json"), files)
        assertEquals(mapOf("day" to DataResult.Ok(day)), source.byId())
        assertTrue(source.replace(before))
        assertEquals(before, (source().saved() as DataResult.Ok).value)
        assertTrue(source.replace("[]"))
        assertEquals(emptyList<String>(), files)
        assertFalse("Two with one id", source.isValid("[${day.toJson()},${day.toJson()}]"))
        assertFalse(source.replace("[7]"))
    }

    /** A folder in the place of the new file of the second one is a disk that got full halfway. */
    @Test
    fun aFailureHalfwayChangesNothing() = runBlocking {
        source().save(night)
        val source = source()
        source.all.first()
        File(folder, "z.json.new/full").mkdirs()
        assertFalse(source.replace("[${day.toJson()},${day.copy(id = "z").toJson()}]"))
        assertEquals(listOf("night.json", "z.json.new"), files)
        assertEquals(mapOf("night" to DataResult.Ok(night)), source.byId())
        assertFalse(source.save(day.copy(id = "z")))
        assertEquals(setOf("night"), source.byId().keys)
    }

    @Test
    fun theLogHasNoNames() = runBlocking {
        put("bad.json", night.toJson().dropLast(5))
        source().all.first()
        val logs = ShadowLog.getLogs().filter { it.tag == "Breu" }
            .map { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertTrue(logs.any { "custom theme" in it })
        assertEquals(emptyList<String>(), logs.filter { "Noite" in it })
    }
}

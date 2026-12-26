package dev.migpbor.breu.data.koreader

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.readEpub
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** `resources/koreader/README.md` says how each file was made. */
@RunWith(AndroidJUnit4::class)
class KoreaderFixturesTest {
    private val folder = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
    private val books = File(folder, "Books")

    private fun read(file: File) = file.inputStream().use(::readLua)

    private fun table(file: File) = (read(file) as DataResult.Ok).value

    private fun progressFile(book: String) = File(books, "$book.sdr/metadata.epub.lua")

    private fun assertProgress(book: String, percent: Double, status: String) {
        val fields = table(progressFile(book)).fields
        assertEquals(LuaData.Text("$ON_DEVICE/$book.epub"), fields["doc_path"])
        assertEquals(book, percent, (fields["percent_finished"] as LuaData.Number).value, 0.005)
        assertEquals(book, LuaData.Text(status), (fields["summary"] as LuaData.Table).fields["status"])
    }

    @Test
    fun theProgressFilesCoverEachStage() {
        assertProgress("Just started", 0.0, "reading")
        assertProgress(CURRENT, 0.47, "reading")
        assertProgress("Last page", 1.0, "reading")
        assertProgress("Finished", 1.0, "complete")
    }

    @Test
    fun oneProgressFileIsMissingAndOneIsDamaged() {
        assertTrue(File(books, "No progress.epub").isFile)
        assertFalse(File(books, "No progress.sdr").exists())
        assertEquals(DataResult.Invalid, read(progressFile("Damaged progress")))
    }

    @Test
    fun theSettingsNameTheLastBookAndKeepProgressNextToIt() {
        val settings = table(File(folder, "settings.reader.lua")).fields
        assertEquals(LuaData.Text("$ON_DEVICE/$CURRENT.epub"), settings["lastfile"])
        assertEquals(LuaData.Text("doc"), settings["document_metadata_folder"])
    }

    @Test
    fun theHistoryListsEveryBookFromTheLastOneOpened() {
        val names = listOf(
            CURRENT,
            "Finished",
            "Just started",
            "Last page",
            "No cover",
            "No progress",
            "Damaged progress"
        )
        assertEquals(
            names.map { LuaData.Text("$ON_DEVICE/$it.epub") } +
                LuaData.Text("/storage/emulated/0/koreader/help/quickstart-en-v2026.07.1.html"),
            table(File(folder, "history.lua")).items.map { (it as LuaData.Table).fields["file"] }
        )
        assertEquals(names.toSet(), epubs().map { it.nameWithoutExtension }.toSet())
    }

    @Test
    fun oneBookHasNoCover() {
        val contents = epubs().associate { it.nameWithoutExtension to checkNotNull(readEpub(it)) }
        assertEquals(contents.keys.toList(), contents.values.map { it.title })
        assertEquals(setOf("No cover"), contents.filterValues { it.cover == null }.keys)
    }

    private fun epubs() = books.listFiles().orEmpty().filter { it.extension == "epub" }

    /** Reads the text and not the Lua, so that a damaged file is checked too. The books are generated, and zipped. */
    @Test
    fun noFileHasAPrivateField() {
        val files = folder.walk().filter { it.isFile && it.extension != "epub" }.toList()
        assertTrue("$files", files.size >= 9)
        assertEquals(
            emptyMap<String, List<String>>(),
            files.associate { it.relativeTo(folder).path to privateFields(it.readText()) }
                .filterValues { it.isNotEmpty() }
        )
    }

    @Test
    fun privateFieldsAreFound() = mapOf(
        "return { [\"device_id\"] = \"0\" }" to "device_id",
        "return { ['deviceId'] = '0' }" to "deviceId",
        "return { [\"kosync\"] = { [\"username\"] = \"a\" } }" to "username",
        "return { [\"kosync\"] = { [\"userkey\"] = \"a\" } }" to "userkey",
        "return { [\"calibre\"] = { password = \"a\" } }" to "password",
        "return { [\"account\"] = {}, " to "account",
        "return { [\"wikipedia_api_key\"] = \"a\" }" to "wikipedia_api_key",
        "return { [\"access_token\"] = \"a\" }" to "access_token",
        "{ \"email\": \"a\" }" to "email"
    ).forEach { (text, field) -> assertEquals(text, listOf(field), privateFields(text)) }

    @Test
    fun otherFieldsAreNotPrivate() = assertEquals(
        emptyList<String>(),
        privateFields("return { [\"keyboard_layouts\"] = {}, [\"title\"] = \"The password\", [\"doc_pages\"] = 1 }")
    )

    private companion object {
        const val ON_DEVICE = "/storage/emulated/0/Books"
        const val CURRENT = "Memórias de um coração à toa"

        /** A name before `=` or `:`, as Lua and JSON write it: `["name"] =`, `name =` or `"name":`. */
        val FIELD = Regex("""(?:(["'])([^"'\n]+)\1\s*]?|([A-Za-z_]\w*))\s*[=:]""")

        /** Compared with the name of a field in lowercase and without anything but letters. */
        val PRIVATE =
            Regex("account|user|login|email|passw|passphrase|secret|token|credential|deviceid|uuid|serial|keys?$")

        fun privateFields(text: String): List<String> = FIELD.findAll(text)
            .map { it.groupValues[2] + it.groupValues[3] }
            .filter { name -> PRIVATE.containsMatchIn(name.lowercase().filter { it in 'a'..'z' }) }
            .toList()
    }
}

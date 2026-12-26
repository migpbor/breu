package dev.migpbor.breu.data.koreader

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** The files in `resources/lua` are written by hand, and do not show what KOReader itself writes. */
@RunWith(AndroidJUnit4::class)
class LuaReaderTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun readFixture(name: String): LuaData.Table =
        checkNotNull(javaClass.getResourceAsStream("/lua/$name")).use { (readLua(it) as DataResult.Ok).value }

    private fun read(code: String) = readLua(code.byteInputStream())

    private fun table(vararg fields: Pair<String, LuaData>, items: List<LuaData> = emptyList()) =
        LuaData.Table(mapOf(*fields), items)

    private fun text(value: String) = LuaData.Text(value)

    private fun number(value: Double) = LuaData.Number(value)

    /** None of these may take more than a few seconds. */
    private fun assertInvalid(vararg programs: String) = programs.forEach {
        val start = System.nanoTime()
        assertEquals(it.take(100), DataResult.Invalid, read(it))
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("${it.take(100)} took $seconds s", seconds < 5)
    }

    @Test
    fun readsNestedTablesAndDecimals() = assertEquals(
        table(
            "doc_path" to text("/storage/emulated/0/Books/Memórias Póstumas de Brás Cubas.epub"),
            "percent_finished" to number(0.47315436241611),
            "rating" to number(-2.5),
            "small" to number(0.00001),
            "large" to number(170_000_000_000_000_000_000.0),
            "time" to number(1_766_750_400.0),
            "zero" to number(0.0),
            "finished" to LuaData.Flag(false),
            "summary" to table(
                "status" to text("reading"),
                "dates" to table("started" to text("2026-12-01"))
            )
        ),
        readFixture("book.lua")
    )

    @Test
    fun readsListsInOrder() {
        val history = readFixture("history.lua")
        assertEquals(
            listOf("Third", "Second", "First").map { text("/storage/emulated/0/Books/$it.epub") },
            history.items.map { (it as LuaData.Table).fields["file"] }
        )
        assertEquals(table(items = listOf(text("Third"), text("Second"), text("First"))), history.fields["names"])
    }

    @Test
    fun readsAccentsAndEscapedText() = assertEquals(
        table(
            "quotes" to text("She said \"no\" and it's C:\\Books"),
            "lines" to text("one\ntwo\nthree\tfour"),
            "accents" to text("São José"),
            "emoji" to text("📖 coração"),
            "long" to text("a \"raw\" \\n text"),
            "looks_like_code" to text("\"} os.execute('ls') --"),
            "chave é \"esta\"" to LuaData.Flag(true)
        ),
        readFixture("escaped.lua")
    )

    /** Lists this long store their position in a different way. */
    @Test
    fun readsAVeryLongListInOrder() {
        val numbers = List(60_000) { it.toDouble() }
        assertEquals(
            DataResult.Ok(table(items = numbers.map(::number))),
            read("return {" + numbers.joinToString(",") + "}")
        )
    }

    @Test
    fun anEmptyTableIsOk() = assertEquals(DataResult.Ok(table()), read("return {}"))

    @Test
    fun aListEndsAtTheFirstMissingNumber() =
        assertEquals(DataResult.Ok(table(items = listOf(number(5.0)))), read("return { [1] = 5, [3] = 7 }"))

    @Test
    fun endlessLoopsAreInvalid() = assertInvalid(
        "while true do end",
        "while true do end return {}",
        "repeat until false",
        "::again:: goto again",
        "for i = 1, math.huge do end",
        "for i = 1, 2, 0 do end return {}",
        "local function again() return again() end return again()",
        "local function again() again() end again() return {}"
    )

    @Test
    fun anEndlessFileIsReadOnlyUpToTheLimit() {
        var bytesRead = 0L
        val endless = object : InputStream() {
            override fun read(): Int = ' '.code

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                buffer.fill(' '.code.toByte(), offset, offset + length)
                bytesRead += length
                return length
            }
        }
        assertEquals(DataResult.Invalid, readLua(endless))
        assertTrue("$bytesRead bytes", bytesRead < 3 * 1024 * 1024)
    }

    @Test
    fun hugeFilesAreInvalid() = assertInvalid(
        "return { \"" + "a".repeat(2 * 1024 * 1024) + "\" }",
        // Small enough as a file, but with more than a million instructions.
        "return {" + "1,".repeat(1_000_001) + "}"
    )

    @Test
    fun brokenLuaIsInvalid() = assertInvalid(
        "",
        "return",
        "return {",
        "return { [\"file\"] = \"/storage",
        "return { [\"file\"] = }",
        "return { \"\\999\" }",
        "return { [nil] = 1 }",
        "return {} }",
        "{\"json\": true}",
        "\u0000\u0001\u0002",
        // How a compiled Lua file starts.
        "\u001bLuaR\u0000\u0001\u0004\u0004\u0004\u0008\u0000"
    )

    @Test
    fun aFileThatReturnsNoTableIsInvalid() =
        assertInvalid("local a = {}", "return 1", "return \"text\"", "return nil", "return function() end")

    @Test
    fun aFileCannotOpenFilesOrRunCommands() {
        val target = File(temporary.root, "written")
        val path = target.absolutePath
        assertInvalid(
            "io.open(\"$path\", \"w\"):close() return {}",
            "return { io.open(\"$path\", \"w\") }",
            "return { io.open }",
            "os.execute(\"touch $path\") return {}",
            "return { os.execute(\"touch $path\") }",
            "return { io.popen(\"touch $path\") }",
            "os.remove(\"$path\") return {}",
            "return dofile(\"$path\")",
            "return loadfile(\"$path\")",
            "return require(\"os\")",
            "return { luajava.bindClass(\"java.lang.Runtime\") }",
            "return { load(\"return 1\")() }",
            "return { (\"\"):rep(1) }",
            "return _ENV"
        )
        assertFalse(target.exists())
    }

    /** Few instructions, but the text would double until the memory is full. */
    @Test
    fun aFileCannotFillTheMemory() = assertInvalid(
        "local a = \"aaaaaaaaaaaaaaaa\" " + "a = a .. a ".repeat(60) + "return { a }",
        "local a = {} " + "a = { a, a } ".repeat(60) + "return a",
        "local a = {} " + "a = { x = a, y = a } ".repeat(60) + "return a"
    )

    @Test
    fun tablesThatNeverEndOrGoTooDeepAreInvalid() = assertInvalid(
        "local a = {} a.a = a return a",
        "return " + "{".repeat(100_000),
        "return " + "{".repeat(100_000) + "}".repeat(100_000),
        "return " + "(".repeat(100_000) + "{}" + ")".repeat(100_000),
        "return { " + "- ".repeat(100_000) + "1 }",
        "local a = {} " + "a = { a } ".repeat(50_000) + "return a"
    )

    /** Any code besides plain values is refused, even when it would end. */
    @Test
    fun codeIsInvalid() = assertInvalid(
        "return { function() end }",
        "if true then return {} end return { 1 + #\"a\" }",
        "local a = { 1 } return { a[1] + 1 }",
        "x = 1 return {}"
    )

    @Test
    fun aFileThatCannotBeReadIsInvalid() {
        listOf(IOException("gone"), SecurityException("no access")).forEach { failure ->
            val broken = object : InputStream() {
                override fun read(): Int = throw failure
            }
            assertEquals(DataResult.Invalid, readLua(broken))
        }
    }
}

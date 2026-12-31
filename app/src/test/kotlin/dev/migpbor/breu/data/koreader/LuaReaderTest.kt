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

    private fun assertReads(expected: LuaData.Table, vararg programs: String) =
        programs.forEach { assertEquals(it, DataResult.Ok(expected), read(it)) }

    @Test
    fun readsEveryEscape() = mapOf(
        """\a\b\t\n\v\f\r""" to "\u0007\b\t\n\u000B\u000C\r",
        """\\ \" \'""" to "\\ \" '",
        """\0\065\0651\9x""" to "\u0000AA1\tx",
        """\x41\x7a\x7A""" to "Azz",
        "one \\z  \r\n\t two" to "one two",
        "a\\\nb\\\r\nc\\\rd" to "a\nb\nc\nd"
    ).forEach { (written, meant) -> assertReads(table(items = listOf(text(meant))), "return { \"$written\" }") }

    @Test
    fun damagedEscapesAreInvalid() = assertInvalid(
        "return { \"\\256\" }",
        "return { \"\\x4\" }",
        "return { \"\\xg0\" }",
        "return { \"\\q\" }",
        "return { \"\\"
    )

    @Test
    fun readsBothKindsOfQuotes() =
        assertReads(table(items = listOf(text("it's"), text("a \"b\""))), "return { \"it's\", 'a \"b\"' }")

    @Test
    fun aLineEndInsideQuotesIsInvalid() = assertInvalid("return { \"a\nb\" }", "return { \"a\rb\" }")

    @Test
    fun readsLongTexts() = mapOf(
        "[[]]" to "",
        "[[\n\na\r\nb\rc]]" to "\na\nb\nc",
        "[[a [[ b ] \\n]]" to "a [[ b ] \\n",
        "[==[a]]b]=]c]===]d]==]" to "a]]b]=]c]===]d",
        "[=[a]]=]" to "a]"
    ).forEach { (written, meant) ->
        assertReads(table("key" to text(meant), items = listOf(text(meant))), "return { $written, key = $written }")
    }

    @Test
    fun aLongTextCanBeAKey() = assertReads(table("a b" to number(1.0)), "return { [ [[a b]] ] = 1 }")

    @Test
    fun longTextsWithoutAnEndAreInvalid() =
        assertInvalid("return { [[a }", "return { [==[a]=] }", "return { [=a]=] }", "return { [[a]")

    @Test
    fun readsAccentsAndEmojiAsTextAndAsBytes() = assertReads(
        table("ação 📖" to text("coração 👩‍🚀 日本")),
        "return { [\"ação 📖\"] = \"coração 👩‍🚀 日本\" }",
        "return { [\"${asBytes("ação 📖")}\"] = \"${asBytes("coração 👩‍🚀 日本")}\" }",
        "return { [ [[ação 📖]] ] = [[coração 👩‍🚀 日本]] }"
    )

    private fun asBytes(text: String) = text.encodeToByteArray().joinToString("") {
        "\\%03d".format(it.toUByte().toInt())
    }

    @Test
    fun readsNumbers() = mapOf(
        "0" to 0.0,
        "-0.0" to 0.0,
        "-1" to -1.0,
        "- 7" to -7.0,
        "007" to 7.0,
        "0.46666666666667" to 0.46666666666667,
        "-12.5" to -12.5,
        ".5" to 0.5,
        "-.5" to -0.5,
        "5." to 5.0,
        "1e3" to 1000.0,
        "2.5E-3" to 0.0025,
        "-1.5e+02" to -150.0,
        "0x1F" to 31.0,
        "9007199254740993" to 9_007_199_254_740_992.0
    ).forEach { (written, meant) ->
        assertReads(table("n" to number(meant), items = listOf(number(meant))), "return { $written, n = $written }")
    }

    @Test
    fun damagedNumbersAreInvalid() =
        listOf("1.2.3", "1e", "1e+", "0x", "12abc", ".", "-", "--1", "- -1", "+1", "1 2", "1,5e", "-\"1\"", "-nan")
            .forEach { assertInvalid("return { a = $it }") }

    @Test
    fun aHugeDamagedNumberIsRefusedQuickly() {
        val digits = "1".repeat(500_000)
        assertInvalid("return { ${digits}x }", "return { 1.${digits}x }", "return { 1e${digits}x }")
    }

    /** KOReader writes these for numbers that Lua cannot write, and reads them back as nil. */
    @Test
    fun nilIsLeftOut() {
        assertReads(
            table("d" to number(1.0)),
            "return { [\"a\"] = nil, b = nan, c = inf, d = 1 }",
            "return { a = 1, a = nil, d = 1 }"
        )
        assertReads(table(items = listOf(number(1.0))), "return { 1, nil, 3 }")
    }

    @Test
    fun readsEveryKindOfKeyAndSeparator() = assertReads(
        table(
            "a" to number(1.0),
            "b_2" to LuaData.Flag(true),
            "1" to text("text"),
            items = listOf(text("x"), text("y"))
        ),
        "return { a = 1; [\"b_2\"] = true, \"x\", ['1'] = \"text\", \"y\"; }",
        "return{a=1,b_2=true,[\"1\"]=\"text\",[2]=\"y\",[1.0]=\"x\",[true]=1,[{}]=2,[-1]=3,[1.5]=4};",
        "return { [1] = \"lost\", \"x\", \"y\", a = 0, a = 1, b_2 = true, [\"1\"] = \"text\" }"
    )

    @Test
    fun damagedTablesAreInvalid() = assertInvalid(
        "return { , }",
        "return { 1,, 2 }",
        "return { a = 1 b = 2 }",
        "return { [1] }",
        "return { [1 = 2 }",
        "return { end = 1 }",
        "return { a = }",
        "returned {}",
        "return {}, {}",
        "return {} 1"
    )

    @Test
    fun commentsAreLeftOut() = assertReads(
        table("a" to text("-- not one"), items = listOf(number(-1.0))),
        "-- first\nreturn { a = \"-- not one\", -1 } -- last",
        "--[[ first\n return { b = 1 } ]] return --\r\n { --[==[ ]] ]==] a --[[]] = --\n \"-- not one\", --[ one line\n -1 }\n--"
    )

    @Test
    fun aCommentWithoutAnEndIsInvalid() = assertInvalid("return {} --[[ a", "return { -- }")

    @Test
    fun readsTablesInsideEachOtherUpToTheLimit() {
        fun nested(tables: Int) = "return " + "{".repeat(tables) + "}".repeat(tables)
        var table: LuaData.Table = (read(nested(200)) as DataResult.Ok).value
        var tables = 1
        while (table.items.isNotEmpty()) {
            table = table.items.single() as LuaData.Table
            tables++
        }
        assertEquals(200, tables)
        assertInvalid(nested(201), "return " + "{ a = ".repeat(201) + "1" + "}".repeat(201))
    }

    /** As when the phone turns off while KOReader saves. */
    @Test
    fun aFileCutAnywhereIsInvalid() {
        val whole = checkNotNull(javaClass.getResourceAsStream("/lua/escaped.lua")).use { it.readBytes() }
        val end = whole.lastIndexOf('}'.code.toByte())
        assertTrue(readLua(whole.copyOf(end + 1).inputStream()) is DataResult.Ok)
        (0..end).forEach { assertEquals("$it bytes", DataResult.Invalid, readLua(whole.copyOf(it).inputStream())) }
        // The rest of the file can also be full of zeros.
        assertEquals(DataResult.Invalid, readLua(whole.copyOf(whole.size + 1).inputStream()))
    }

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
        // Small enough as a file, but with more than a million values.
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
        "x = 1 return {}",
        "local a = {} return a",
        "return ({})",
        "return { 1 + 1 }",
        "return { 2 * 3 }",
        "return { 1 / 0 }",
        "return { not true }",
        "return { \"a\" .. \"b\" }",
        "return { a = b }",
        "return { print }",
        "return { a.b }",
        "return { ... }",
        "return { a() }",
        "return { \"a\" == \"a\" }",
        "return {} return {}",
        "return setmetatable({}, {})"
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

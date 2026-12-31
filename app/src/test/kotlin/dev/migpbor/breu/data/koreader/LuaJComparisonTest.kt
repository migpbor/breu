package dev.migpbor.breu.data.koreader

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Only here until LuaJ is removed: both readers must give the same. */
@RunWith(AndroidJUnit4::class)
class LuaJComparisonTest {
    private val files = listOf("/lua", "/koreader")
        .flatMap { File(checkNotNull(javaClass.getResource(it)).toURI()).walk().toList() }
        .filter { it.extension == "lua" }
        .sortedBy { it.path }

    private fun count(data: LuaData): Int = when (data) {
        is LuaData.Table -> 1 + data.fields.values.sumOf(::count) + data.items.sumOf(::count)
        else -> 1
    }

    @Test
    fun bothReadersGiveTheSameForEveryFixture() {
        assertTrue(files.size >= 10)
        files.forEach { file ->
            val old = file.inputStream().use(::readWithLuaJ)
            val new = file.inputStream().use(::readLua)
            assertEquals(file.path, old, new)
            val shown = (new as? DataResult.Ok)?.let { "Ok, ${count(it.value)} values" } ?: "$new"
            println("SAME ${file.path.substringAfter("resources/").substringAfter("debugUnitTest/")}: $shown")
        }
    }

    /** What the new reader accepts must be what LuaJ read. It may refuse more, which is printed. */
    @Test
    fun alteredFilesNeverGiveAnotherResult() {
        val random = Random(250)
        val pieces = listOf(
            "[", "]", "{", "}", "\"", "'", "\\", "-", "--", "=", ",", ";", "\n", "\r\n", "0", "9", ".", "e", "nil",
            "true", "nan", "[[", "]]", "--[[", "[=[", "]=]", "\\z ", "\\x41", "\\065", "0x1F", "1e5", "a", " ", "é", "📖"
        )
        var same = 0
        var bothInvalid = 0
        var looser = 0
        val stricter = mutableMapOf<String, Int>()
        val small = files.filter { it.length() < 6000 }.map { it.readText() } +
            "return { a = 1, 'x', [[y]], [3] = -4.5, { 2; 3 }, ['b c'] = \"\\65\\\"\", --[[ c ]] nil, 7 }"
        repeat(60_000) {
            var code = small[random.nextInt(small.size)]
            repeat(random.nextInt(1, 4)) {
                val start = random.nextInt(code.length)
                val end = minOf(code.length, start + random.nextInt(0, 4))
                code = code.replaceRange(start, end, pieces.random(random))
            }
            val new = readLua(code.byteInputStream())
            val old = readWithLuaJ(code.byteInputStream())
            if (new is DataResult.Ok) {
                if (old == new) {
                    same++
                } else if (old is DataResult.Ok) {
                    assertEquals(code, old, new)
                } else {
                    // LuaJ refuses `[[` inside a long text, which newer Lua allows, also the one of KOReader.
                    assertTrue(code, NESTED.containsMatchIn(code))
                    looser++
                }
            } else if (old is DataResult.Ok) {
                stricter[code] = 1
            } else {
                bothInvalid++
            }
        }
        println("ALTERED same=$same bothInvalid=$bothInvalid onlyLuaJ=${stricter.size} onlyNew=$looser")
        stricter.keys.sortedBy { it.length }.take(25).forEach { println("STRICTER <<<$it>>>") }
    }

    @Test
    fun depth() = listOf(198, 199, 200, 201).forEach {
        val code = "return " + "{".repeat(it) + "}".repeat(it)
        println("DEPTH $it LuaJ=${readWithLuaJ(code.byteInputStream()) is DataResult.Ok} new=${readLua(code.byteInputStream()) is DataResult.Ok}")
    }

    private companion object {
        val NESTED = Regex("""\[\[(?:(?!]]).)*\[\[""", RegexOption.DOT_MATCHES_ALL)
    }
}

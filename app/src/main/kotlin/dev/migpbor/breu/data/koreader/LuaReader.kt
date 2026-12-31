package dev.migpbor.breu.data.koreader

import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.copyUpTo
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

private const val MAX_FILE_BYTES = 2L * 1024 * 1024
private const val MAX_VALUES = 1_000_000
private const val MAX_TABLE_DEPTH = 200

/**
 * Reads the table that a Lua file returns, the way KOReader saves its data. Nothing is ever run: the file may only hold
 * `return`, one table of plain values, and comments. [input] is not trusted: Invalid when it cannot be read, is too
 * large, or has anything else.
 */
internal fun readLua(input: InputStream): DataResult<LuaData.Table> = try {
    val bytes = ByteArrayOutputStream()
    val table = if (input.copyUpTo(MAX_FILE_BYTES, bytes)) LuaDataParser(bytes.toByteArray()).file() else null
    if (table == null) DataResult.Invalid else DataResult.Ok(table)
} catch (e: IOException) {
    unreadable(e)
} catch (e: RuntimeException) {
    // The app that owns the file can fail in any way.
    unreadable(e)
}

private fun unreadable(e: Exception): DataResult<Nothing> {
    Log.w("Breu", "A Lua file could not be read", e)
    return DataResult.Invalid
}

private const val END = -1
private const val MAX_BYTE = 255
private const val DECIMAL_ESCAPE_DIGITS = 3
private const val HEX = 16

private val DECIMAL = Regex("""(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?""")
private val HEXADECIMAL = Regex("0[xX][0-9a-fA-F]+")

/** Lua's own words, which cannot be the name of a field without quotes. */
private val RESERVED = setOf(
    "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
    "not", "or", "repeat", "return", "then", "true", "until", "while"
)

/**
 * Goes through [source] once, from start to end. Works on bytes, because an escape can give one byte of a character.
 * After a problem it is at the end of the file, where everything stops, and what was read until then is not used.
 */
private class LuaDataParser(private val source: ByteArray) {
    private var at = 0
    private var values = 0
    private var failed = false

    /** Null when the file is anything but one table of plain values. */
    fun file(): LuaData.Table? {
        skipSpace()
        if (!startsName(peek()) || name() != "return") fail("no return")
        skipSpace()
        if (peek() != '{'.code) fail("no table")
        val table = table(depth = 1)
        skipSpace()
        if (take(';')) skipSpace()
        if (peek() != END) fail("more after the table")
        return table.takeUnless { failed }
    }

    private fun table(depth: Int): LuaData.Table {
        if (depth > MAX_TABLE_DEPTH) fail("too many tables inside each other")
        if (failed) return LuaData.Table(emptyMap(), emptyList())
        at++
        val fields = mutableMapOf<String, LuaData>()
        val numbered = mutableMapOf<Double, LuaData>()
        val listed = mutableListOf<LuaData?>()
        skipSpace()
        while (!failed && !take('}')) {
            entry(depth, fields, numbered, listed)
            skipSpace()
            if (!take(',') && !take(';') && peek() != '}'.code) fail("no end of a table")
            skipSpace()
        }
        // As in Lua, a value without a key wins over one with the same number as its key.
        val items = generateSequence(0) { it + 1 }
            .map { if (it < listed.size) listed[it] else numbered[it + 1.0] }
            .takeWhile { it != null }
            .filterNotNull()
            .toList()
        return LuaData.Table(fields, items)
    }

    /** Reads `["key"] = value`, `key = value` or `value`. */
    private fun entry(
        depth: Int,
        fields: MutableMap<String, LuaData>,
        numbered: MutableMap<Double, LuaData>,
        listed: MutableList<LuaData?>
    ) {
        val next = peek()
        if (next == '['.code && !startsLongText()) {
            at++
            val key = value(depth)
            skipSpace()
            if (!take(']')) fail("no end of a key")
            val value = valueAfterEquals(depth)
            when (key) {
                is LuaData.Text -> fields.put(key.value, value)
                is LuaData.Number -> numbered.put(key.value, value)
                is LuaData.Flag, is LuaData.Table -> Unit
                null -> fail("nil as a key")
            }
        } else if (startsName(next)) {
            val name = name()
            skipSpace()
            if (peek() != '='.code) {
                listed += word(name)
            } else {
                if (name in RESERVED) fail("a word of Lua as a key")
                fields.put(name, valueAfterEquals(depth))
            }
        } else {
            listed += value(depth)
        }
    }

    /** In Lua, a key whose value is nil is not in the table. */
    private fun <K> MutableMap<K, LuaData>.put(key: K, value: LuaData?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun valueAfterEquals(depth: Int): LuaData? {
        skipSpace()
        if (!take('=')) fail("no value for a key")
        return value(depth)
    }

    /** Null is nil. */
    private fun value(depth: Int): LuaData? {
        if (++values > MAX_VALUES) fail("too many values")
        skipSpace()
        val next = peek()
        return when {
            next == '{'.code -> table(depth + 1)
            next == '"'.code || next == '\''.code -> LuaData.Text(quotedText())
            next == '['.code && startsLongText() -> LuaData.Text(longText())
            next == '-'.code -> negative()
            isDigit(next) || next == '.'.code -> LuaData.Number(number())
            startsName(next) -> word(name())
            else -> nothing("not a plain value")
        }
    }

    private fun negative(): LuaData.Number {
        at++
        skipSpace()
        if (!isDigit(peek()) && peek() != '.'.code) fail("a minus without a number")
        // Not `-number()`, which would give -0.0.
        return LuaData.Number(0.0 - number())
    }

    /** KOReader writes `nan` and `inf` for numbers that Lua cannot write. When Lua reads them, they are nil. */
    private fun word(name: String): LuaData? = when (name) {
        "true" -> LuaData.Flag(true)
        "false" -> LuaData.Flag(false)
        "nil", "nan", "inf" -> null
        else -> nothing("a name instead of a value")
    }

    private fun name(): String {
        val start = at
        while (startsName(peek()) || isDigit(peek())) at++
        return textFrom(start)
    }

    private fun number(): Double {
        val start = at
        while (true) {
            val next = peek()
            val isSign = (next == '-'.code || next == '+'.code) && at > start && source[at - 1].toInt().toChar() in "eE"
            if (!isSign && !startsName(next) && !isDigit(next) && next != '.'.code) break
            at++
        }
        val text = textFrom(start)
        return when {
            DECIMAL.matches(text) -> text.toDouble()
            HEXADECIMAL.matches(text) -> text.drop(2).fold(0.0) { sum, digit -> sum * HEX + digit.digitToInt(HEX) }
            else -> 0.0.also { fail("a damaged number") }
        }
    }

    private fun textFrom(start: Int) = String(source, start, at - start, Charsets.UTF_8)

    private fun quotedText(): String {
        val quote = next()
        val text = ByteArrayOutputStream()
        while (true) {
            when (val byte = next()) {
                quote -> return text.toString(Charsets.UTF_8.name())
                END, '\n'.code, '\r'.code -> return "".also { fail("no end of a text") }
                '\\'.code -> escaped(text)
                else -> text.write(byte)
            }
        }
    }

    /** Reads what follows a backslash. */
    private fun escaped(text: ByteArrayOutputStream) {
        val byte = next()
        when (byte.toChar()) {
            'a' -> text.write(0x07)

            'b' -> text.write(0x08)

            't' -> text.write(0x09)

            'n' -> text.write(0x0A)

            'v' -> text.write(0x0B)

            'f' -> text.write(0x0C)

            'r' -> text.write(0x0D)

            '\\', '"', '\'' -> text.write(byte)

            '\n', '\r' -> {
                at--
                lineEnd()
                text.write('\n'.code)
            }

            'x' -> text.write(hexDigit() * HEX + hexDigit())

            'z' -> while (isSpace(peek())) at++

            in '0'..'9' -> {
                at--
                text.write(decimalByte())
            }

            else -> fail("an unknown escape")
        }
    }

    private fun hexDigit(): Int = Character.digit(next(), HEX).also { if (it < 0) fail("a damaged escape") }

    private fun decimalByte(): Int {
        val start = at
        while (isDigit(peek()) && at - start < DECIMAL_ESCAPE_DIGITS) at++
        return textFrom(start).toInt().also { if (it > MAX_BYTE) fail("a damaged escape") }
    }

    /** True at `[[`, `[=[`, `[==[` and so on. */
    private fun startsLongText(): Boolean {
        if (peek() != '['.code) return false
        var end = at + 1
        while (end < source.size && source[end] == '='.code.toByte()) end++
        return end < source.size && source[end] == '['.code.toByte()
    }

    /** Has no escapes, and ends at the same number of `=` as it starts. A line end right at the start is left out. */
    private fun longText(): String {
        at++
        val level = equalsSigns()
        at++
        if (atLineEnd()) lineEnd()
        val text = ByteArrayOutputStream()
        while (true) {
            if (atLineEnd()) {
                lineEnd()
                text.write('\n'.code)
                continue
            }
            val byte = next()
            if (byte == END) return "".also { fail("no end of a long text") }
            if (byte == ']'.code) {
                val start = at
                if (equalsSigns() == level && take(']')) return text.toString(Charsets.UTF_8.name())
                text.write(source, start - 1, at - start + 1)
            } else {
                text.write(byte)
            }
        }
    }

    private fun equalsSigns(): Int {
        val start = at
        while (take('=')) Unit
        return at - start
    }

    private fun atLineEnd() = peek() == '\n'.code || peek() == '\r'.code

    /** Two different characters in a row, as Windows writes them, are one line end. */
    private fun lineEnd() {
        val first = next()
        if (atLineEnd() && peek() != first) at++
    }

    /** Goes to the next part of the file, past spaces and comments. */
    private fun skipSpace() {
        while (true) {
            if (isSpace(peek())) {
                at++
            } else if (peek() == '-'.code && source.getOrNull(at + 1) == '-'.code.toByte()) {
                at += 2
                if (startsLongText()) longText() else while (!atLineEnd() && peek() != END) at++
            } else {
                return
            }
        }
    }

    private fun peek(): Int = if (at < source.size) source[at].toInt() and MAX_BYTE else END

    /** At the end of the file it stays there. */
    private fun next(): Int = peek().also { if (it != END) at++ }

    private fun take(char: Char): Boolean = (peek() == char.code).also { if (it) at++ }

    /** Says where, but never what is there, because the log is not private. Only the first problem counts. */
    private fun fail(problem: String) {
        if (!failed) Log.w("Breu", "A Lua file could not be read: $problem, at byte $at")
        failed = true
        at = source.size
    }

    private fun nothing(problem: String): LuaData? {
        fail(problem)
        return null
    }
}

private fun isDigit(byte: Int) = byte in '0'.code..'9'.code

private fun startsName(byte: Int) = byte in 'a'.code..'z'.code || byte in 'A'.code..'Z'.code || byte == '_'.code

/** A space, or one of the control characters from tab to carriage return. */
private fun isSpace(byte: Int) = byte == ' '.code || byte in 0x09..0x0D

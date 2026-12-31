package dev.migpbor.breu.data.koreader

import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.copyUpTo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Collections
import java.util.IdentityHashMap
import org.luaj.vm2.Lua
import org.luaj.vm2.LuaBoolean
import org.luaj.vm2.LuaClosure
import org.luaj.vm2.LuaNumber
import org.luaj.vm2.LuaString
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Prototype
import org.luaj.vm2.compiler.LuaC

private const val MAX_FILE_BYTES = 2L * 1024 * 1024
private const val MAX_INSTRUCTIONS = 1_000_000
private const val MAX_TABLE_DEPTH = 200

/**
 * Reads the table that a Lua file returns, the way KOReader saves its data. [input] is not trusted: Invalid when it
 * cannot be read, is too large, is not valid Lua, does not return a table, or does anything besides building one.
 */
internal fun readWithLuaJ(input: InputStream): DataResult<LuaData.Table> = try {
    val bytes = ByteArrayOutputStream()
    val table = if (input.copyUpTo(MAX_FILE_BYTES, bytes)) returnedTable(bytes.toByteArray()) else null
    if (table == null) DataResult.Invalid else DataResult.Ok(table)
} catch (e: IOException) {
    unreadable(e)
} catch (e: RuntimeException) {
    // LuaJ reports broken Lua as a LuaError, and sometimes fails in other ways. The app that owns the file can too.
    unreadable(e)
} catch (e: StackOverflowError) {
    unreadable(e)
}

private fun unreadable(e: Throwable): DataResult<Nothing> {
    Log.w("Breu", "A Lua file could not be read", e)
    return DataResult.Invalid
}

private fun returnedTable(source: ByteArray): LuaData.Table? {
    // The compiler only takes text, never compiled Lua, whose instructions could be anything.
    val program = LuaC.instance.compile(ByteArrayInputStream(source), "file")
    if (!program.onlyBuildsData()) return null
    val noLibraries = LuaTable()
    val result = LuaClosure(program, noLibraries).call()
    return (result as? LuaTable)?.let { TableCopy().copy(it, depth = 1) }
}

/**
 * All that a table of plain values needs. Without jumps, calls, functions and joined text, each instruction runs at
 * most once and takes little memory, so a file can neither run forever nor grow. GETTABUP reads a name such as `nan`,
 * which is nil because there are no libraries.
 */
private val DATA_INSTRUCTIONS = setOf(
    Lua.OP_MOVE,
    Lua.OP_LOADK,
    Lua.OP_LOADBOOL,
    Lua.OP_LOADNIL,
    Lua.OP_GETTABUP,
    Lua.OP_NEWTABLE,
    Lua.OP_SETTABLE,
    Lua.OP_SETLIST,
    Lua.OP_UNM,
    Lua.OP_RETURN
)

private fun Prototype.onlyBuildsData(): Boolean {
    if (code.size > MAX_INSTRUCTIONS) return false
    var at = 0
    while (at < code.size) {
        val instruction = Lua.GET_OPCODE(code[at])
        if (instruction !in DATA_INSTRUCTIONS) return false
        // In a long list, the position follows as a bare number.
        val hasPosition = instruction == Lua.OP_SETLIST && Lua.GETARG_C(code[at]) == 0
        at += if (hasPosition) 2 else 1
    }
    return true
}

/** Copies tables into plain values, so that nothing of LuaJ leaves this file. */
private class TableCopy {
    private val seen = Collections.newSetFromMap(IdentityHashMap<LuaTable, Boolean>())

    /**
     * Null when the tables go too deep or one is used twice. KOReader writes each where it belongs, while a table
     * inside itself would never end, and a few that repeat each other could fill the memory.
     */
    fun copy(table: LuaTable, depth: Int): LuaData.Table? {
        if (depth > MAX_TABLE_DEPTH || !seen.add(table)) return null
        val items = mutableListOf<LuaData>()
        while (true) {
            val value = table.rawget(items.size + 1)
            if (value.isnil()) break
            items += plain(value, depth) ?: return null
        }
        val fields = mutableMapOf<String, LuaData>()
        var entry = table.next(LuaValue.NIL)
        while (!entry.arg1().isnil()) {
            val key = entry.arg1()
            if (key is LuaString) fields[key.text()] = plain(entry.arg(2), depth) ?: return null
            entry = table.next(key)
        }
        return LuaData.Table(fields, items)
    }

    private fun plain(value: LuaValue, depth: Int): LuaData? = when (value) {
        is LuaTable -> copy(value, depth + 1)
        is LuaString -> LuaData.Text(value.text())
        is LuaNumber -> LuaData.Number(value.todouble())
        is LuaBoolean -> LuaData.Flag(value.v)
        else -> null
    }
}

/** LuaJ's own conversion breaks characters of four bytes, such as emoji. */
private fun LuaString.text() = String(m_bytes, m_offset, m_length, Charsets.UTF_8)

package dev.migpbor.breu.data.koreader

/** A plain value from a Lua file. */
sealed interface LuaData {
    data class Text(val value: String) : LuaData

    data class Number(val value: Double) : LuaData

    data class Flag(val value: Boolean) : LuaData

    data class Table(
        /** What the table keeps by name. Keys that are neither text nor part of [items] are left out. */
        val fields: Map<String, LuaData>,
        /** The values at 1, 2, 3 and so on, in order, up to the first number that is missing. */
        val items: List<LuaData>
    ) : LuaData
}

package dev.migpbor.breu.modules.clock

import android.content.Context

// File functions such as readText need no import.
fun load(context: Context) = context.filesDir.resolve("clock.json").readText()

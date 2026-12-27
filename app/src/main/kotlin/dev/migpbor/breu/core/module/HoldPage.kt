package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf

/** The modules that hold a page, and whether each one grows. While there is any, the page shows no other. */
internal class PageHolders {
    val growing = mutableStateMapOf<String, Boolean>()
}

/** What [HoldPage] needs to know about the module being drawn. The page provides it. */
internal class PageHolder(private val id: String, private val holders: PageHolders) {
    fun hold(grows: Boolean) {
        holders.growing[id] = grows
    }

    fun release() {
        holders.growing -= id
    }
}

internal val LocalPageHolder = staticCompositionLocalOf<PageHolder?> { null }

/**
 * While this is on screen, the page shows only the modules that call it, above the keyboard. The ones with [grows] share
 * the room that the others leave. For a search, whose results need more room than its field.
 */
@Composable
fun HoldPage(grows: Boolean) {
    val holder = LocalPageHolder.current
    DisposableEffect(holder, grows) {
        holder?.hold(grows)
        onDispose { holder?.release() }
    }
}

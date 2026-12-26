package dev.migpbor.breu.core.module

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens edit mode on the page being drawn, which the page provides. The page takes by itself a long press that no
 * module keeps, so this is only for one that would: views of another app, or a large area that reacts to a tap.
 */
val LocalEditPage = staticCompositionLocalOf<() -> Unit> { {} }

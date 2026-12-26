package dev.migpbor.breu.core.module

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens edit mode on the page being drawn, which the page provides. The page takes a long press by itself, so this is
 * only for a module that shows views of another app, which would keep it.
 */
val LocalEditPage = staticCompositionLocalOf<() -> Unit> { {} }

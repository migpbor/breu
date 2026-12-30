package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * A screen of its own that a module opens over the page with [LocalOpenScreen], for what its place has no room for,
 * such as writing a note. Breu draws what is around it: the frame of the theme, the way back and the title.
 *
 * Back closes it and leads to the same page, and Home to the start page. It is there again after Android closed Breu
 * meanwhile.
 */
interface ModuleScreen {
    /**
     * The title of the screen, or null for a screen with steps of its own, such as a question. Its [Content] then draws
     * each step in a `ScreenColumn` that begins with a `ScreenHeader`, and Back in a step goes to the one before.
     */
    @Composable
    fun title(about: String): String?

    /**
     * What is below the title. The whole screen scrolls, title included, so this must not scroll up or down by itself.
     * Without a [title] this is all of the screen.
     *
     * What the user types or chooses must be in a `rememberSaveable`, as the one of `rememberTextFieldState`, to be there
     * again after Android closed Breu. It is forgotten when the screen closes, also with Home, so what must stay is saved
     * before that.
     *
     * @param about what the module opened the screen for.
     * @param settings the ones of the instance that opened it. [LocalChangeSettings] changes them, as on the page.
     * @param onClose does the same as Back.
     */
    @Composable
    fun Content(about: String, settings: ModuleSettings, onClose: () -> Unit, modifier: Modifier)
}

/**
 * Opens the [ModuleScreen] of the module instance being drawn. The page provides it, and it does nothing elsewhere.
 *
 * `about` says what the screen is for, such as the id of one task. It is saved with the state of the launcher, so it must
 * be short and still mean the same later.
 */
val LocalOpenScreen = staticCompositionLocalOf<(about: String) -> Unit> { {} }

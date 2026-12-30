package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

/**
 * How much space the user wants somewhere, compared with the one of the theme. The names are saved in the layout.
 *
 * @property factor what the spacing tokens of the theme are multiplied by.
 */
@Serializable
enum class SpaceChoice(val factor: Float) {
    Tight(0.5f),
    AsTheme(1f),
    Loose(1.5f)
}

/**
 * What the spacing of the theme is multiplied by on a page.
 *
 * @property modules for the space between two modules.
 * @property lines for the space between the lines inside a module.
 */
@Immutable
data class Spaces(val modules: Float = 1f, val lines: Float = 1f) {
    /** Whether something needs more room than the theme gives it. */
    val isLoose: Boolean
        get() = modules > 1f || lines > 1f
}

/**
 * Draws [content], the modules of a page, with [spaces]. There [BreuTheme.spacing] is the space between lines, so that a
 * module follows the choice of the user without knowing it, and [BreuTheme.moduleGap] is the one between modules.
 */
@Composable
fun BreuSpaces(spaces: Spaces, content: @Composable () -> Unit) {
    val ofTheme = BreuTheme.themeSpacing
    CompositionLocalProvider(
        LocalSpaces provides spaces,
        LocalSpacing provides remember(ofTheme, spaces.lines) { ofTheme.withLines(spaces.lines) },
        content = content
    )
}

/**
 * The spacing for lines that are [factor] times as far from each other. The width of a line and the size of an icon are
 * no distances. The line of a favorite never gets lower than what a finger needs, or than the theme has it.
 */
internal fun Spacing.withLines(factor: Float): Spacing = if (factor == 1f) {
    this
} else {
    copy(
        extraSmall = extraSmall * factor,
        small = small * factor,
        medium = medium * factor,
        large = large * factor,
        favorite = maxOf(favorite * factor, minOf(favorite, LeastTouch))
    )
}

/** Between two modules that are [factor] times as far from each other as in the theme. */
internal fun Spacing.gapBetweenModules(factor: Float): Dp = medium * factor

/** How much taller a row that can be touched gets with this spacing than with the one of the [theme]. Never lower. */
internal fun Spacing.extraRow(theme: Spacing): Dp = ((small - theme.small) * 2).coerceAtLeast(0.dp)

private val LeastTouch = 48.dp

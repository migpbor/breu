package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

private val LocalTypography = staticCompositionLocalOf { DefaultTheme.type.toTypography() }
private val LocalMargins = staticCompositionLocalOf { DefaultTheme.margins }
private val LocalThemeSpacing = staticCompositionLocalOf { DefaultTheme.spacing }
internal val LocalSpacing = staticCompositionLocalOf { DefaultTheme.spacing }
internal val LocalSpaces = staticCompositionLocalOf { Spaces() }
private val LocalShapes = staticCompositionLocalOf { DefaultTheme.corners.toShapes() }
private val LocalSlots = staticCompositionLocalOf { BuiltInSlots.variantsOf(DefaultTheme) }
private val LocalVersions = staticCompositionLocalOf { DefaultTheme.versions(darkTheme = true) }
private val LocalColorPolicy = staticCompositionLocalOf { ColorPolicy() }

/** Reads the tokens Material has no place for. Colors are in `MaterialTheme.colorScheme`. */
object BreuTheme {
    val typography: BreuTypography
        @Composable @ReadOnlyComposable
        get() = LocalTypography.current

    /** On a page, with the space between lines that the user chose. Inside a line, [themeSpacing] keeps its width. */
    val spacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current

    /** Without the choice of the user: for what is beside something else, and for the parts of the theme. */
    val themeSpacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalThemeSpacing.current

    /** Between two modules of a page, with the space that the user chose. */
    val moduleGap: Dp
        @Composable @ReadOnlyComposable
        get() = LocalThemeSpacing.current.gapBetweenModules(LocalSpaces.current.modules)

    val margins: PageMargins
        @Composable @ReadOnlyComposable
        get() = LocalMargins.current

    val shapes: BreuShapes
        @Composable @ReadOnlyComposable
        get() = LocalShapes.current

    /** The color of the line between two things. */
    internal val separator: Color
        @Composable @ReadOnlyComposable
        get() = LocalVersions.current.shown.separator

    /** Only for the parts themselves, such as [BreuDivider], which modules and screens use. */
    internal val slots: SlotVariants
        @Composable @ReadOnlyComposable
        get() = LocalSlots.current

    val colorPolicy: ColorPolicy
        @Composable @ReadOnlyComposable
        get() = LocalColorPolicy.current
}

/**
 * Draws [content] with [theme], or with the default one when it is not valid.
 *
 * @param darkTheme the dark version, whatever the system uses; the light paper version is the user's choice.
 * @param appMarker the id of the app marker that the user chose, or null for the one of the theme. An unknown one is the
 * same as null.
 * @param coversInDots false shows normal covers in a theme that makes another picture of them.
 * @param registry the variants that [theme] can name. It must have the ones of the default theme.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreuTheme(
    darkTheme: Boolean = true,
    theme: Theme = DefaultTheme,
    colorPolicy: ColorPolicy = ColorPolicy(),
    registry: SlotRegistry = BuiltInSlots,
    appMarker: String? = null,
    coversInDots: Boolean = true,
    content: @Composable () -> Unit
) {
    val shown = remember(theme, registry) { theme.orDefault(registry) }
    val versions = remember(shown, darkTheme) { shown.versions(darkTheme) }
    val typography = remember(shown) { shown.type.toTypography() }
    val slots = remember(shown, registry, appMarker, coversInDots) {
        val ofTheme = registry.variantsOf(shown)
        ofTheme.copy(
            appMarker = registry.appMarker.find { it.id == appMarker } ?: ofTheme.appMarker,
            cover = if (ofTheme.cover.redraws && !coversInDots) PlainCover else ofTheme.cover
        )
    }
    val shapes = remember(shown) { shown.corners.toShapes() }
    MaterialTheme(
        colorScheme = versions.shown.scheme,
        shapes = remember(shapes) { shapes.toMaterial() },
        typography = remember(typography) { typography.toMaterial() }
    ) {
        CompositionLocalProvider(
            LocalTypography provides typography,
            LocalThemeSpacing provides shown.spacing,
            LocalSpacing provides shown.spacing,
            LocalSpaces provides Spaces(),
            LocalMargins provides shown.margins,
            LocalShapes provides shapes,
            LocalSlots provides slots,
            LocalVersions provides versions,
            LocalColorPolicy provides colorPolicy,
            // The ripple and the overscroll stretch are animations; the interface is static by default.
            LocalRippleConfiguration provides null,
            LocalOverscrollFactory provides null,
            content = content
        )
    }
}

/** The colors of one version of a theme. */
internal class VersionColors(grays: Grays) {
    val scheme: ColorScheme = grays.toColorScheme()
    val separator: Color = grays.separator
}

/** The version on screen, and the [other] one of the same theme. */
internal class Versions(val shown: VersionColors, val other: VersionColors)

private fun Theme.versions(darkTheme: Boolean): Versions {
    val (shown, other) = if (darkTheme) dark to paper else paper to dark
    return Versions(VersionColors(shown), VersionColors(other))
}

/**
 * The [content] in the grays of the other version of the theme while it is [inverted], text included. Both versions pass
 * the same check. What is inside stays the same when this changes.
 */
@Composable
internal fun InvertedColors(inverted: Boolean, content: @Composable () -> Unit) {
    val versions = LocalVersions.current
    val inside = remember(versions, inverted) {
        if (inverted) Versions(shown = versions.other, other = versions.shown) else versions
    }
    MaterialTheme(
        colorScheme = inside.shown.scheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography
    ) {
        CompositionLocalProvider(
            LocalVersions provides inside,
            LocalContentColor provides inside.shown.scheme.onBackground,
            content = content
        )
    }
}

/** Whether the user can choose normal covers in this theme. */
internal val Theme.redrawsCovers: Boolean
    get() = BuiltInSlots.find(slots)?.cover?.redraws == true

/** For a [theme] that is already checked. */
private fun SlotRegistry.variantsOf(theme: Theme): SlotVariants =
    checkNotNull(find(theme.slots)) { "No variants for the theme ${theme.id}" }

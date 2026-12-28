package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalTypography = staticCompositionLocalOf { DefaultTheme.type.toTypography() }
private val LocalMargins = staticCompositionLocalOf { DefaultTheme.margins }
private val LocalSpacing = staticCompositionLocalOf { DefaultTheme.spacing }
private val LocalShapes = staticCompositionLocalOf { DefaultTheme.corners.toShapes() }
private val LocalSlots = staticCompositionLocalOf { BuiltInSlots.variantsOf(DefaultTheme) }
private val LocalColorPolicy = staticCompositionLocalOf { ColorPolicy() }

/** Reads the tokens Material has no place for. Colors are in `MaterialTheme.colorScheme`. */
object BreuTheme {
    val typography: BreuTypography
        @Composable @ReadOnlyComposable
        get() = LocalTypography.current

    val spacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current

    val margins: PageMargins
        @Composable @ReadOnlyComposable
        get() = LocalMargins.current

    val shapes: BreuShapes
        @Composable @ReadOnlyComposable
        get() = LocalShapes.current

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
    content: @Composable () -> Unit
) {
    val shown = remember(theme, registry) { theme.orDefault(registry) }
    val colors = remember(shown, darkTheme) { (if (darkTheme) shown.dark else shown.paper).toColorScheme() }
    val typography = remember(shown) { shown.type.toTypography() }
    val slots = remember(shown, registry, appMarker) {
        val ofTheme = registry.variantsOf(shown)
        ofTheme.copy(appMarker = registry.appMarker.find { it.id == appMarker } ?: ofTheme.appMarker)
    }
    val shapes = remember(shown) { shown.corners.toShapes() }
    MaterialTheme(
        colorScheme = colors,
        shapes = remember(shapes) { shapes.toMaterial() },
        typography = remember(typography) { typography.toMaterial() }
    ) {
        CompositionLocalProvider(
            LocalTypography provides typography,
            LocalSpacing provides shown.spacing,
            LocalMargins provides shown.margins,
            LocalShapes provides shapes,
            LocalSlots provides slots,
            LocalColorPolicy provides colorPolicy,
            // The ripple and the overscroll stretch are animations; the interface is static by default.
            LocalRippleConfiguration provides null,
            LocalOverscrollFactory provides null,
            content = content
        )
    }
}

/** For a [theme] that is already checked. */
private fun SlotRegistry.variantsOf(theme: Theme): SlotVariants =
    checkNotNull(find(theme.slots)) { "No variants for the theme ${theme.id}" }

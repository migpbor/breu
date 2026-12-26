package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val Styles = BreuTypography()
private val MaterialStyles = Styles.toMaterial()

private val LocalTypography = staticCompositionLocalOf { Styles }
private val LocalColorPolicy = staticCompositionLocalOf { ColorPolicy() }

/** Reads the tokens Material has no place for. Colors are in `MaterialTheme.colorScheme`, distances in [Spacing]. */
object BreuTheme {
    val typography: BreuTypography
        @Composable @ReadOnlyComposable
        get() = LocalTypography.current

    val colorPolicy: ColorPolicy
        @Composable @ReadOnlyComposable
        get() = LocalColorPolicy.current
}

/** Dark is the default whatever the system uses; the light paper theme is the user's choice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreuTheme(darkTheme: Boolean = true, colorPolicy: ColorPolicy = ColorPolicy(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MaterialStyles
    ) {
        CompositionLocalProvider(
            LocalTypography provides Styles,
            LocalColorPolicy provides colorPolicy,
            // The ripple and the overscroll stretch are animations; the interface is static by default.
            LocalRippleConfiguration provides null,
            LocalOverscrollFactory provides null,
            content = content
        )
    }
}

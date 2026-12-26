package dev.migpbor.breu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The grays one theme is made of. Each has equal red, green and blue.
 *
 * @property faintOutline the faintest gray a shape may have and still reach 3:1 on [paper].
 */
private class Grays(
    val paper: Color,
    val ink: Color,
    val mutedInk: Color,
    val raised: Color,
    val raisedMore: Color,
    val outline: Color,
    val faintOutline: Color
)

internal val DarkColors =
    grayscaleColorScheme(
        Grays(
            paper = Color.Black,
            ink = Color.White,
            mutedInk = Color(0xFFB3B3B3),
            raised = Color(0xFF141414),
            raisedMore = Color(0xFF262626),
            outline = Color(0xFF8C8C8C),
            faintOutline = Color(0xFF666666)
        )
    )

internal val LightColors =
    grayscaleColorScheme(
        Grays(
            paper = Color(0xFFF5F5F5),
            ink = Color(0xFF111111),
            mutedInk = Color(0xFF555555),
            raised = Color(0xFFEBEBEB),
            raisedMore = Color(0xFFDEDEDE),
            outline = Color(0xFF737373),
            faintOutline = Color(0xFF888888)
        )
    )

/** Sets every slot, because the ones left out would keep Material's purple defaults. */
private fun grayscaleColorScheme(grays: Grays): ColorScheme = with(grays) {
    lightColorScheme(
        primary = ink,
        onPrimary = paper,
        primaryContainer = raisedMore,
        onPrimaryContainer = ink,
        inversePrimary = paper,
        secondary = mutedInk,
        onSecondary = paper,
        secondaryContainer = raisedMore,
        onSecondaryContainer = ink,
        tertiary = mutedInk,
        onTertiary = paper,
        tertiaryContainer = raisedMore,
        onTertiaryContainer = ink,
        background = paper,
        onBackground = ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = raisedMore,
        onSurfaceVariant = mutedInk,
        surfaceTint = paper,
        inverseSurface = ink,
        inverseOnSurface = paper,
        error = ink,
        onError = paper,
        errorContainer = raisedMore,
        onErrorContainer = ink,
        outline = outline,
        outlineVariant = faintOutline,
        scrim = Color.Black,
        surfaceBright = raisedMore,
        surfaceDim = paper,
        surfaceContainerLowest = paper,
        surfaceContainerLow = raised,
        surfaceContainer = raised,
        surfaceContainerHigh = raisedMore,
        surfaceContainerHighest = raisedMore,
        primaryFixed = raisedMore,
        primaryFixedDim = raisedMore,
        onPrimaryFixed = ink,
        onPrimaryFixedVariant = mutedInk,
        secondaryFixed = raisedMore,
        secondaryFixedDim = raisedMore,
        onSecondaryFixed = ink,
        onSecondaryFixedVariant = mutedInk,
        tertiaryFixed = raisedMore,
        tertiaryFixedDim = raisedMore,
        onTertiaryFixed = ink,
        onTertiaryFixedVariant = mutedInk
    )
}

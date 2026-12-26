package dev.migpbor.breu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrayscaleTest {
    private val themes = mapOf("dark" to DarkColors, "light" to LightColors)

    @Test
    fun everySlotIsGray() = themes.forEach { (theme, scheme) ->
        val slots = scheme.slots()
        assertTrue("Only ${slots.size} slots found", slots.size >= 36)
        slots.forEach { (name, color) ->
            assertTrue("$theme $name is $color", color.red == color.green && color.green == color.blue)
        }
    }

    @Test
    fun darkBackgroundIsTrueBlack() = assertEquals(Color.Black, DarkColors.background)

    @Test
    fun textHasEnoughContrast() = themes.forEach { (theme, scheme) ->
        val surfaces =
            with(scheme) {
                listOf(
                    background,
                    surface,
                    surfaceVariant,
                    surfaceDim,
                    surfaceBright,
                    surfaceContainerLowest,
                    surfaceContainerLow,
                    surfaceContainer,
                    surfaceContainerHigh,
                    surfaceContainerHighest
                )
            }
        val onSurfaces = with(scheme) { listOf(onBackground, onSurface, onSurfaceVariant, primary, secondary, error) }
        val pairs =
            surfaces.flatMap { surface -> onSurfaces.map { it to surface } } +
                with(scheme) {
                    listOf(
                        onPrimary to primary,
                        onPrimaryContainer to primaryContainer,
                        onSecondary to secondary,
                        onSecondaryContainer to secondaryContainer,
                        onTertiary to tertiary,
                        onTertiaryContainer to tertiaryContainer,
                        onError to error,
                        onErrorContainer to errorContainer,
                        inverseOnSurface to inverseSurface,
                        inversePrimary to inverseSurface,
                        onPrimaryFixed to primaryFixedDim,
                        onPrimaryFixedVariant to primaryFixedDim,
                        onSecondaryFixed to secondaryFixedDim,
                        onSecondaryFixedVariant to secondaryFixedDim,
                        onTertiaryFixed to tertiaryFixedDim,
                        onTertiaryFixedVariant to tertiaryFixedDim
                    )
                }
        pairs.forEach { (text, behind) ->
            val contrast = contrast(text, behind)
            assertTrue("$theme: $text on $behind is $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun dotsOfTheOtherPagesAreVisibleAndUnlikeTheCurrentOne() = themes.forEach { (theme, scheme) ->
        val visible = contrast(scheme.outlineVariant, scheme.background)
        assertTrue("$theme: $visible", visible >= 3f)
        val different = contrast(scheme.onBackground, scheme.outlineVariant)
        assertTrue("$theme: $different", different >= 3f)
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** Read by reflection, so a slot added by a Material update is checked too. */
    private fun ColorScheme.slots(): Map<String, Color> = ColorScheme::class.java.methods
        .filter { it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.java }
        .associate { it.name to Color((it.invoke(this) as Long).toULong()) }
}

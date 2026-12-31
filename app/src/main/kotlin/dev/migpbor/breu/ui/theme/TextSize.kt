package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable

/**
 * How large the user wants the text of Breu, in every theme. The names are saved in the layout.
 *
 * @property factor what the text sizes of the theme are multiplied by, before the phone enlarges them.
 */
@Serializable
enum class TextSize(val factor: Float) {
    Small(0.85f),
    Normal(1f),
    Large(1.15f),
    VeryLarge(1.3f)
}

/**
 * How much larger than usual the text is, with the size that the user chose in Breu and the one of the phone. Android
 * enlarges titles less than this.
 */
internal fun BreuTypography.scaleIn(density: Density): Float = with(density) { (16 * factor).sp.toDp() / 16.dp }

/** Draws [content] with the text of the current theme in another [size]. */
@Composable
internal fun BreuTextSize(size: TextSize, content: @Composable () -> Unit) =
    ProvideTypography(typographyOf(size), content)

package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier

/** @property other every corner that is not of a button, such as the ones of a menu. */
@Immutable
data class BreuShapes(val button: CornerBasedShape, val other: CornerBasedShape)

internal fun Corners.toShapes() = BreuShapes(button = buttons.toShape(), other = other.toShape())

private fun Corner.toShape(): CornerBasedShape = when (this) {
    Corner.Full -> CircleShape
    is Corner.Radius -> RoundedCornerShape(size)
}

/** Sets every slot, because the ones left out would keep Material's rounded defaults. */
internal fun BreuShapes.toMaterial() =
    Shapes(extraSmall = other, small = other, medium = other, large = other, extraLarge = other)

/** Material's button takes its corners from Material, not from the theme, so use this one instead. */
@Composable
fun BreuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = Button(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = BreuTheme.shapes.button,
    content = content
)

/** Material's text button, with the corners of the theme. */
@Composable
fun BreuTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = TextButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = BreuTheme.shapes.button,
    content = content
)

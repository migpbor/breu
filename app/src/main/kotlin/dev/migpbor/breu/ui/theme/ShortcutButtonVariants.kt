package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.ButtonColor
import dev.migpbor.breu.data.apps.ButtonDistance
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.ButtonStyle

// The shortcut button, with the sizes of docs/design/use/button-themes.html and button-looks.html.

/** Two parts, one above the other. While the finger goes up they change sizes, so that both keep their place together. */
internal abstract class TwoParts(private val lower: DpSize, private val upper: DpSize, private val gap: Dp) :
    ShortcutButtonVariant {
    override val size = DpSize(maxOf(lower.width, upper.width), lower.height + gap + upper.height)

    protected abstract fun DrawScope.drawPart(color: Color, place: Offset, size: Size)

    @Composable
    override fun Button(tap: Color, swipeUp: Color, scale: Float, swiped: () -> Float, modifier: Modifier) = Spacer(
        modifier.size(size * scale).drawBehind {
            val large = lower.toSize() * scale
            val small = upper.toSize() * scale
            val share = swiped().coerceIn(0f, 1f)
            val above = lerp(small, large, share)
            val below = lerp(large, small, share)
            drawPart(swipeUp, Offset((size.width - above.width) / 2, 0f), above)
            drawPart(tap, Offset((size.width - below.width) / 2, size.height - below.height), below)
        }
    )
}

/** Two slits of light. */
internal object SlitsButton :
    TwoParts(lower = DpSize(10.dp, 30.dp), upper = DpSize(10.dp, 14.dp), gap = 4.dp) {
    override val id = "slits"

    override fun DrawScope.drawPart(color: Color, place: Offset, size: Size) = drawRect(color, place, size)
}

internal object DotsButton :
    TwoParts(lower = DpSize(40.dp, 40.dp), upper = DpSize(12.dp, 12.dp), gap = 5.dp) {
    override val id = "dots"

    override fun DrawScope.drawPart(color: Color, place: Offset, size: Size) = drawOval(color, place, size)
}

/** Two slats, the wider form of the slits. */
internal object SlatsButton :
    TwoParts(lower = DpSize(84.dp, 28.dp), upper = DpSize(84.dp, 7.dp), gap = 5.dp) {
    override val id = "slats"
    override val fromSide = 28.dp

    override fun DrawScope.drawPart(color: Color, place: Offset, size: Size) = drawRect(color, place, size)
}

/** The app of an action as the shortcut button shows it. */
@Immutable
data class ButtonApp(
    /** The main color of its icon, transparent while it is not known, or null for an icon without one. */
    val color: Color?,
    /** Null until it is read. */
    val icon: Bitmap? = null
)

/**
 * What the shortcut button shows, in the look, the color and the size of its [style]. Screen readers skip it: what
 * reacts to the touch is around it.
 *
 * @param tap the app of the tap, or null when the tap opens none, which is gray.
 * @param swipeUp the same for the swipe up.
 * @param name what the tap does.
 * @param colorPolicy whether anything of the apps may show its color.
 * @param swiped how far the finger went up, from 0 to 1. Read only while drawing.
 */
@Composable
fun BreuShortcutButton(
    style: ButtonStyle,
    tap: ButtonApp?,
    swipeUp: ButtonApp?,
    name: String,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy,
    swiped: () -> Float = { 0f }
) {
    val scale = style.size.scale
    val place = modifier.clearAndSetSemantics {}
    val ink = when (style.color) {
        ButtonColor.App -> markColor(tap?.color, colorPolicy, isText = style.look == ButtonLook.Name)
        ButtonColor.White -> MaterialTheme.colorScheme.onBackground
        ButtonColor.Gray -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    when (style.look) {
        ButtonLook.AsTheme -> BreuTheme.slots.shortcutButton.Button(
            tap = markColor(tap?.color, colorPolicy),
            swipeUp = markColor(swipeUp?.color, colorPolicy),
            scale = scale,
            swiped = swiped,
            modifier = place
        )

        ButtonLook.Line -> Spacer(place.size(LineSize * scale).drawBehind { drawRect(ink) })

        ButtonLook.Dot -> Spacer(place.size(DotSize * scale).drawBehind { drawCircle(ink) })

        ButtonLook.Arrow -> Spacer(place.size(ArrowSize * scale).drawBehind { drawArrow(ink, scale) })

        ButtonLook.Ring -> Spacer(
            place.size(RingSize * scale).drawBehind {
                val line = RingLine.toPx() * scale
                drawCircle(ink, radius = (size.minDimension - line) / 2, style = Stroke(line))
            }
        )

        ButtonLook.Name -> Text(
            text = name,
            style = nameStyle(style.size),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = place.widthIn(max = LongestName)
        )

        ButtonLook.Icon -> AppIcon(tap, colorPolicy, place.size(IconSize * scale))

        ButtonLook.Invisible -> Unit
    }
}

/** A small picture of a [look] with the colors of the [style]. The size that the user chose does not change it. */
@Composable
fun BreuShortcutButtonPicture(
    look: ButtonLook,
    style: ButtonStyle,
    tap: ButtonApp?,
    swipeUp: ButtonApp?,
    name: String,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) {
    if (look == ButtonLook.AsTheme) {
        val size = BreuTheme.slots.shortcutButton.size
        BreuTheme.slots.shortcutButton.Button(
            tap = markColor(tap?.color, colorPolicy),
            swipeUp = markColor(swipeUp?.color, colorPolicy),
            scale = minOf(PictureSize.width / size.width, PictureSize.height / size.height),
            swiped = { 0f },
            modifier = Modifier.clearAndSetSemantics {}
        )
    } else {
        BreuShortcutButton(ButtonStyle(look, style.color), tap, swipeUp, name, colorPolicy = colorPolicy)
    }
}

@Composable
private fun AppIcon(app: ButtonApp?, colorPolicy: ColorPolicy, modifier: Modifier) = Box(modifier) {
    if (app == null) {
        Icon(
            painter = painterResource(R.drawable.ic_shortcut),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.matchParentSize()
        )
    }
    app?.icon?.let {
        Image(
            bitmap = remember(it) { it.asImageBitmap() },
            contentDescription = null,
            colorFilter = colorPolicy.imageFilter(ColorContent.AppIcon),
            modifier = Modifier.matchParentSize()
        )
    }
}

private fun DrawScope.drawArrow(color: Color, scale: Float) {
    fun at(x: Float, y: Float) = Offset(x.dp.toPx() * scale, y.dp.toPx() * scale)
    val path = Path().apply {
        at(2f, 10f).let { moveTo(it.x, it.y) }
        at(11f, 2f).let { lineTo(it.x, it.y) }
        at(20f, 10f).let { lineTo(it.x, it.y) }
    }
    drawPath(path, color, style = Stroke(ArrowLine.toPx() * scale))
}

/**
 * Where the finger finds the shortcut button.
 *
 * @param size the same in every look, except that a long name makes it wider.
 * @param fromSide how far it is from the side of the screen where the button is.
 * @param spaceBelow what is inside it below the look of the theme.
 */
@Immutable
data class ButtonPlace(val size: DpSize, val fromSide: Dp, val spaceBelow: Dp)

/** @param name what the tap does, for the look that shows it. */
@Composable
fun buttonPlace(style: ButtonStyle, name: String): ButtonPlace {
    val variant = BreuTheme.slots.shortcutButton
    val drawn = variant.size * style.size.scale
    val spaceBelow = spaceBelow(variant, style.size)
    val width = maxOf(drawn.width, if (style.look == ButtonLook.Name) nameWidth(name, style.size) else 0.dp)
    val fromSide = when (style.distance) {
        ButtonDistance.Near -> (variant.fromSide - DistanceStep).coerceAtLeast(BreuTheme.themeSpacing.small)
        ButtonDistance.AsTheme -> variant.fromSide
        ButtonDistance.Far -> variant.fromSide + DistanceStep
    }
    return ButtonPlace(DpSize(maxOf(width, LeastTouch), buttonHeight(style.size)), fromSide, spaceBelow)
}

/** How tall the touch area of the shortcut button is, in every look. */
@Composable
@ReadOnlyComposable
fun buttonHeight(size: ButtonSize): Dp {
    val variant = BreuTheme.slots.shortcutButton
    return maxOf(LeastTouch, variant.size.height * size.scale + spaceBelow(variant, size))
}

/** A larger button first takes the room below it, so that the page above loses less. */
private fun spaceBelow(variant: ShortcutButtonVariant, size: ButtonSize): Dp =
    (SpaceBelow - variant.size.height * (size.scale - 1).coerceAtLeast(0f)).coerceAtLeast(2.dp)

@Composable
private fun nameWidth(name: String, size: ButtonSize): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val style = nameStyle(size)
    val density = LocalDensity.current
    return remember(measurer, style, density, name) {
        val width = measurer.measure(name, style, maxLines = 1).size.width
        // A little more, so that rounding never cuts it.
        with(density) { width.toDp() }.coerceAtMost(LongestName) + 2.dp
    }
}

@Composable
@ReadOnlyComposable
private fun nameStyle(size: ButtonSize): TextStyle = BreuTheme.typography.run {
    caption.copy(fontSize = 13.sp * size.scale * factor, lineHeight = 17.sp * size.scale * factor)
}

private val ButtonSize.scale: Float
    get() = when (this) {
        ButtonSize.Smaller -> 0.8f
        ButtonSize.AsTheme -> 1f
        ButtonSize.Larger -> 1.2f
    }

private val LeastTouch = 56.dp
private val SpaceBelow = 10.dp
private val DistanceStep = 24.dp

private val LineSize = DpSize(28.dp, 2.dp)
private val DotSize = DpSize(8.dp, 8.dp)
private val ArrowSize = DpSize(22.dp, 12.dp)
private val ArrowLine = 1.6.dp
private val RingSize = DpSize(26.dp, 26.dp)
private val RingLine = 1.4.dp
private val IconSize = DpSize(28.dp, 28.dp)
private val LongestName = 112.dp

/** Room for the look of any theme in a small picture. */
private val PictureSize = DpSize(44.dp, 35.dp)

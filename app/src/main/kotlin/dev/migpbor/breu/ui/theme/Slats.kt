package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlin.math.ceil

// The slats of Persiana, for the modules of a page and for the items of a list. In any other theme there is none: the
// modifiers here change nothing and the lists keep their own rows.

/** Whether the theme makes each module, and each item of a list of apps or books, a slat. */
val modulesAreSlats: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.moduleFrame.makesSlats

/**
 * Closed, it has the colors of the page and a line below it. Open, it is a band in inverted colors, or keeps the colors
 * of the page between two thicker lines.
 */
internal object SlatModuleFrame : ModuleFrameVariant {
    override val id = "slat"
    override val makesSlats = true

    @Composable
    override fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit) {
        val open = state == ModuleState.Open
        // The gap that a module leaves in the other themes is inside its slat, half above it and half below.
        val space = if (open) openSlatSpace(BreuTheme.themeSpacing, BreuTheme.moduleGap) else 0.dp
        BreuSlat(
            open = open && !keepsColors,
            modifier = if (open && keepsColors) Modifier.linesAround() else Modifier,
            hasLine = state == ModuleState.Closed,
            space = space,
            content = content
        )
    }
}

/** Above and below the content of an open slat, for this [gap] between modules. */
internal fun openSlatSpace(theme: Spacing, gap: Dp): Dp = theme.small + (gap - theme.medium) / 2

/** How far the edges of the screen are from the content, on both sides. Zero in a theme without slats. */
private val LocalPageEdges = staticCompositionLocalOf { PageMargins(0.dp, 0.dp) }

/** Around a page, or a screen with a list, whose content has these [margins], so that a slat inside can reach the edges. */
@Composable
internal fun BreuPageEdges(margins: PageMargins, content: @Composable () -> Unit) =
    if (modulesAreSlats) CompositionLocalProvider(LocalPageEdges provides margins, content = content) else content()

/** As wide as the screen, for something that is between the margins. [insidePageEdges] is the way back. */
@Composable
internal fun Modifier.toPageEdges(): Modifier {
    val edges = LocalPageEdges.current
    if (!modulesAreSlats) return this
    return layout { measurable, constraints ->
        val left = edges.left.roundToPx()
        val wide = measurable.measure(constraints.offset(horizontal = left + edges.right.roundToPx()))
        layout(constraints.maxWidth, wide.height) { wide.place(-left, 0) }
    }
}

/** Between the margins of the page, for something that is as wide as the screen. */
@Composable
internal fun Modifier.insidePageEdges(): Modifier {
    val edges = LocalPageEdges.current
    return if (modulesAreSlats) insideSlat(edges, space = 0.dp) else this
}

/**
 * The same as [insidePageEdges] for the content of a list, with [top] and [bottom]. A list cuts what is drawn beside it,
 * so one with bands must itself be as wide as the screen.
 */
@Composable
internal fun pageEdgesPadding(top: Dp, bottom: Dp): PaddingValues {
    val edges = if (modulesAreSlats) LocalPageEdges.current else PageMargins(0.dp, 0.dp)
    return PaddingValues.Absolute(left = edges.left, top = top, right = edges.right, bottom = bottom)
}

/** Without [space] around a content that has no height, because that is a module that hides itself. */
private fun Modifier.insideSlat(edges: PageMargins, space: Dp) = layout { measurable, constraints ->
    val left = edges.left.roundToPx()
    val around = space.roundToPx()
    val content = measurable.measure(constraints.offset(-left - edges.right.roundToPx(), -2 * around))
    val height = if (content.height == 0) 0 else constraints.constrainHeight(content.height + 2 * around)
    layout(constraints.maxWidth, height) { content.place(left, around) }
}

/**
 * One slat as wide as the screen, with its [content] between the margins of the page. It is also an item of a list with
 * [toPageEdges].
 *
 * @param space above and below the content.
 */
@Composable
internal fun BreuSlat(
    open: Boolean,
    modifier: Modifier = Modifier,
    hasLine: Boolean = !open,
    space: Dp = 0.dp,
    content: @Composable () -> Unit
) = InvertedColors(inverted = open) {
    val ground = if (open) MaterialTheme.colorScheme.background else Color.Transparent
    Box(
        modifier =
            Modifier
                .clipToBounds()
                .drawBehind { drawRect(ground) }
                .then(if (hasLine) Modifier.lineBelow() else Modifier)
                .then(modifier)
                .insideSlat(LocalPageEdges.current, space),
        propagateMinConstraints = true
    ) { content() }
}

/** The line at the bottom of a closed slat, over all its width. */
@Composable
internal fun Modifier.lineBelow(): Modifier {
    val color = BreuTheme.separator
    val line = BreuTheme.themeSpacing.line
    return drawBehind {
        val height = line.toPx()
        drawRect(color, Offset(0f, size.height - height), Size(size.width, height))
    }
}

/** Above and below an open slat without a band, twice as thick as the line of a closed one. */
@Composable
private fun Modifier.linesAround(): Modifier {
    val color = MaterialTheme.colorScheme.onBackground
    val line = BreuTheme.themeSpacing.line * 2
    return drawBehind {
        // Nothing around a module that hides itself.
        if (size.height == 0f) return@drawBehind
        val across = Size(size.width, line.toPx())
        drawRect(color, Offset.Zero, across)
        drawRect(color, Offset(0f, size.height - across.height), across)
    }
}

/**
 * What a closed module says in a slat, which has room for two texts.
 *
 * @param main at the left: what the module is about, or its name.
 * @param aside at the right, quiet.
 * @param large for a [main] that is read from afar, such as the time.
 * @param position in the center both texts are together there, and at the right they change sides.
 */
@Immutable
data class WideLine(
    val main: String,
    val aside: String? = null,
    val large: Boolean = false,
    val position: ContentPosition = ContentPosition.Left
)

/** Always in one line. It says nothing to screen readers. */
@Composable
internal fun ClosedSlatText(line: WideLine, modifier: Modifier = Modifier) {
    val space = BreuTheme.themeSpacing
    val room = closedSlatRoom(line.large, space, BreuTheme.moduleGap)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = room.height)
                .padding(vertical = room.padding),
        propagateMinConstraints = true
    ) {
        TwoTexts(line, gap = space.small + space.extraSmall, Modifier.clearAndSetSemantics {})
    }
}

/** The least [height] of a closed slat, and the [padding] above and below its texts. */
private class ClosedSlatRoom(val height: Dp, val padding: Dp)

/** Closed slats have no gap between them, so what the [gap] between modules has more or less than the theme is inside. */
private fun closedSlatRoom(large: Boolean, theme: Spacing, gap: Dp): ClosedSlatRoom {
    val more = gap - theme.medium
    return ClosedSlatRoom(
        height = ((if (large) LargeSlat else SmallSlat) + more).coerceAtLeast(LowestSlat),
        padding = (if (large) theme.small + theme.extraSmall else theme.small) + more / 2
    )
}

/** How tall a [ClosedSlatText] with a [large] text or a small one is with this gap between modules, in pixels. */
@Composable
internal fun closedSlatHeight(): (large: Boolean, gap: Dp) -> Int {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = BreuTheme.typography
    val theme = BreuTheme.themeSpacing
    return remember(measurer, density, type, theme) {
        { large, gap ->
            val text = measurer.measure("0", if (large) type.clock else type.listTitle).size.height
            val aside = measurer.measure("0", if (large) type.filter else type.bodySmall).size.height
            val room = closedSlatRoom(large, theme, gap)
            with(density) {
                maxOf(room.height.toPx(), maxOf(text, aside) + room.padding.toPx() * 2).let(::ceil).toInt()
            }
        }
    }
}

@Composable
private fun TwoTexts(line: WideLine, gap: Dp, modifier: Modifier) {
    val styleOfAside = if (line.large) BreuTheme.typography.filter else BreuTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    // Before large text gets smaller to fit. The other text then has the same room, so the slat is as tall.
    val wholeAside = if (!textIsLarge) {
        0
    } else {
        remember(line.aside, styleOfAside, measurer) {
            measurer.measure(line.aside.orEmpty(), styleOfAside, maxLines = 1).size.width
        }
    }
    Layout(
        modifier = modifier,
        content = {
            val style = if (line.large) BreuTheme.typography.clock else BreuTheme.typography.listTitle
            Text(
                text = line.main,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // A long time, such as one with AM or PM in large text, gets smaller instead of being cut.
                autoSize = if (line.large) {
                    TextAutoSize.StepBased(BreuTheme.typography.listTitle.fontSize, style.fontSize)
                } else {
                    fitsLargeText(style)
                }
            )
            Text(
                text = line.aside.orEmpty(),
                style = styleOfAside,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = fitsLargeText(styleOfAside)
            )
        }
    ) { (main, aside), constraints ->
        val between = if (line.aside == null) 0 else gap.roundToPx()
        val room = (constraints.maxWidth - between).coerceAtLeast(0)
        // A short text leaves its room to the other. When both are long, each has half.
        val left = if (line.large) room / 2 else main.maxIntrinsicWidth(Constraints.Infinity)
        val roomOfAside = maxOf(room - left, room / 2).coerceAtMost(room)
        val ofAside = aside.measure(Constraints(maxWidth = roomOfAside))
        val ofMain = main.measure(Constraints(maxWidth = room - maxOf(ofAside.width, minOf(wholeAside, roomOfAside))))
        val height = constraints.constrainHeight(maxOf(ofMain.height, ofAside.height))
        layout(constraints.maxWidth, height) {
            // The time stands at the bottom, as what is above it on the first slat is the edge of the screen.
            val top = if (line.large) height - ofMain.height else (height - ofMain.height) / 2
            val baseline = top + ofMain[FirstBaseline]
            val beside = if (line.aside == null) 0 else baseline - ofAside[FirstBaseline]
            val end = constraints.maxWidth - ofAside.width
            when (line.position) {
                ContentPosition.Left -> {
                    ofMain.place(0, top)
                    ofAside.place(end, beside)
                }

                ContentPosition.Center -> {
                    val start = (constraints.maxWidth - ofMain.width - between - ofAside.width) / 2
                    ofMain.place(start, top)
                    ofAside.place(start + ofMain.width + between, beside)
                }

                ContentPosition.Right -> {
                    ofAside.place(0, beside)
                    ofMain.place(constraints.maxWidth - ofMain.width, top)
                }
            }
        }
    }
}

/** The heights in docs/design/persiana. The one of the time is without the status bar, which is above it there. */
private val SmallSlat = 54.dp
private val LargeSlat = 96.dp

/** What a finger needs. */
private val LowestSlat = 48.dp

/**
 * One item of a row of a grid, whose rows are slats. The band of an [open] one is as wide as the grid lets it be, so the
 * grid must cut at the edges of the screen.
 *
 * @param isFirst of its row. It draws the band, because the others are drawn over it.
 * @param space how far the band goes above and below the row.
 * @param height of the whole row, in pixels. Read only while drawing.
 */
@Composable
internal fun BreuSlatOfRow(
    open: Boolean,
    isFirst: Boolean,
    space: Dp,
    height: () -> Int,
    content: @Composable () -> Unit
) = InvertedColors(inverted = open) {
    val ground = MaterialTheme.colorScheme.background
    val band = Modifier.drawBehind {
        val around = space.toPx()
        // More than any screen on both sides.
        val far = size.width * MOST_COLUMNS
        drawRect(ground, Offset(-far, -around), Size(2 * far, height() + 2 * around))
    }
    Box(if (open && isFirst) band else Modifier, propagateMinConstraints = true) { content() }
}

private const val MOST_COLUMNS = 20

/**
 * Draws [content] over a list of slats: in inverted colors where the open one is below it, and in the colors of the page
 * elsewhere, also when that is in the middle of a letter.
 *
 * @param openSlat gives its top and bottom inside this, in pixels, or null when there is none. Read only while drawing.
 */
@Composable
internal fun OverSlats(
    openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
    content: @Composable () -> Unit
) {
    if (!modulesAreSlats) return content()
    val place = remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    fun cut(operation: ClipOp) = Modifier.fillMaxSize().drawWithContent {
        val slat = place.value?.let(openSlat)
        when {
            slat != null -> clipRect(top = slat.start, bottom = slat.endInclusive, clipOp = operation) {
                this@drawWithContent.drawContent()
            }

            operation == ClipOp.Difference -> drawContent()
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { place.value = it }) {
        Box(cut(ClipOp.Difference)) { content() }
        InvertedColors(inverted = true) {
            Box(cut(ClipOp.Intersect).clearAndSetSemantics {}) { content() }
        }
    }
}

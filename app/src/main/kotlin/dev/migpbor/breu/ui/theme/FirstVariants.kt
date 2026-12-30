package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row as LayoutRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/**
 * The full size is the line that [LinePageBackground] draws in the margin. The compact one is a thin horizontal line
 * with the read part thick and bright. Beside a cover it is a thin vertical one, bright down to the part that was read.
 */
internal object LineProgress : ProgressVariant {
    override val id = "line"
    override val drawnByBackground = LinePageBackground.id

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) = when (size) {
        ProgressSize.Full -> OnPage(fraction, modifier)
        ProgressSize.Compact -> Horizontal(fraction, modifier)
        ProgressSize.Beside -> Vertical(fraction, modifier)
    }

    /** Takes no room. Outside a page nothing is drawn, and the text says the progress. */
    @Composable
    private fun OnPage(fraction: Float, modifier: Modifier) {
        val marks = LocalPageMarks.current
        val place = LocalModulePlace.current
        DisposableEffect(marks, place, fraction) {
            val remove = place?.let { marks?.addProgress(it, fraction) }
            onDispose { remove?.invoke() }
        }
        Box(modifier)
    }

    @Composable
    private fun Horizontal(fraction: Float, modifier: Modifier) = Box(
        modifier = modifier.fillMaxWidth().height(BreuTheme.themeSpacing.extraSmall),
        contentAlignment = Alignment.CenterStart
    ) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth().height(BreuTheme.themeSpacing.line).background(colors.outlineVariant))
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.onSurface))
    }

    @Composable
    private fun Vertical(fraction: Float, modifier: Modifier) {
        val colors = MaterialTheme.colorScheme
        val least = BreuTheme.themeSpacing.extraSmall
        Box(
            modifier.width(BreuTheme.themeSpacing.line * BESIDE_LINE).fillMaxHeight().drawBehind {
                drawRect(colors.outlineVariant)
                // So that a book that was only started shows too.
                val read = if (fraction > 0) maxOf(size.height * fraction, least.toPx()) else 0f
                drawRect(colors.onBackground, size = Size(size.width, read.coerceAtMost(size.height)))
            }
        )
    }

    /** How many times the line of the theme the one beside a cover is wide. */
    private const val BESIDE_LINE = 3
}

/** A square outline that is filled when on. For one of several values the square stands on a corner. */
internal object SquareCheckbox : CheckboxVariant {
    override val id = "square"

    // Material's switch, checkbox and radio button animate.
    @Composable
    override fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier) {
        val ink = MaterialTheme.colorScheme.onBackground
        val shape = if (kind == CheckboxKind.OnOff) RectangleShape else StandingSquare
        Box(
            modifier
                .size(BreuTheme.themeSpacing.medium)
                .background(if (checked) ink else Color.Transparent, shape)
                .border(BreuTheme.themeSpacing.line, ink, shape)
        )
    }

    /** Cuts each corner up to the middle of its sides. */
    private val StandingSquare = CutCornerShape(percent = 50)
}

internal object LineDivider : DividerVariant {
    override val id = "line"

    @Composable
    override fun Divider(modifier: Modifier) = HorizontalDivider(
        modifier = modifier,
        thickness = BreuTheme.themeSpacing.line,
        color = BreuTheme.separator
    )
}

/** Short vertical lines, with the current one bright and taller. */
internal object LinesPageIndicator : PageIndicatorVariant {
    override val id = "lines"
    override val isInTheMiddle = true

    @Composable
    override fun Row(count: Int, current: Int, size: PageIndicatorSize, atLeft: Boolean, modifier: Modifier) {
        val tallest = when (size) {
            PageIndicatorSize.Page -> BreuTheme.themeSpacing.medium
            PageIndicatorSize.Stack -> BreuTheme.themeSpacing.small
        }
        val side = if (atLeft) AbsoluteAlignment.Left else Alignment.CenterHorizontally
        LayoutRow(
            modifier = modifier,
            horizontalArrangement = MarksInRoom(tallest / 2, side),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index -> Line(current = index == current, tallest = tallest) }
        }
    }

    @Composable
    override fun Tab(current: Boolean, modifier: Modifier) = Box(
        modifier = modifier.height(BreuTheme.themeSpacing.small),
        contentAlignment = Alignment.Center
    ) {
        Line(current = current, tallest = BreuTheme.themeSpacing.small)
    }

    @Composable
    private fun Line(current: Boolean, tallest: Dp) {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier
                .size(width = BreuTheme.themeSpacing.line * 2, height = if (current) tallest else tallest / 2)
                .background(if (current) colors.onBackground else colors.outlineVariant)
        )
    }
}

/** The [gap] between marks gets smaller when there are too many for their room, so that the last ones still show. */
@Immutable
internal data class MarksInRoom(private val gap: Dp, private val side: Alignment.Horizontal) : Arrangement.Horizontal {
    override fun Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        layoutDirection: LayoutDirection,
        outPositions: IntArray
    ) {
        val marks = sizes.sum()
        val widest = (totalSize - marks).coerceAtLeast(0) / (sizes.size - 1).coerceAtLeast(1).toFloat()
        val between = minOf(gap.roundToPx().toFloat(), widest)
        val taken = marks + between * (sizes.size - 1)
        val start = side.align(taken.roundToInt(), totalSize, layoutDirection)
        var place = 0f
        val order = if (layoutDirection == LayoutDirection.Rtl) sizes.indices.reversed() else sizes.indices
        order.forEach { index ->
            outPositions[index] = start + place.roundToInt()
            place += sizes[index] + between
        }
    }
}

internal object NoModuleFrame : ModuleFrameVariant {
    override val id = "none"

    @Composable
    override fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit) = content()
}

internal object PlainPageBackground : PageBackgroundVariant {
    override val id = "plain"

    @Composable
    override fun Background(marks: PageMarks, content: @Composable () -> Unit) = content()
}

/**
 * A thin vertical line in the left margin, as tall as the page. On a page with a book the whole line is its progress:
 * bright and thicker from the top down to the part that was read. It is also bright beside the one place that matters
 * now, such as the item in focus of a list.
 */
internal object LinePageBackground : PageBackgroundVariant {
    override val id = "line"

    @Composable
    override fun Background(marks: PageMarks, content: @Composable () -> Unit) {
        val plain = MaterialTheme.colorScheme.outlineVariant
        val bright = MaterialTheme.colorScheme.onBackground
        val spacing = BreuTheme.themeSpacing
        // In a layer of its own, so that the page is not drawn again with it while the focus of a list moves.
        val lines = Modifier.graphicsLayer().drawBehind {
            val page = marks.content ?: return@drawBehind
            val x = page.left - marks.leftMargin * LINE_TO_MODULES

            // On whole pixels, so that every edge is sharp.
            fun line(color: Color, width: Dp, top: Float, bottom: Float) {
                val pixels = width.toPx().roundToInt().coerceAtLeast(1)
                val start = Offset((x - pixels / 2f).roundToInt().toFloat(), top.roundToInt().toFloat())
                drawRect(color, start, Size(pixels.toFloat(), bottom.roundToInt() - start.y))
            }
            line(plain, spacing.line * 2, page.top, page.bottom)
            // The keyboard can move a module beyond the top of the page.
            clipRect(top = page.top, bottom = page.bottom) {
                marks.progress?.takeIf { it > 0 }?.let { fraction ->
                    // So that a book that was only started shows too.
                    val read = maxOf(page.height * fraction, spacing.small.toPx())
                    line(bright, spacing.line * BRIGHT_LINE, page.top, page.top + read)
                }
                marks.mattersNow?.place?.let { line(bright, spacing.line * BRIGHT_LINE, it.top, it.bottom) }
            }
        }
        // A page fills the background, so what is inside must be as large as it is.
        Box(propagateMinConstraints = true) {
            Spacer(Modifier.matchParentSize().then(lines))
            content()
        }
    }
}

/** From the middle of the line to the modules, as a part of the margin: with 60 dp the line begins at 32 dp. */
private const val LINE_TO_MODULES = 0.45f

/** How many times the line of the theme the bright part is wide. */
private const val BRIGHT_LINE = 6

/** Shows the full content of every module, so it ignores the ones that ask to start open. */
internal object AllOpen : PageArrangementVariant {
    override val id = "all_open"
    override val closesModules = false

    override fun open(modules: List<ArrangedModule>, opened: String?): Set<String> = modules.map { it.id }.toSet()
}

/** Only one of the modules that can close is open. A page starts with the first one that asks, or else the first one. */
internal object OneOpen : PageArrangementVariant {
    override val id = "one_open"

    override fun open(modules: List<ArrangedModule>, opened: String?): Set<String> {
        val canClose = modules.filterNot { it.neverCloses }
        val open = canClose.find { it.id == opened } ?: canClose.find { it.asksToStartOpen } ?: canClose.firstOrNull()
        return setOfNotNull(open?.id)
    }
}

package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row as LayoutRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

/**
 * The full size is the line that [LinePageBackground] draws beside the module. The compact one is a thin horizontal line
 * with the read part thick and bright.
 */
internal object LineProgress : ProgressVariant {
    override val id = "line"
    override val drawnByBackground = LinePageBackground.id

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) = when (size) {
        ProgressSize.Full -> OnPage(fraction, modifier)
        ProgressSize.Compact -> Horizontal(fraction, modifier)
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
        modifier = modifier.fillMaxWidth().height(BreuTheme.spacing.extraSmall),
        contentAlignment = Alignment.CenterStart
    ) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth().height(BreuTheme.spacing.line).background(colors.outlineVariant))
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.onSurface))
    }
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
                .size(BreuTheme.spacing.medium)
                .background(if (checked) ink else Color.Transparent, shape)
                .border(BreuTheme.spacing.line, ink, shape)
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
        thickness = BreuTheme.spacing.line,
        color = MaterialTheme.colorScheme.outline
    )
}

/** Round dots, with the current one bright. For Reticula; no built-in theme uses it yet. */
internal object DotsPageIndicator : PageIndicatorVariant {
    override val id = "dots"

    @Composable
    override fun Row(count: Int, current: Int, size: PageIndicatorSize, modifier: Modifier) {
        // The gaps are as wide as the dots.
        val dot = when (size) {
            PageIndicatorSize.Page -> BreuTheme.spacing.small
            PageIndicatorSize.Stack -> BreuTheme.spacing.extraSmall
        }
        LayoutRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(dot, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val colors = MaterialTheme.colorScheme
            repeat(count) { index -> Dot(dot, if (index == current) colors.onBackground else colors.outlineVariant) }
        }
    }

    @Composable
    override fun Tab(current: Boolean, modifier: Modifier) = Dot(
        size = BreuTheme.spacing.extraSmall,
        color = if (current) MaterialTheme.colorScheme.onBackground else Color.Transparent,
        modifier = modifier
    )

    @Composable
    private fun Dot(size: Dp, color: Color, modifier: Modifier = Modifier) =
        Box(modifier.size(size).background(color, CircleShape))
}

/** Short vertical lines, with the current one bright and taller. */
internal object LinesPageIndicator : PageIndicatorVariant {
    override val id = "lines"

    @Composable
    override fun Row(count: Int, current: Int, size: PageIndicatorSize, modifier: Modifier) {
        val tallest = when (size) {
            PageIndicatorSize.Page -> BreuTheme.spacing.medium
            PageIndicatorSize.Stack -> BreuTheme.spacing.small
        }
        LayoutRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(tallest / 2, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index -> Line(current = index == current, tallest = tallest) }
        }
    }

    @Composable
    override fun Tab(current: Boolean, modifier: Modifier) = Box(
        modifier = modifier.height(BreuTheme.spacing.small),
        contentAlignment = Alignment.Center
    ) {
        Line(current = current, tallest = BreuTheme.spacing.small)
    }

    @Composable
    private fun Line(current: Boolean, tallest: Dp) {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier
                .size(width = BreuTheme.spacing.line * 2, height = if (current) tallest else tallest / 2)
                .background(if (current) colors.onBackground else colors.outlineVariant)
        )
    }
}

internal object NoModuleFrame : ModuleFrameVariant {
    override val id = "none"

    @Composable
    override fun Frame(content: @Composable () -> Unit) = content()
}

internal object PlainPageBackground : PageBackgroundVariant {
    override val id = "plain"

    @Composable
    override fun Background(marks: PageMarks, content: @Composable () -> Unit) = content()
}

/**
 * A thin vertical line in the left margin, as tall as the modules. It is bright and thicker beside what was read of a
 * book, from the top of its module, and beside the one place that matters now.
 */
internal object LinePageBackground : PageBackgroundVariant {
    override val id = "line"

    @Composable
    override fun Background(marks: PageMarks, content: @Composable () -> Unit) {
        val plain = MaterialTheme.colorScheme.outlineVariant
        val bright = MaterialTheme.colorScheme.onBackground
        val spacing = BreuTheme.spacing
        val lines = Modifier.drawBehind {
            val page = marks.content ?: return@drawBehind
            val x = page.left - marks.leftMargin / 2

            // On whole pixels, so that every edge is sharp.
            fun line(color: Color, width: Dp, top: Float, bottom: Float) {
                val pixels = width.toPx().roundToInt().coerceAtLeast(1)
                val start = Offset((x - pixels / 2f).roundToInt().toFloat(), top.roundToInt().toFloat())
                drawRect(color, start, Size(pixels.toFloat(), bottom.roundToInt() - start.y))
            }
            line(plain, spacing.line, page.top, page.bottom)
            // The keyboard can move a module beyond the top of the page.
            clipRect(top = page.top, bottom = page.bottom) {
                marks.progress.filter { it.fraction > 0 }.forEach { (place, fraction) ->
                    // So that a book that was only started shows too.
                    val read = maxOf(place.height * fraction, minOf(spacing.small.toPx(), place.height))
                    line(bright, spacing.line * 2, place.top, place.top + read)
                }
                marks.mattersNow?.let { line(bright, spacing.line * 2, it.top, it.bottom) }
            }
        }
        // A page fills the background, so what is inside must be as large as it is.
        Box(lines, propagateMinConstraints = true) { content() }
    }
}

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

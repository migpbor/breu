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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp

/** A horizontal line with the read part bright. In the compact size only that part is thick. */
internal object LineProgress : ProgressVariant {
    override val id = "line"

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) = Box(
        modifier = modifier.fillMaxWidth().height(BreuTheme.spacing.extraSmall),
        contentAlignment = Alignment.CenterStart
    ) {
        val colors = MaterialTheme.colorScheme
        val whole = when (size) {
            ProgressSize.Full -> Modifier.fillMaxHeight().background(colors.surfaceVariant)
            ProgressSize.Compact -> Modifier.height(BreuTheme.spacing.line).background(colors.outlineVariant)
        }
        Box(whole.fillMaxWidth())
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
    override fun Background(content: @Composable () -> Unit) = content()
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

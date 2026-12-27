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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp

/** A thin horizontal line, the same in both sizes, with the read part bright. */
internal object LineProgress : ProgressVariant {
    override val id = "line"

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) = Box(
        modifier
            .fillMaxWidth()
            .height(BreuTheme.spacing.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface))
    }
}

/** An outline that is filled when on: a square for on or off, a circle for one of several values. */
internal object OutlineCheckbox : CheckboxVariant {
    override val id = "outline"

    // Material's switch, checkbox and radio button animate.
    @Composable
    override fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier) {
        val ink = MaterialTheme.colorScheme.onBackground
        val shape = if (kind == CheckboxKind.OnOff) RectangleShape else CircleShape
        Box(
            modifier = modifier.size(BreuTheme.spacing.medium).border(BreuTheme.spacing.line, ink, shape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Box(Modifier.size(BreuTheme.spacing.small).background(ink, shape))
        }
    }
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

/** Round dots, with the current one bright. */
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

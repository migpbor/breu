package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The chosen one has a line below it. */
internal object LineFilter : FilterVariant {
    override val id = "line"
    override val gap: Dp
        @Composable get() = TextGap

    @Composable
    override fun Filter(label: String, chosen: Boolean) {
        val color = MaterialTheme.colorScheme.onBackground
        val line = BreuTheme.themeSpacing.line * 2
        val gap = BreuTheme.themeSpacing.extraSmall
        FilterText(
            label,
            chosen,
            Modifier.drawBehind {
                val top = Offset(0f, size.height + gap.toPx())
                if (chosen) drawRect(color, top, Size(size.width, line.toPx()))
            }
        )
    }
}

/** Only the weight says which one is chosen. Between slats the only lines are the ones that separate them. */
internal object WeightFilter : FilterVariant {
    override val id = "weight"
    override val gap: Dp
        @Composable get() = TextGap

    @Composable
    override fun Filter(label: String, chosen: Boolean) = FilterText(label, chosen)
}

/** With the corners of a button, and filled when it is chosen, as in docs/design/reticula/library. */
internal object PillFilter : FilterVariant {
    override val id = "pill"
    override val gap: Dp
        @Composable get() = BreuTheme.themeSpacing.small

    @Composable
    override fun Filter(label: String, chosen: Boolean) {
        val colors = MaterialTheme.colorScheme
        Surface(
            shape = BreuTheme.shapes.button,
            color = if (chosen) colors.onBackground else colors.background,
            contentColor = if (chosen) colors.background else colors.onBackground,
            border = BorderStroke(
                BreuTheme.themeSpacing.line,
                if (chosen) colors.onBackground else colors.outlineVariant
            )
        ) {
            Box(
                Modifier
                    // As wide as what reacts to the touch, so that the gaps between them are all the same.
                    .widthIn(min = LocalMinimumInteractiveComponentSize.current)
                    .heightIn(min = Height)
                    .padding(horizontal = SidePadding, vertical = BreuTheme.themeSpacing.extraSmall),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = if (chosen) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter,
                    maxLines = 1,
                    // Only a name from a book is this long.
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    private val Height = 36.dp
    private val SidePadding = 12.dp
}

private val TextGap: Dp
    @Composable
    get() = BreuTheme.themeSpacing.medium + BreuTheme.themeSpacing.extraSmall

@Composable
private fun FilterText(label: String, chosen: Boolean, modifier: Modifier = Modifier) = Text(
    text = label,
    style = if (chosen) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter,
    color = if (chosen) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier
)

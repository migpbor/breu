package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import dev.migpbor.breu.ui.theme.BuiltInSlots
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.ProgressVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Another way to draw the progress, which keeps what it was asked to draw and shows nothing. */
class RecordedProgress : ProgressVariant {
    data class Drawing(val fraction: Float, val finished: Boolean, val size: ProgressSize)

    val drawings = mutableSetOf<Drawing>()

    override val id = "recorded"
    val registry = BuiltInSlots.copy(progress = BuiltInSlots.progress + this)
    val theme = DefaultTheme.copy(id = "recorded", slots = DefaultTheme.slots.copy(progress = id))

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) {
        drawings += Drawing(fraction, finished, size)
        // Has what BreuProgress says to screen readers, as every variant does.
        Box(modifier)
    }
}

/** What a screen reader says for a book, which is one item for it. */
internal fun SemanticsNodeInteraction.assertSaysOnlyRead(title: String, author: String, progress: String = "Read") {
    val spoken = fetchSemanticsNode().config
    assertEquals(listOf(title, author, progress), spoken.getOrNull(SemanticsProperties.Text)?.map { it.text })
    // Android would say a percentage for the range of a progress bar.
    val others = listOf(
        SemanticsProperties.StateDescription,
        SemanticsProperties.ProgressBarRangeInfo,
        SemanticsProperties.ContentDescription
    )
    assertTrue(others.none { it in spoken })
}

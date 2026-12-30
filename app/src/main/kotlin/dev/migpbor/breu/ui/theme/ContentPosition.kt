package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp

/** Where a module has its content between the edges of its place. Left and right are the same ones in every language. */
enum class ContentPosition(val alignment: Alignment.Horizontal, val textAlign: TextAlign) {
    /** Where every theme of Breu has it. */
    Left(AbsoluteAlignment.Left, TextAlign.Unspecified),
    Center(Alignment.CenterHorizontally, TextAlign.Center),
    Right(AbsoluteAlignment.Right, TextAlign.Right)
}

/** For what is around the content and as wide as it, which can only move in a place as wide as the module. */
fun Modifier.inPlaceFor(position: ContentPosition): Modifier =
    if (position == ContentPosition.Left) this else fillMaxWidth()

/** For the parts of a content that move together, with this [gap] between them. */
fun ContentPosition.spacedBy(gap: Dp): Arrangement.Horizontal =
    if (this == ContentPosition.Left) Arrangement.spacedBy(gap) else Arrangement.spacedBy(gap, alignment)

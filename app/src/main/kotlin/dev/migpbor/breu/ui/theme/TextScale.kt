package dev.migpbor.breu.ui.theme

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How much larger than usual the user made the text. Android enlarges titles less than this. */
internal fun Density.textScale() = 16.sp.toDp() / 16.dp

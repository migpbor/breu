package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun Book(onOpen: () -> Unit) = Box(Modifier.clickable(onClickLabel = "Open the book", onClick = onOpen))

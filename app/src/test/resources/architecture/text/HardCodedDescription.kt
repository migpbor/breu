package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun Cover() = Box(Modifier.semantics { contentDescription = "Book cover" })

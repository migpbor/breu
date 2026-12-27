package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun Progress(fraction: Float) = Box(Modifier.fillMaxWidth(fraction).background(MaterialTheme.colorScheme.onSurface))

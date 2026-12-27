package dev.migpbor.breu.modules.tasks

import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable

@Composable
fun Done(done: Boolean) = Checkbox(checked = done, onCheckedChange = null)

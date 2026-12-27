package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuProgress
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.coverOutline

/** A task with a border and a background would break the rule. */
@Composable
fun Task(name: String, cover: ImageBitmap, onClick: () -> Unit) {
    Image(cover, contentDescription = null, modifier = Modifier.clipToBounds().coverOutline())
    BreuCheckbox(checked = true, CheckboxKind.OnOff)
    BreuProgress(0.5, finished = false, ProgressSize.Compact)
    BreuDivider()
    BreuButton(onClick) { Text(name, color = MaterialTheme.colorScheme.background) }
    val role = Role.Button
}

package dev.migpbor.breu.core.module

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.ui.theme.BreuTheme

/** Starts the setup of the module instance being drawn. The page provides it. */
internal val LocalStartSetup = staticCompositionLocalOf<() -> Unit> { {} }

/** The quiet line of a module that needs its setup, or needs it again. A tap starts it. */
@Composable
fun SetupLine(text: String, modifier: Modifier = Modifier) = Box(
    modifier =
        modifier.clickable(role = Role.Button, onClick = LocalStartSetup.current).minimumInteractiveComponentSize(),
    contentAlignment = Alignment.CenterStart
) {
    Text(
        text = text,
        style = BreuTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

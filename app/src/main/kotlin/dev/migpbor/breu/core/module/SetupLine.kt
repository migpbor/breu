package dev.migpbor.breu.core.module

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ContentPosition

/** Starts the setup of the module instance being drawn. The page provides it. */
internal val LocalStartSetup = staticCompositionLocalOf<() -> Unit> { {} }

/** Starts it at an entry, which can be one that [ModuleSetup.entries] does not have. The page provides it. */
internal val LocalStartSetupEntry = staticCompositionLocalOf<(SetupEntry) -> Unit> { {} }

/** Whether a module before this one on the same screen has a setup with the same [ModuleSetup.sharedId]. */
internal val LocalSetupAsked = staticCompositionLocalOf { false }

/** The quiet line of a module that needs its setup, or needs it again. A tap starts it. */
@Composable
fun SetupLine(text: String, modifier: Modifier = Modifier, position: ContentPosition = ContentPosition.Left) = Box(
    modifier =
        modifier
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.open_menu),
                // Lifting the finger after a long press must not start the setup.
                onLongClick = LocalPressMenu.current::open,
                onClick = LocalStartSetup.current
            ).minimumInteractiveComponentSize(),
    contentAlignment = when (position) {
        ContentPosition.Left -> Alignment.CenterStart
        ContentPosition.Center -> Alignment.Center
        ContentPosition.Right -> AbsoluteAlignment.CenterRight
    }
) {
    Text(
        text = text,
        textAlign = position.textAlign,
        style = BreuTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

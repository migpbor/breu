package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.ui.theme.BreuScreen
import dev.migpbor.breu.ui.theme.BreuTheme

@Composable
fun SoundSettings(content: @Composable () -> Unit) =
    BreuScreen(Modifier.safeDrawingPadding().padding(BreuTheme.spacing.large), content)

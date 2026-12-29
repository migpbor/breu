package dev.migpbor.breu.modules.clock

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.setup.SetupSession
import dev.migpbor.breu.ui.theme.BreuTheme

class SetupDrawsItsFrame : ModuleSetup {
    override val name = 0

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) = Text("", style = BreuTheme.typography.pageTitle)
}

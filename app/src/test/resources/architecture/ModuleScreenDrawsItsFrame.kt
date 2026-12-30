package dev.migpbor.breu.modules.clock

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.ui.theme.BreuTheme

class ModuleScreenDrawsItsFrame : ModuleScreen {
    @Composable
    override fun title(about: String) = about

    @Composable
    override fun Content(about: String, settings: ModuleSettings, onClose: () -> Unit, modifier: Modifier) =
        Text(about, style = BreuTheme.typography.pageTitle)
}

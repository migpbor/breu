package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LocalChangeSettings
import dev.migpbor.breu.core.module.LocalOpenScreen
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.theme.BreuTheme

/** Two days on the page and a field, and a screen where the user writes about one of the days. */
object DiaryModule : BreuModule {
    /** What was written last, from the screen. */
    val written = SetupAnswer("written")
    const val PAGE_FIELD = "On the page"
    const val SCREEN_FIELD = "On the screen"

    override val id = "diary"
    override val name = R.string.pinned
    override val description = R.string.favorites_description
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(12), default = ModuleSize(12))
    override val permissions = emptySet<String>()

    override val screen = object : ModuleScreen {
        @Composable
        override fun title(about: String) = "About $about"

        @Composable
        override fun Content(about: String, settings: ModuleSettings, onClose: () -> Unit, modifier: Modifier) {
            val text = rememberTextFieldState()
            val change = LocalChangeSettings.current
            Column(modifier, verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
                Text("What do you want to remember of this day?", style = BreuTheme.typography.body)
                NameField("", "Nothing yet", SCREEN_FIELD, startsFocused = false, onRename = {}, onDone = {}, text)
                Entry(
                    label = "Keep",
                    onClick = {
                        change { it.with(written, text.text.toString()) }
                        onClose()
                    }
                )
            }
        }
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = Column(modifier) {
        val open = LocalOpenScreen.current
        for (day in listOf("Monday", "Tuesday")) Entry(label = day, onClick = { open(day) })
        settings[written]?.let { Text("Kept: $it") }
        NameField("", "Quick note", PAGE_FIELD, startsFocused = false, onRename = {}, onDone = {})
    }
}

class DiaryApplication : UiTestApplication() {
    override val modules by lazy { ModuleRegistry(super.modules.modules + DiaryModule) }
}

package dev.migpbor.breu.core.setup

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.SystemScreen
import dev.migpbor.breu.ui.theme.BreuTheme

/** What a data source would create for each screen. The data tells the two apart in the test. */
private fun screen(name: String) = SystemScreen { activity, requestCode ->
    activity.startActivityForResult(Intent(name), requestCode)
    true
}

/**
 * Keeps its answer in the instance. Two system screens in a row, then a step in Breu. It has the id of a module that
 * the default layout and the version 1 fixture hold, so it is on the first page without being added.
 */
class SlotModule(private val picker: SystemScreen = screen(PICK)) : BreuModule {
    val removed = mutableListOf<String?>()
    val cancelled = mutableListOf<String?>()

    override val id = "current_book"
    override val name = R.string.pinned
    override val description = R.string.favorites_description
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
    override val permissions = emptySet<String>()

    override val setup = object : ModuleSetup {
        override val name = R.string.pin_app
        override val answers = listOf(choice)

        @Composable
        override fun Content(session: SetupSession, modifier: Modifier) = Column(modifier) {
            val chosen = session.draft[choice]
            if (chosen == null) {
                Text(
                    session.settings[choice]?.let {
                        "Now: $it"
                    } ?: "Nothing chosen yet.",
                    style = BreuTheme.typography.body
                )
                Button(onClick = { session.open(picker) }) { Text("Pick") }
            } else {
                Text("Chosen: $chosen", style = BreuTheme.typography.body)
                Button(onClick = session::finish) { Text("Use it") }
            }
        }

        override suspend fun onResult(session: SetupSession, result: ScreenResult) = when {
            !result.accepted -> session.cancel()

            session.draft[picked] == null -> {
                session.draft = session.draft.with(picked, result.uri)
                session.open(screen(CONFIRM))
            }

            else -> session.draft = session.draft.with(choice, session.draft[picked])
        }

        override suspend fun onCancelled(draft: ModuleSettings) {
            cancelled += draft[picked]
        }
    }

    override suspend fun onRemoved(settings: ModuleSettings) {
        removed += settings[choice]
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val chosen = settings[choice]
        if (chosen == null) SetupLine(LINE, modifier) else Text("Slot: $chosen", modifier)
    }

    companion object {
        const val PICK = "test.PICK"
        const val CONFIRM = "test.CONFIRM"
        const val LINE = "Tap to choose what to show here."
        val choice = SetupAnswer("choice")

        /** Only for the setup, so it must never be saved. */
        val picked = SetupAnswer("picked")
    }
}

/** Keeps one answer for all its instances, where a data source would. */
class SharedModule : BreuModule {
    var folder by mutableStateOf<String?>(null)
    var removals = 0

    override val id = "shared"
    override val name = R.string.pages
    override val description = R.string.page_name_hint
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
    override val permissions = emptySet<String>()

    override val setup = object : ModuleSetup {
        override val name = R.string.name_of_page

        override suspend fun startsWhenAdded() = folder == null

        @Composable
        override fun Content(session: SetupSession, modifier: Modifier) =
            Button(onClick = { session.open(screen(SlotModule.PICK)) }, modifier) { Text("Pick folder") }

        override suspend fun onResult(session: SetupSession, result: ScreenResult) {
            if (result.accepted) folder = result.uri
            session.finish()
        }
    }

    override suspend fun onRemoved(settings: ModuleSettings) {
        removals++
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) =
        folder?.let { Text("Folder: $it", modifier) } ?: SetupLine("No folder yet.", modifier)
}

class SetupTestApplication : UiTestApplication() {
    val slot = SlotModule()
    val shared = SharedModule()

    /** The slot takes the place of the real module with its id, which the default layout holds. */
    override val modules by lazy { ModuleRegistry(super.modules.modules.filter { it.id != slot.id } + slot + shared) }
}

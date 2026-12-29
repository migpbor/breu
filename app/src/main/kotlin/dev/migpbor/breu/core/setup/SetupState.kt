package dev.migpbor.breu.core.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.data.SystemScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The setup on screen, if any.
 *
 * @param scope where a cancelled setup frees what it reserved, even after the screen is gone.
 * @param openScreen returns false when the screen cannot be opened.
 * @param change saves a change to the layout, and then calls the second argument with whether it was saved.
 */
class SetupState(
    private val registry: ModuleRegistry,
    private val scope: CoroutineScope,
    private val openScreen: (SystemScreen) -> Boolean,
    private val change: (change: (Layout) -> Layout, onEnd: (saved: Boolean) -> Unit) -> Unit
) {
    internal var current by mutableStateOf<OpenSetup?>(null)
        private set

    /** The module being set up, or null when there is none in [layout]. */
    fun moduleIn(layout: Layout): PlacedModule? {
        val open = current ?: return null
        if (open.instanceId == null) {
            return registry.find(open.moduleId)?.let { PlacedModule(ModuleInstance(id = "", open.moduleId), it) }
        }
        return layout.instances.find { open.isFor(it) }?.let(registry::place)
    }

    fun start(instance: ModuleInstance, draft: ModuleSettings = ModuleSettings()) {
        cancel()
        if (registry.find(instance.moduleId)?.setup != null) current = OpenSetup(instance.id, instance.moduleId, draft)
    }

    /**
     * Starts the setup of a module type that may be on no page, from the settings of Breu. Only for an answer that a data
     * source keeps, because there is no instance to save it in.
     */
    fun startShared(moduleId: String) {
        cancel()
        val setup = registry.find(moduleId)?.setup ?: return
        if (setup.answers.isEmpty()) current = OpenSetup(instanceId = null, moduleId)
    }

    fun cancel() {
        val open = current ?: return
        current = null
        free(open)
    }

    /** What the last opened screen answered. The module gets it once the setup is on screen again. */
    fun onScreenClosed(result: ScreenResult) = updateCurrent { if (it.waiting) it.answeredWith(result) else it }

    /** Null when no setup is open. */
    fun save(): String? = current?.let(Json::encodeToString)

    fun restore(saved: String) {
        current = Json.decodeFromString<OpenSetup>(saved)
    }

    /** Hands the result to the module. If this is cancelled halfway, the result stays for the next call. */
    internal suspend fun deliverResult(setup: ModuleSetup, session: SetupSession) {
        val open = current ?: return
        setup.onResult(session, open.result ?: return)
        // The module may have opened another screen, whose result must stay.
        updateCurrent { if (it.screens == open.screens) it.copy(result = null) else it }
    }

    internal fun session(instance: ModuleInstance): SetupSession = object : SetupSession {
        override val settings = instance.settings

        override var draft: ModuleSettings
            get() = current?.draft ?: ModuleSettings()
            set(value) = updateCurrent { it.copy(draft = value) }

        override fun open(screen: SystemScreen) {
            // A second tap before the screen covers this one.
            if (current?.waiting != false) return
            updateCurrent { it.copy(screens = it.screens + 1, waiting = true, result = null) }
            if (!openScreen(screen)) onScreenClosed(ScreenResult(accepted = false))
        }

        override fun finish() = this@SetupState.finish()

        override fun cancel() = this@SetupState.cancel()
    }

    private fun finish() {
        val open = current ?: return
        val answers = registry.find(open.moduleId)?.setup?.answers.orEmpty()
        current = null
        // A data source already saved the answer.
        if (answers.isEmpty()) return
        var found = false
        change(
            { layout ->
                found = layout.instances.any(open::isFor)
                layout.configuring(open.instanceId.orEmpty()) { it.withAnswers(answers, from = open.draft) }
            },
            { saved ->
                when {
                    saved && found -> Unit

                    // Opens again below the line that says so, for the user to try again.
                    !saved && current == null -> current = open.copy(waiting = false, result = null)

                    else -> free(open)
                }
            }
        )
    }

    private fun free(open: OpenSetup) {
        val setup = registry.find(open.moduleId)?.setup ?: return
        scope.launch { setup.onCancelled(open.draft) }
    }

    private fun updateCurrent(change: (OpenSetup) -> OpenSetup) {
        current = current?.let(change)
    }
}

/** Saved with the screen, because Android may close Breu while a system screen is open. */
@Serializable
internal data class OpenSetup(
    /** Null for one that was opened from the settings of Breu, which is of no instance. */
    val instanceId: String?,
    val moduleId: String,
    val draft: ModuleSettings = ModuleSettings(),
    /** How many system screens were opened. Tells two equal results apart. */
    val screens: Int = 0,
    /** Whether the last one has not answered yet. */
    val waiting: Boolean = false,
    /** Kept until the module has handled it. */
    val result: ScreenResult? = null
) {
    fun isFor(instance: ModuleInstance) = instance.id == instanceId && instance.moduleId == moduleId

    fun answeredWith(result: ScreenResult) = copy(waiting = false, result = result)
}

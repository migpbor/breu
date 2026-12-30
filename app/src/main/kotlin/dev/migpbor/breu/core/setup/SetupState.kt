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
import dev.migpbor.breu.data.permissions.PermissionSource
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
 * @param permissions null where no module asks for a permission.
 * @param wasRefusedOnce whether the user refused a permission and Android still shows its question.
 */
class SetupState(
    private val registry: ModuleRegistry,
    private val scope: CoroutineScope,
    private val openScreen: (SystemScreen) -> Boolean,
    private val change: (change: (Layout) -> Layout, onEnd: (saved: Boolean) -> Unit) -> Unit,
    private val permissions: PermissionSource? = null,
    private val wasRefusedOnce: (permission: String) -> Boolean = { false }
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
    fun onScreenClosed(result: ScreenResult) = updateCurrent {
        when {
            !it.waiting -> it

            // The settings of Android do not say what the user did there.
            it.asked != null -> it.answeredWith(ScreenResult(permissions?.isGranted(it.asked.permission) == true))

            else -> it.answeredWith(result)
        }
    }

    /** The question about a permission ended, also when something else ended it and the user did not answer. */
    fun onQuestionClosed(wasAnswered: Boolean) {
        if (!wasAnswered) updateCurrent { it.copy(asked = null) }
        onScreenClosed(ScreenResult(accepted = false))
    }

    /** Null when no setup is open. */
    fun save(): String? = current?.let(Json::encodeToString)

    fun restore(saved: String) {
        current = Json.decodeFromString<OpenSetup>(saved)
    }

    /** Hands the result to the module. If this is cancelled halfway, the result stays for the next call. */
    internal suspend fun deliverResult(setup: ModuleSetup, session: SetupSession) {
        val open = current ?: return
        val result = open.result ?: return
        if (open.asked != null && !endsQuestion(open, open.asked, result)) return
        setup.onResult(session, result)
        // The module may have opened another screen, whose result must stay.
        updateCurrent { if (it.screens == open.screens) it.copy(result = null) else it }
    }

    /**
     * Whether [result] is the answer about a permission. When Android did not show its question any more, it is not, and
     * the settings of Android open. Then the user had not refused only once, neither before the question nor after it.
     */
    private suspend fun endsQuestion(open: OpenSetup, asked: AskedPermission, result: ScreenResult): Boolean {
        val permission = asked.permission
        if (!asked.inSettings) {
            val mayBeSilent = !result.accepted && !asked.refusedBefore && !wasRefusedOnce(permission)
            val wasSilent = mayBeSilent && permissions?.wasAsked(permission) == true
            // The setup was left, or went on, while the file was read.
            if (current?.isAtTheSameScreenAs(open) != true) return false
            if (wasSilent) {
                permissions?.let { show(it.settings, asked.copy(inSettings = true)) }
                return false
            }
            // Together with the line below, so that a second call for the same answer does not find it as an earlier one.
            scope.launch { permissions?.rememberAsked(permission) }
        }
        updateCurrent { it.copy(asked = null) }
        return true
    }

    private fun show(screen: SystemScreen, asked: AskedPermission? = null) {
        // A second tap before the screen covers this one.
        if (current?.waiting != false) return
        updateCurrent { it.copy(screens = it.screens + 1, waiting = true, result = null, asked = asked) }
        if (!openScreen(screen)) onScreenClosed(ScreenResult(accepted = false))
    }

    internal fun session(instance: ModuleInstance): SetupSession = object : SetupSession {
        override val settings = instance.settings

        override var draft: ModuleSettings
            get() = current?.draft ?: ModuleSettings()
            set(value) = updateCurrent { it.copy(draft = value) }

        override fun open(screen: SystemScreen) = show(screen)

        override fun ask(permission: String) {
            val source = permissions ?: return
            show(source.question(permission), AskedPermission(permission, refusedBefore = wasRefusedOnce(permission)))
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
    val result: ScreenResult? = null,
    /** What the last system screen asks for, until its answer is known. Null for any other screen. */
    val asked: AskedPermission? = null
) {
    fun isFor(instance: ModuleInstance) = instance.id == instanceId && instance.moduleId == moduleId

    fun isAtTheSameScreenAs(other: OpenSetup) =
        instanceId == other.instanceId && moduleId == other.moduleId && screens == other.screens

    fun answeredWith(result: ScreenResult) = copy(waiting = false, result = result)
}

/**
 * @param refusedBefore whether the user had refused it once before the question.
 * @param inSettings whether the settings of Android are open for it, and not the question.
 */
@Serializable
internal data class AskedPermission(val permission: String, val refusedBefore: Boolean, val inSettings: Boolean = false)

package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.data.SystemScreen
import kotlinx.serialization.Serializable

/**
 * What a module asks before it can work, in one or more steps. It starts right after the user adds the module, from a
 * [SetupLine] on the page and from the module's settings, where the user can change the answer.
 *
 * The answer is saved in one of two places. An answer of one instance goes in the [SetupSession.draft], and
 * [SetupSession.finish] saves it. An answer that several modules share goes in their data source, which the module
 * calls before it finishes.
 */
interface ModuleSetup {
    /** The title of the setup, and the button that starts it in the module's settings. */
    @get:StringRes
    val name: Int

    /** What the setup saves in the instance's settings. Empty when a data source keeps the answer. */
    val answers: List<SetupAnswer>
        get() = emptyList()

    /**
     * Whether a data source saves each change as the user makes it, as edit mode does. There is nothing to cancel then,
     * so the button that closes the setup says that the user is done.
     */
    val savesAtOnce: Boolean
        get() = false

    /**
     * The same in the modules whose setups save one shared answer. On a page only the first of them asks for it: the
     * others see [LocalSetupAsked] and hide.
     */
    val sharedId: String?
        get() = null

    /**
     * Ways into the setup that the menu of the module and its row in edit mode have too. Empty for a setup that the
     * user seldom needs again.
     */
    val entries: List<SetupEntry>
        get() = emptyList()

    /**
     * What the answers of now mean, in a few words, for the line below the button that starts the setup. Null when there
     * is nothing to say, and empty while it is not known yet, which keeps the place of the line.
     */
    @Composable
    fun status(): String? = null

    /** The title of the step of [session], when it is about something else than the setup itself. */
    @StringRes
    fun titleOf(session: SetupSession): Int = name

    /** Whether to start right after the user adds the module. False when a shared answer already exists. */
    suspend fun startsWhenAdded(): Boolean = true

    /**
     * Whether the step of [session] is a screen of its own, from edge to edge and without the title and the button that
     * closes the setup. Such a step must have its own way back. Read while drawing, so it can depend on the draft.
     */
    fun fillsScreen(session: SetupSession): Boolean = false

    /**
     * Whether the step of [session] is a question with buttons of its own to confirm and to give up, such as the name of
     * something new. The button that closes the setup is not there then, because it would say the same as one of them.
     */
    fun isQuestion(session: SetupSession): Boolean = false

    /** The step to show in Breu's own screen. As on a page, the height is limited, so a long step must scroll. */
    @Composable
    fun Content(session: SetupSession, modifier: Modifier)

    /**
     * A system screen that [SetupSession.open] started was closed. Runs again from the start if Android rebuilds the
     * launcher before it ends, so call [SetupSession.open], [SetupSession.finish] or [SetupSession.cancel] last.
     */
    suspend fun onResult(session: SetupSession, result: ScreenResult) = Unit

    /** The setup ended without saving [draft]. Frees what the draft reserved. The saved answer stays as it was. */
    suspend fun onCancelled(draft: ModuleSettings) = Unit
}

/** @param draft what the setup starts with, to go straight to one of its steps. */
class SetupEntry(@param:StringRes val label: Int, val draft: ModuleSettings = ModuleSettings())

/** One setup in progress. It survives the launcher being rebuilt while a system screen is open. */
interface SetupSession {
    /** The instance's saved settings, with the answer of an earlier setup if there is one. */
    val settings: ModuleSettings

    /**
     * What the user chose so far. Starts empty, or with the draft of a [SetupEntry]. Only the values in [ModuleSetup.answers] are saved at the end, so it can
     * also hold what only the setup needs, such as the current step.
     */
    var draft: ModuleSettings

    /** Opens a screen outside Breu. [ModuleSetup.onResult] gets what it answers. */
    fun open(screen: SystemScreen)

    /**
     * Asks the user for an Android [permission], which the manifest must have. When Android no longer shows its question,
     * because the user refused it twice, this opens the page of Breu in the settings of Android. [ModuleSetup.onResult]
     * gets whether the permission is granted in the end.
     */
    fun ask(permission: String)

    /** Saves the answers in [draft] and closes the setup. */
    fun finish()

    /** Closes the setup and changes nothing. */
    fun cancel()
}

/**
 * What a system screen answered.
 *
 * @param accepted false when the user went back, or when the screen could not be opened. For a permission, whether it is
 * granted.
 * @param uri what the user picked, for a screen that picks something.
 */
@Serializable
data class ScreenResult(val accepted: Boolean, val uri: String? = null)

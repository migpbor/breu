package dev.migpbor.breu.modules.tasks

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.tasks.ReminderPermission
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.SectionTitle
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Asks for what the reminders need, one step for each. A step is left out when Android has already allowed it, and
 * refusing one goes on to the next. Android keeps the answers, so nothing is saved here.
 *
 * @param missing what the screens showed last.
 */
internal class RemindersSetup(
    private val permissions: ReminderPermissions,
    private val missing: LastKnown<Set<ReminderPermission>>
) : ModuleSetup {
    override val name = R.string.task_reminders

    /** What Android was told is not taken back. */
    override val savesAtOnce = true

    override suspend fun startsWhenAdded() = permissions.missing().isNotEmpty()

    @Composable
    override fun status(): String = missing.value()?.let { stringResource(it.inWords) }.orEmpty()

    /** Each step has its own way to go on without allowing anything. */
    override fun isQuestion(session: SetupSession) = stepOf(session) != null

    /** Null when nothing is missing. */
    private fun stepOf(session: SetupSession): ReminderPermission? =
        ReminderPermission.entries.find { it.name == session.draft[step] } ?: next(after = null)

    private fun next(after: ReminderPermission?): ReminderPermission? =
        permissions.missing().filter { after == null || it > after }.minOrNull()

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) = Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
    ) {
        when (val current = stepOf(session)) {
            null -> Explanation(R.string.reminders_on_time)

            ReminderPermission.Notify -> {
                SectionTitle(stringResource(R.string.show_reminders))
                Explanation(R.string.show_reminders_why)
                Answers(session, current) { session.ask(ReminderPermissions.NOTIFICATIONS) }
            }

            ReminderPermission.OnTime -> {
                SectionTitle(stringResource(R.string.remind_on_time))
                Explanation(R.string.remind_on_time_why)
                Answers(session, current) { session.open(permissions.exactAlarms) }
            }
        }
    }

    @Composable
    private fun Answers(session: SetupSession, current: ReminderPermission, onAllow: () -> Unit) = Column {
        Entry(
            label = stringResource(R.string.allow),
            onClick = {
                // Once it is allowed it is no longer missing, and the answer must still find its step.
                session.draft = session.draft.with(step, current.name)
                onAllow()
            },
            strong = true
        )
        Entry(label = stringResource(R.string.not_now), onClick = { leave(session, current) })
    }

    /** Allowed or not, the next step does not depend on it. */
    override suspend fun onResult(session: SetupSession, result: ScreenResult) {
        stepOf(session)?.let { leave(session, it) }
    }

    private fun leave(session: SetupSession, current: ReminderPermission) {
        val next = next(after = current)
        if (next == null) session.finish() else session.draft = session.draft.with(step, next.name)
    }

    private companion object {
        /** Only for the setup, so it is never in the layout. */
        val step = SetupAnswer(key = "step")
    }
}

/** What happens to the reminders without these permissions. */
@get:StringRes
private val Set<ReminderPermission>.inWords: Int
    get() = when {
        ReminderPermission.Notify in this -> R.string.reminders_not_shown
        ReminderPermission.OnTime in this -> R.string.reminders_late
        else -> R.string.reminders_on_time
    }

/** The same with what a tap does, or null when nothing is missing. */
@get:StringRes
internal val Set<ReminderPermission>.lineOnPage: Int?
    get() = when {
        ReminderPermission.Notify in this -> R.string.reminders_not_shown_tap
        ReminderPermission.OnTime in this -> R.string.reminders_late_tap
        else -> null
    }

@Composable
private fun Explanation(@StringRes text: Int) = Text(stringResource(text), style = BreuTheme.typography.body)

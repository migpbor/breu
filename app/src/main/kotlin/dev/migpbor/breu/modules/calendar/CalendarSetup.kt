package dev.migpbor.breu.modules.calendar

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
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.theme.BreuTheme

/** Asks for the permission to read the calendars. Android keeps the answer, so nothing is saved here. */
internal class CalendarSetup(private val permissions: PermissionSource, private val permission: String) : ModuleSetup {
    private val granted = LastKnown(permissions.granted(permission))

    override val name = R.string.calendar_access

    /** What Android was told is not taken back. */
    override val savesAtOnce = true

    override suspend fun startsWhenAdded() = !permissions.isGranted(permission)

    @Composable
    override fun status(): String = granted.value()
        ?.let { stringResource(if (it) R.string.calendar_allowed else R.string.calendar_not_allowed) }.orEmpty()

    /** The step has its own way to go on without allowing anything. */
    override fun isQuestion(session: SetupSession) = !permissions.isGranted(permission)

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) = Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
    ) {
        val asks = isQuestion(session)
        Text(
            text = stringResource(if (asks) R.string.calendar_access_why else R.string.calendar_allowed),
            style = BreuTheme.typography.body
        )
        if (asks) {
            Column {
                Entry(stringResource(R.string.allow), onClick = { session.ask(permission) }, strong = true)
                Entry(stringResource(R.string.not_now), onClick = session::finish)
            }
        }
    }

    /** Allowed or not, the module works. */
    override suspend fun onResult(session: SetupSession, result: ScreenResult) = session.finish()
}

package dev.migpbor.breu.preview

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.notifications.NotificationsNow
import dev.migpbor.breu.data.notifications.PhoneNotification
import dev.migpbor.breu.data.notifications.countingGroupsOnce
import dev.migpbor.breu.ui.theme.BreuTheme
import java.util.Date

/** @param now null until it is read. */
@Composable
internal fun NotificationsScreen(
    now: DataResult<NotificationsNow>?,
    onTurnOn: () -> Unit,
    onAllow: () -> Unit,
    onTurnOff: () -> Unit
) = Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(BreuTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
    ) {
        Text(text = stringResource(R.string.notifications_title), style = BreuTheme.typography.pageTitle)
        val state = (now as? DataResult.Ok)?.value
        when (state) {
            NotificationsNow.Off -> QuietLine(stringResource(R.string.notifications_off))

            NotificationsNow.NotAllowed -> QuietLine(stringResource(R.string.notifications_not_allowed))

            NotificationsNow.Waiting -> QuietLine(stringResource(R.string.notifications_waiting))

            is NotificationsNow.Shown ->
                QuietLine(stringResource(R.string.notifications_count, state.notifications.countingGroupsOnce()))

            null -> if (now != null) QuietLine(stringResource(R.string.notifications_unreadable))
        }
        if (state == NotificationsNow.Off) {
            TapRow(stringResource(R.string.notifications_turn_on), BreuTheme.typography.label, onTurnOn)
        } else if (now != null) {
            // Also while it is allowed, to take it back.
            TapRow(stringResource(R.string.notifications_access), BreuTheme.typography.label, onAllow)
            TapRow(stringResource(R.string.notifications_turn_off), BreuTheme.typography.label, onTurnOff)
        }
        if (state is NotificationsNow.Shown) state.notifications.forEach { NotificationLines(it) }
    }
}

@Composable
private fun NotificationLines(notification: PhoneNotification) = Column {
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(notification.millis))
    QuietLine(stringResource(R.string.notifications_app_and_time, notification.packageName, time))
    notification.title?.let { Text(text = it, style = BreuTheme.typography.body) }
    notification.text?.let { Text(text = it, style = BreuTheme.typography.bodySmall) }
    if (notification.buttons.isNotEmpty()) {
        QuietLine(stringResource(R.string.notifications_buttons, notification.buttons.joinToString()))
    }
}

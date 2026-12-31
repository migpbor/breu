package dev.migpbor.breu.modules.calendar

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ApplicationProvider
import dev.migpbor.breu.R
import org.robolectric.Shadows.shadowOf

/** A line of the list that opens an event in the calendar app. */
internal val isEvent = SemanticsMatcher("Opens an event") {
    val open = ApplicationProvider.getApplicationContext<Application>().getString(R.string.open_event)
    it.config.getOrNull(SemanticsActions.OnClick)?.label == open
}

/** The page is ready before the open calendar on it has read anything. */
internal fun ComposeTestRule.waitForCalendar() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val lines = listOf(
        R.string.no_events,
        R.string.no_calendars,
        R.string.calendar_unreadable,
        R.string.calendar_tasks_unreadable,
        R.string.calendar_not_allowed_tap
    )
    val read = lines.fold(isEvent or isToggleable()) { any, line -> any or hasText(app.getString(line)) }
    waitUntil("The events are read", timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        waitForIdle()
        onAllNodes(read).fetchSemanticsNodes().isNotEmpty()
    }
}

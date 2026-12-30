package dev.migpbor.breu.modules.tasks

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ApplicationProvider
import dev.migpbor.breu.R
import org.robolectric.Shadows.shadowOf

/** The database answers in its own thread, so the page is ready before the open tasks module on it has read anything. */
internal fun ComposeTestRule.waitForTasks() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val module = hasContentDescription(app.getString(R.string.new_task))
    val read = isToggleable() or hasText(app.getString(R.string.no_tasks)) or
        hasText(app.getString(R.string.tasks_unreadable))
    onNode(module).assertExists()
    waitUntil("The tasks are read", timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        waitForIdle()
        onAllNodes(read).fetchSemanticsNodes().isNotEmpty()
    }
}

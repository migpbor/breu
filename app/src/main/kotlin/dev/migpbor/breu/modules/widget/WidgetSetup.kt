package dev.migpbor.breu.modules.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.widgets.Widget
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The user picks a widget, lets Breu show it, and goes through its own configuration when it has one. */
internal class WidgetSetup(private val widgets: WidgetSource) : ModuleSetup {
    override val name = R.string.choose_widget
    override val answers = listOf(widgetId)

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) {
        if (session.draft[step] == Step.Chosen.name) {
            // Only seen when the choice could not be saved.
            TextButton(onClick = session::finish, modifier = modifier) { Text(stringResource(R.string.use_widget)) }
            return
        }
        // Null until the list is read.
        val result by produceState<DataResult<List<Widget>>?>(initialValue = null) { value = widgets.installed() }
        when (val current = result) {
            null -> Unit
            is DataResult.Ok -> WidgetList(current.value, onChoose = { choose(session, it) }, modifier)
            DataResult.Missing -> QuietLine(stringResource(R.string.no_widgets), modifier)
            DataResult.Invalid -> QuietLine(stringResource(R.string.widgets_unreadable), modifier)
        }
    }

    /** Never waits, so that the setup cannot end between reserving the widget and writing it in the draft. */
    private fun choose(session: SetupSession, widget: Widget) {
        // A second tap before the system screen covers the list.
        if (session.draft[widgetId] != null) return
        val id = (widgets.reserve() as? DataResult.Ok)?.value ?: return session.cancel()
        session.draft = session.draft.with(widgetId, id.toString())
        when (widgets.bind(id, widget)) {
            DataResult.Ok(true) -> configure(session, id)
            DataResult.Ok(false) -> session.open(widgets.permissionScreen(id, widget))
            else -> session.cancel()
        }
    }

    override suspend fun onResult(session: SetupSession, result: ScreenResult) {
        val id = widgetIn(session.draft)
        when {
            !result.accepted || id == null -> session.cancel()
            session.draft[step] == Step.Configuring.name -> finish(session)
            else -> configure(session, id)
        }
    }

    private fun configure(session: SetupSession, id: Int) {
        when (val screen = widgets.configurationScreen(id)) {
            is DataResult.Ok -> {
                session.draft = session.draft.with(step, Step.Configuring.name)
                session.open(screen.value)
            }

            DataResult.Missing -> finish(session)

            DataResult.Invalid -> session.cancel()
        }
    }

    private fun finish(session: SetupSession) {
        session.draft = session.draft.with(step, Step.Chosen.name)
        session.finish()
    }

    override suspend fun onCancelled(draft: ModuleSettings) {
        widgetIn(draft)?.let { widgets.free(it) }
    }

    companion object {
        /** The number that Android gave the widget. */
        val widgetId = SetupAnswer("widget_id")

        fun widgetIn(settings: ModuleSettings): Int? = settings[widgetId]?.toIntOrNull()

        /** Only for the setup, so it is never saved. */
        private val step = SetupAnswer(key = "step")
    }
}

private enum class Step { Configuring, Chosen }

/** The widgets of each app, below its name. */
@Composable
private fun WidgetList(widgets: List<Widget>, onChoose: (Widget) -> Unit, modifier: Modifier = Modifier) {
    // By package, because two apps can have the same name.
    val apps = remember(widgets) { widgets.groupBy { it.provider.substringBefore('/') } }
    LazyColumn(modifier) {
        apps.forEach { (app, ofApp) ->
            item(key = app) {
                Text(
                    text = ofApp.first().appLabel,
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.padding(top = Spacing.medium).semantics { heading() }
                )
            }
            items(ofApp, key = { it.provider }) { widget ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onChoose(widget) }
                            .minimumInteractiveComponentSize()
                            .padding(vertical = Spacing.small),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(text = widget.label, style = BreuTheme.typography.body)
                }
            }
        }
    }
}

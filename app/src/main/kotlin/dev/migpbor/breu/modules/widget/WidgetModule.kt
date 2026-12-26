package dev.migpbor.breu.modules.widget

import android.graphics.Paint
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LocalEditPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.Spacing

/** A slot for one widget of another app. */
class WidgetModule(private val widgets: WidgetSource) : BreuModule {
    override val id = "widget"
    override val name = R.string.widget
    override val description = R.string.widget_description
    override val settings = listOf(WidgetHeight.setting, color)
    override val batteryNote = R.string.live_widgets_note

    /** Android asks for each widget during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = WidgetSetup(widgets)

    override suspend fun onRemoved(settings: ModuleSettings) {
        WidgetSetup.widgetIn(settings)?.let { widgets.free(it) }
    }

    override suspend fun onReconfigured(before: ModuleSettings, after: ModuleSettings) {
        if (WidgetSetup.widgetIn(before) != WidgetSetup.widgetIn(after)) onRemoved(before)
    }

    override suspend fun freeLeftovers(inUse: List<ModuleSettings>) =
        widgets.freeAllExcept(inUse.mapNotNull(WidgetSetup::widgetIn).toSet())

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val widget = WidgetSetup.widgetIn(settings)
        if (widget == null) {
            SetupLine(stringResource(R.string.no_widget), modifier)
        } else {
            key(widget) { Slot(widget, settings, modifier) }
        }
    }

    @Composable
    private fun Slot(widget: Int, settings: ModuleSettings, modifier: Modifier) {
        // Null until the widget is found. Stops listening while the launcher is not on screen.
        val result by remember { widgets.widget(widget) }.collectAsStateWithLifecycle(initialValue = null)
        val policy = if (settings[color]) ColorPolicy(setOf(ColorContent.Widget)) else BreuTheme.colorPolicy
        val filter = policy.imageFilter(ColorContent.Widget)
        val height = WidgetHeight.of(settings[WidgetHeight.setting]).height
        var frame by remember { mutableStateOf<WidgetFrame?>(null) }
        when (result) {
            null -> Box(modifier.height(height))

            is DataResult.Ok -> AndroidView(
                factory = { context -> WidgetFrame(context, widgets.createView(context, widget)).also { frame = it } },
                // A widget may draw more than the slot has room for, and must not cover the next module.
                modifier =
                    modifier
                        .height(height)
                        .clipToBounds()
                        .widgetGestures(frame = { frame }, onLongPress = LocalEditPage.current),
                onRelease = { widgets.releaseView() },
                update = { it.drawWith(filter) }
            )

            // Its app was uninstalled or disabled.
            DataResult.Missing -> SetupLine(stringResource(R.string.widget_gone), modifier)

            DataResult.Invalid -> QuietLine(stringResource(R.string.widget_unreadable), modifier)
        }
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val color =
            Setting.Toggle(key = "color", label = R.string.widget_color, default = false, batteryImpact = true)
    }
}

/** The other app draws the widget, so the filter goes over the whole view. */
private fun View.drawWith(filter: ColorFilter?) {
    if (filter == null) {
        setLayerType(View.LAYER_TYPE_NONE, null)
    } else {
        setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = filter.asAndroidColorFilter() })
    }
}

@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(vertical = Spacing.small)
)

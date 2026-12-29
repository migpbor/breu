package dev.migpbor.breu.modules.widget

import android.graphics.Paint
import android.view.View
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.LastKnownByKey
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalOnScreen
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy

/** A slot for one widget of another app. */
class WidgetModule(private val widgets: WidgetSource) : BreuModule {
    override val id = "widget"
    override val name = R.string.widget
    override val description = R.string.widget_description
    override val settings = listOf(color)
    override val sizes = ModuleSizes(minimum = ModuleSize(6, ModuleWidth.Half), default = ModuleSize(9))
    override val batteryNote = R.string.live_widgets_note
    override val bringsItsColors = true

    /** Android asks for each widget during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = WidgetSetup(widgets)

    private val states = LastKnownByKey(widgets::widget)
    private val chosen = LastKnownByKey(widgets::chosen)

    override fun firstSize(settings: ModuleSettings): ModuleSize {
        val old = OldHeight.entries.find { it.id == settings[oldHeight] }
        return if (old == null) sizes.default else ModuleSize(old.rows)
    }

    override fun smallestContent(settings: ModuleSettings): DpSize {
        val size = WidgetSetup.widgetIn(settings)?.let(widgets::smallestSize)
        return if (size is DataResult.Ok) DpSize(size.value.width.dp, size.value.height.dp) else DpSize.Zero
    }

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
        // Null until the widget is found. Stops listening while the module is not on screen.
        val result = states[widget].value()
        val onScreen = LocalOnScreen.current
        val policy = if (settings[color]) ColorPolicy(setOf(ColorContent.Widget)) else BreuTheme.colorPolicy
        val filter = policy.imageFilter(ColorContent.Widget)
        var frame by remember { mutableStateOf<WidgetFrame?>(null) }
        when (result) {
            null -> Loading(modifier)

            is DataResult.Ok -> AndroidView(
                factory = { context -> WidgetFrame(context, widgets.createView(context, widget)).also { frame = it } },
                // A widget may draw more than the slot has room for, and must not cover the next module.
                modifier =
                    modifier
                        .fillMaxHeight()
                        .clipToBounds()
                        .widgetGestures(frame = { frame }, onLongPress = LocalPressMenu.current::open),
                onRelease = { widgets.releaseView(it.widget) },
                update = {
                    it.drawWith(filter)
                    it.isOnScreen = onScreen
                    widgets.pauseView(it.widget, paused = !onScreen)
                }
            )

            // Its app was uninstalled or disabled.
            DataResult.Missing -> SetupLine(stringResource(R.string.widget_gone), modifier)

            DataResult.Invalid -> SetupLine(stringResource(R.string.widget_unreadable), modifier)
        }
    }

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.widget, color, settings)

    @Composable
    override fun nameOf(settings: ModuleSettings): String? {
        val widget = WidgetSetup.widgetIn(settings) ?: return null
        return key(widget) { (chosen[widget].value() as? DataResult.Ok)?.value?.name }
    }

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        nameOf(settings) ?: (summary(settings) as? ModuleSummary.Line)?.text.orEmpty()

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val widget = WidgetSetup.widgetIn(settings) ?: return ModuleSummary.Line(stringResource(R.string.no_widget))
        return key(widget) {
            // Null until the name is read. Reads again each time the module comes back on screen.
            when (val current = chosen[widget].value()) {
                null -> ModuleSummary.NameOnly

                // The page says the name of the widget in place of the one of the module.
                is DataResult.Ok -> current.value.otherAppLabel?.let { ModuleSummary.Line(it) }
                    ?: ModuleSummary.NameOnly

                DataResult.Missing -> ModuleSummary.Line(stringResource(R.string.widget_gone))

                DataResult.Invalid -> ModuleSummary.Line(stringResource(R.string.widget_unreadable))
            }
        }
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val color =
            Setting.Toggle(key = "color", label = R.string.widget_color, default = false, batteryImpact = true)

        /** The [OldHeight] of a slot. */
        private val oldHeight = SetupAnswer(key = "height")
    }
}

/** What a slot had before version 3 of the layout, instead of a size. */
private enum class OldHeight(val id: String, val rows: Int) {
    Small(id = "small", rows = 6),
    Medium(id = "medium", rows = 9),
    Large(id = "large", rows = 15)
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
    modifier = modifier.padding(vertical = BreuTheme.spacing.small)
)

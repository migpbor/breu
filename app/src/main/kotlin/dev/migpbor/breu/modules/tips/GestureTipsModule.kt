package dev.migpbor.breu.modules.tips

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tips.Gesture
import dev.migpbor.breu.data.tips.GestureTipsSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/**
 * One quiet line about one gesture at a time. Making the gesture, or a tap on the line, goes on to the next one, and
 * after the last one the module hides itself for good.
 */
class GestureTipsModule(private val tips: GestureTipsSource) : BreuModule {
    override val id = "gesture_tips"
    override val name = R.string.gesture_tips
    override val description = R.string.gesture_tips_description
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
    override val permissions = emptySet<String>()

    /** Someone who already knows the gestures would add a module that shows nothing. */
    override val canBeAdded = false

    private val next = LastKnown(tips.next)

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse {
        val hidden = (next.value() as? DataResult.Ok)?.value == null
        return remember(hidden) {
            object : HeightUse {
                override fun least(place: IntSize, spacing: Spacing) = if (hidden) 0 else place.height
            }
        }
    }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val gesture = when (val current = next.value()) {
            null -> return Loading(modifier)
            is DataResult.Ok -> current.value
            else -> return
        }
        Box(
            modifier =
                modifier
                    .combinedClickable(
                        onClickLabel = stringResource(R.string.dismiss_tip),
                        onLongClickLabel = stringResource(R.string.open_menu),
                        onLongClick = LocalPressMenu.current::open,
                        onClick = { tips.done(gesture) }
                    ).minimumInteractiveComponentSize(),
            contentAlignment = Alignment.CenterStart
        ) {
            val style = BreuTheme.typography.bodySmall
            Text(
                text = stringResource(gesture.tip),
                // In proportion to the letters, which get smaller when large text would not fit in the row.
                style = style.copy(lineHeight = (style.lineHeight.value / style.fontSize.value).em),
                autoSize = TextAutoSize.StepBased(
                    minFontSize = BreuTheme.typography.caption.fontSize / 2,
                    maxFontSize = style.fontSize,
                    stepSize = 1.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val gesture = (next.value() as? DataResult.Ok)?.value ?: return ModuleSummary.Hidden
        return ModuleSummary.Line(stringResource(gesture.tip))
    }
}

@get:StringRes
private val Gesture.tip: Int
    get() = when (this) {
        Gesture.Search -> R.string.tip_search
        Gesture.Index -> R.string.tip_index
        Gesture.LongPress -> R.string.tip_long_press
    }

package dev.migpbor.breu.core.nav

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalUndoOffers
import dev.migpbor.breu.core.module.UndoOffer
import dev.migpbor.breu.core.module.UndoOffers
import dev.migpbor.breu.core.module.popupArea
import dev.migpbor.breu.ui.settings.LARGE_TEXT
import dev.migpbor.breu.ui.theme.BreuNotice
import dev.migpbor.breu.ui.theme.BreuNoticeButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Draws [content] and, over it, the line of [offers]. Leaving Breu ends the line, and so it does the one that waits for
 * its change to be saved. Home only pauses Breu for a moment, so a line that is already there stays, and so it does when
 * the phone is turned.
 */
@Composable
internal fun UndoHost(offers: UndoOffers, content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    val turning = { activity?.isChangingConfigurations == true }
    LifecycleResumeEffect(offers) { onPauseOrDispose { if (!turning()) offers.endWaiting() } }
    LifecycleStartEffect(offers) { onStopOrDispose { if (!turning()) offers.end() } }
    val accessibility = LocalAccessibilityManager.current
    SideEffect {
        accessibility?.let {
            offers.millis = it.calculateRecommendedTimeoutMillis(UndoOffers.UNDO_MILLIS, containsControls = true)
        }
    }
    CompositionLocalProvider(LocalUndoOffers provides offers) {
        Box(Modifier.fillMaxSize()) {
            content()
            offers.current?.let { UndoWindow(it, offers::undo) }
        }
    }
}

/**
 * One line at the bottom of the screen, over whatever is open there and as wide as what a page shows. It leaves the
 * focus and every other touch to what is below.
 */
@Composable
private fun UndoWindow(offer: UndoOffer, onUndo: () -> Unit) {
    val margins = BreuTheme.margins
    val area = popupArea(left = margins.left, right = margins.right)
    val position = remember(area) { AtBottom(area) }
    Popup(popupPositionProvider = position, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        val width = with(LocalDensity.current) { area.width.toDp() }
        BreuNotice(Modifier.width(width).semantics { liveRegion = LiveRegionMode.Polite }) {
            val text = if (offer.name == null) stringResource(offer.text) else stringResource(offer.text, offer.name)
            val space = BreuTheme.spacing
            // The button has its own room around it.
            if (LocalDensity.current.fontScale >= LARGE_TEXT) {
                Column(Modifier.fillMaxWidth().padding(start = space.medium, top = space.medium)) {
                    Text(text, Modifier.padding(end = space.medium), style = BreuTheme.typography.filter)
                    BreuNoticeButton(stringResource(R.string.undo), onUndo, Modifier.align(Alignment.End))
                }
            } else {
                Row(
                    modifier = Modifier.heightIn(min = LineHeight).padding(start = space.medium),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = text,
                        style = BreuTheme.typography.filter,
                        modifier = Modifier.weight(1f).padding(vertical = space.small)
                    )
                    BreuNoticeButton(stringResource(R.string.undo), onUndo)
                }
            }
        }
    }
}

/** As in docs/design/settings/edit-page. */
private val LineHeight = 56.dp

private data class AtBottom(private val area: IntRect) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(x = area.left, y = area.bottom - popupContentSize.height)
}

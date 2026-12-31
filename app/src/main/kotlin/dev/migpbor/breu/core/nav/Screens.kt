package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.data.focus.PausedApp
import dev.migpbor.breu.data.start.FirstRunStep

/** Which screen of the launcher it is, whatever its details are. */
enum class ScreenKind {
    Pages,
    Search,
    Settings,
    PageList,
    EditFromPages,
    Appearance,
    Themes,
    PositionAndSpace,
    AppSettings,
    FocusSettings,
    ButtonSettings,
    Restore,
    Help,
    Edit,
    Setup,
    Module,
    Pause,
    FirstRunTheme,
    FirstRunNavigation,
    FirstRunApps,
    FirstRunColor
}

/** The screens of the settings of Breu. The names are saved while Android rebuilds the launcher. */
enum class SettingsPage(internal val kind: ScreenKind) {
    Home(ScreenKind.Settings),
    Pages(ScreenKind.PageList),
    EditPage(ScreenKind.EditFromPages),
    Appearance(ScreenKind.Appearance),
    Themes(ScreenKind.Themes),
    PositionAndSpace(ScreenKind.PositionAndSpace),
    Apps(ScreenKind.AppSettings),
    Focus(ScreenKind.FocusSettings),
    Button(ScreenKind.ButtonSettings),
    Restore(ScreenKind.Restore),
    Help(ScreenKind.Help)
}

/** One of the screens of the launcher, with what it needs to stay drawn while another one fades in over it. */
sealed class LauncherScreen(val kind: ScreenKind) {
    /** @param indexOpen whether the list of every app is over the page. */
    data class Pages(val indexOpen: Boolean) : LauncherScreen(ScreenKind.Pages)

    data object Search : LauncherScreen(ScreenKind.Search)

    data class Settings(val page: SettingsPage) : LauncherScreen(page.kind)

    data object Edit : LauncherScreen(ScreenKind.Edit)

    data class Setup(val placed: PlacedModule) : LauncherScreen(ScreenKind.Setup)

    /** The screen that [placed] opened over the page. */
    data class Module(val placed: PlacedModule, val about: String) : LauncherScreen(ScreenKind.Module)

    /** @param indexOpen whether the list of every app is over the page, for when the user goes back. */
    data class Pause(val paused: PausedApp, val indexOpen: Boolean) : LauncherScreen(ScreenKind.Pause)

    /** The setup of a new install, before its first page. Each step fades in over the one before. */
    data class FirstRun(val step: FirstRunStep) :
        LauncherScreen(
            when (step) {
                FirstRunStep.Theme -> ScreenKind.FirstRunTheme
                FirstRunStep.Navigation -> ScreenKind.FirstRunNavigation
                FirstRunStep.Apps -> ScreenKind.FirstRunApps
                FirstRunStep.Color -> ScreenKind.FirstRunColor
            }
        )
}

/** The screen of a module that is open: which instance opened it, and what for. */
data class OpenModuleScreen(val instanceId: String, val about: String)

/**
 * Draws [current]. The pages stay ready below the search, the settings and the screen of a module, so that they are back at once. Edit mode and
 * a setup may show the same widgets, and a widget has only one view, so the pages leave as soon as those are drawn, and
 * come back only when the user goes back to them.
 *
 * With motion, every screen but the pages fades in over the one before, except a search that [pull] brings or that was
 * below a pause.
 */
@Composable
fun LauncherScreens(
    current: LauncherScreen,
    pull: SearchPull,
    modifier: Modifier = Modifier,
    content: @Composable (LauncherScreen) -> Unit
) {
    val pulled = pull.isMoving && (current is LauncherScreen.Search || current is LauncherScreen.Pages)
    val fade = rememberFade(ByKind(current)) { from, to ->
        from.screen !is LauncherScreen.Pause && to.screen !is LauncherScreen.Pages &&
            !(to.screen is LauncherScreen.Search && pulled)
    }
    val below = fade.from?.screen
    val pages = current as? LauncherScreen.Pages
        ?: below as? LauncherScreen.Pages
        ?: LauncherScreen.Pages(indexOpen = current is LauncherScreen.Pause && current.indexOpen)
    val hadPages = remember { booleanArrayOf(false) }
    val keepsPages = current is LauncherScreen.Pages || below is LauncherScreen.Pages ||
        (hadPages[0] && !current.replacesPages && below?.replacesPages != true)
    SideEffect { hadPages[0] = keepsPages }
    val screens = listOfNotNull(
        pages.takeIf { keepsPages },
        below.takeUnless { it is LauncherScreen.Pages },
        current.takeUnless { it is LauncherScreen.Pages },
        LauncherScreen.Search.takeIf { pulled && current is LauncherScreen.Pages }
    )
    Box(with(pull) { modifier.fillMaxSize().measuresPull() }) {
        screens.forEach { screen ->
            key(screen.kind) {
                val inFront = screen.kind == current.kind
                val visible = inFront || screen == below || pulled
                val moves = when {
                    screen is LauncherScreen.Pages -> Modifier
                    screen is LauncherScreen.Search && pulled -> with(pull) { Modifier.pulledUp() }
                    inFront -> Modifier.fadesIn(fade)
                    else -> Modifier
                }
                ScreenLayer(onScreen = inFront, visible = { visible }, modifier = moves) { content(screen) }
            }
        }
    }
}

/** Whether it may show the same widgets as the pages. */
private val LauncherScreen.replacesPages
    get() = this is LauncherScreen.Edit || this is LauncherScreen.Setup || kind == ScreenKind.EditFromPages

/** Equal for every change that stays on the same screen. */
private class ByKind(val screen: LauncherScreen) {
    override fun equals(other: Any?) = other is ByKind && other.screen.kind == screen.kind

    override fun hashCode() = screen.kind.hashCode()
}

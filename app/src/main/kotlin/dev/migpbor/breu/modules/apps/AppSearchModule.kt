package dev.migpbor.breu.modules.apps

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.HoldPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/**
 * A text field that filters the app list on the same page. On a page without one it shows the results itself, because
 * a layout may have the search as its only way to reach the apps.
 */
class AppSearchModule(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource,
    private val search: AppSearch
) : BreuModule {
    override val id = AppAccess.APP_SEARCH
    override val name = R.string.app_search
    override val description = R.string.app_search_description
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(1, ModuleWidth.Half), default = ModuleSize(1))
    override val permissions = emptySet<String>()

    override fun onHome() = search.end()

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val activity = LocalActivity.current
        val focus = LocalFocusManager.current
        // Opening an app or leaving the page ends the search. Turning the phone does not.
        LifecycleStartEffect(search) {
            onStopOrDispose {
                if (activity?.isChangingConfigurations != true) {
                    search.input.clearText()
                    focus.clearFocus()
                }
            }
        }
        LaunchedEffect(search) { search.ended.collect { focus.clearFocus() } }
        val searching = search.query.isNotBlank()
        val showsResults = searching && search.visibleLists == 0
        if (searching) HoldPage(grows = showsResults)
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            SearchField(state = search.input, onDone = { focus.clearFocus() })
            if (showsResults) {
                AppList(
                    apps = apps,
                    icons = icons,
                    favorites = favorites,
                    query = search.query,
                    style = AppStyle.TextOnly
                )
            }
        }
    }
}

@Composable
private fun SearchField(state: TextFieldState, onDone: () -> Unit) {
    val hint = stringResource(R.string.search_apps)
    val colors = MaterialTheme.colorScheme
    Column {
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            textStyle = BreuTheme.typography.body.copy(color = colors.onBackground),
            cursorBrush = SolidColor(colors.onBackground),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            onKeyboardAction = { onDone() },
            decorator = { field ->
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                            .padding(vertical = Spacing.small),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (state.text.isEmpty()) {
                        Text(text = hint, style = BreuTheme.typography.body, color = colors.onSurfaceVariant)
                    }
                    field()
                }
            }
        )
        HorizontalDivider(thickness = Spacing.line, color = colors.outline)
    }
}

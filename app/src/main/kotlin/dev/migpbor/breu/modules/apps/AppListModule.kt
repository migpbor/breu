package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.HoldPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource

/** Every app in alphabetical order, or the ones that match the search module on the same page. */
class AppListModule(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource,
    private val search: AppSearch
) : BreuModule {
    override val id = AppAccess.APP_LIST
    override val name = R.string.app_list
    override val description = R.string.app_list_description
    override val settings = listOf(AppStyle.setting)
    override val sizes = ModuleSizes(ModuleSize(3, ModuleWidth.Half), default = ModuleSize(3), fillsPage = true)
    override val permissions = emptySet<String>()

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        DisposableEffect(search) {
            search.visibleLists++
            onDispose { search.visibleLists-- }
        }
        if (search.query.isNotBlank()) HoldPage(grows = true)
        AppList(
            apps = apps,
            icons = icons,
            favorites = favorites,
            query = search.query,
            style = AppStyle.of(settings[AppStyle.setting]),
            // Keeps its height while the search shortens it, so the modules below stay in place.
            modifier = modifier.fillMaxHeight()
        )
    }
}

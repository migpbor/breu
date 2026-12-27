package dev.migpbor.breu.modules.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource

/** The pinned apps, in the order they were pinned. Hides during a search, to leave the room to its results. */
class FavoritesModule(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource,
    private val search: AppSearch
) : BreuModule {
    override val id = "favorites"
    override val name = R.string.favorites
    override val description = R.string.favorites_description
    override val settings = listOf(AppStyle.setting)
    override val sizes = ModuleSizes(minimum = ModuleSize(2, ModuleWidth.Half), default = ModuleSize(3))
    override val permissions = emptySet<String>()

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // Null until the favorites are read. Stops listening while the launcher is not on screen.
        val result by favorites.favorites.collectAsStateWithLifecycle(initialValue = null)
        if (search.query.isNotBlank()) return
        when (val current = result) {
            null -> Unit

            DataResult.Missing -> QuietLine(stringResource(R.string.no_favorites), modifier)

            DataResult.Invalid -> QuietLine(stringResource(R.string.favorites_unreadable), modifier)

            is DataResult.Ok -> AppColumn(
                apps = current.value,
                icons = icons,
                style = AppStyle.of(settings[AppStyle.setting]),
                pinned = current.value,
                onOpen = apps::open,
                favorites = favorites,
                modifier = modifier
            )
        }
    }
}

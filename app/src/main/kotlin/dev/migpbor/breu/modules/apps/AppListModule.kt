package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.settings.labelOf

/** Every app in alphabetical order. */
class AppListModule(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource
) : BreuModule {
    override val id = ModuleIds.APP_LIST
    override val name = R.string.app_list
    override val description = R.string.app_list_description
    override val settings = listOf(AppStyle.setting)
    override val sharedSettings = listOf(AppMarkerChoice.setting)
    override val sizes = ModuleSizes(ModuleSize(9, ModuleWidth.Half), default = ModuleSize(9), fillsPage = true)
    override val permissions = emptySet<String>()
    override val neverCloses = true

    private val installed = LastKnown(apps.apps)
    private val pinned = LastKnown(favorites.favorites)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        AppList(
            installed = installed.value(),
            pinned = (pinned.value() as? DataResult.Ok)?.value.orEmpty(),
            source = apps,
            icons = icons,
            favorites = favorites,
            style = AppStyle.of(settings[AppStyle.setting]),
            modifier = modifier.fillMaxHeight()
        )
    }

    override fun hasEffect(setting: Setting<*>, settings: ModuleSettings) = AppStyle.hasEffect(setting, settings)

    override fun colorOf(settings: ModuleSettings) =
        AppStyle.colorIn(settings, icons = R.string.app_list_icons, markers = R.string.app_list_markers)

    @Composable
    override fun valueOf(settings: ModuleSettings): String = AppStyle.setting.labelOf(settings[AppStyle.setting])

    /** Never shown, because the list never closes. */
    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly
}

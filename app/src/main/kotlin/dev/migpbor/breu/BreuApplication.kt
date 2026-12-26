package dev.migpbor.breu

import android.app.Application
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.appModules
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import java.io.File

class BreuApplication : Application() {
    /** Lives here because a file can only have one store per process. */
    val layoutStore by lazy { LayoutStore(File(filesDir, "layout.json")) }

    /** Lives here so that every module shares the same list. */
    val appsSource by lazy { AppsSource(this) }

    /** Lives here because a file can only have one store per process. */
    private val favoritesSource by lazy { FavoritesSource(appsSource, File(filesDir, "favorites.json")) }

    val modules by lazy { appModules(appsSource, AppIconSource(this), favoritesSource) }
}

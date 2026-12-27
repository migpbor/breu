package dev.migpbor.breu.data.search

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

private val packages
    get() = shadowOf(ApplicationProvider.getApplicationContext<Application>().packageManager)

/**
 * Makes Robolectric find an app that searches the web.
 *
 * @param isDefault puts it before the others, as Android does with the app that the user chose.
 */
fun installWebSearch(packageName: String = "com.finder", isDefault: Boolean = false) =
    install(packageName, IntentFilter(Intent.ACTION_WEB_SEARCH).apply { priority = if (isDefault) 1 else 0 })

/** Makes Robolectric find an app that opens any web page. It searches the web only after [installWebSearch]. */
fun installBrowser(packageName: String) = install(
    packageName,
    IntentFilter(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addDataScheme("https")
    }
)

fun uninstallWebSearch(packageName: String = "com.finder") {
    packages.removeActivity(main(packageName))
}

private fun main(packageName: String) = ComponentName(packageName, "$packageName.Main")

private fun install(packageName: String, filter: IntentFilter) {
    packages.addActivityIfNotPresent(main(packageName))
    packages.addIntentFilterForActivity(main(packageName), filter.apply { addCategory(Intent.CATEGORY_DEFAULT) })
}

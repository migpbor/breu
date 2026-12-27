package dev.migpbor.breu.data.koreader

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ProviderInfo
import android.net.Uri
import org.robolectric.Shadows.shadowOf

val KOREADER_ACTIVITY = ComponentName(KOREADER_PACKAGE, "$KOREADER_PACKAGE.MainActivity")

/** Installs only the parts of KOReader's manifest that matter to Breu. */
fun Application.installKoreader(withProvider: Boolean = true) = with(shadowOf(packageManager)) {
    addActivityIfNotPresent(KOREADER_ACTIVITY)
    addIntentFilterForActivity(
        KOREADER_ACTIVITY,
        IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    )
    addIntentFilterForActivity(
        KOREADER_ACTIVITY,
        IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("content")
            addDataType("application/epub+zip")
        }
    )
    if (withProvider) {
        addOrUpdateProvider(
            ProviderInfo().apply {
                packageName = KOREADER_PACKAGE
                name = "androidx.core.content.FileProvider"
                authority = "org.koreader.launcher.provider"
            }
        )
    }
}

/** The file at [path] of the internal storage, as KOReader's own provider names it. */
fun inKoreaderProvider(path: String): Uri =
    Uri.parse("content://org.koreader.launcher.provider/external/" + Uri.encode(path, "/"))

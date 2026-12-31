package dev.migpbor.breu.data.focus

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import dev.migpbor.breu.data.apps.App
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowTelephony.ShadowSms

/** Makes Android name these apps as the default ones, or none. It does not list them. */
fun setDefaultApps(phone: App?, messages: App?, settings: App?) {
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.getSystemService(TelecomManager::class.java)).setDefaultDialerPackage(phone?.packageName)
    ShadowSms.setDefaultSmsPackage(messages?.packageName)
    settings?.let {
        val activity = ComponentName(it.packageName, it.activityName)
        with(shadowOf(context.packageManager)) {
            addActivityIfNotPresent(activity)
            addIntentFilterForActivity(
                activity,
                IntentFilter(Settings.ACTION_SETTINGS).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            )
        }
    }
}

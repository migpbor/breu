package dev.migpbor.breu.platform

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.Log

/**
 * The apps that this phone uses for its basic functions, by package name, as Android says now. Each one is null when the
 * phone has none.
 */
class DefaultApps(private val context: Context) {
    fun phone(): String? = asking { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }

    fun messages(): String? = asking { Telephony.Sms.getDefaultSmsPackage(context) }

    fun settings(): String? =
        asking { Intent(Settings.ACTION_SETTINGS).resolveActivity(context.packageManager)?.packageName }

    private fun asking(ask: () -> String?): String? = try {
        ask()
    } catch (_: RuntimeException) {
        // Without the exception, whose text can have the name of the app.
        Log.w("Breu", "Android did not say which app is the default one")
        null
    }
}

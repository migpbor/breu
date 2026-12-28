package dev.migpbor.breu.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/** Opens other apps the way a tap on their launcher icon does. */
class AppLauncher(private val context: Context) {
    /** Returns whether it opened. The log never says which app it was, so it has no exception, whose text would. */
    fun open(packageName: String, activityName: String): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(packageName, activityName))
            // The second flag brings an open app back where the user left it.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            Log.w("Breu", "The app is no longer there")
            false
        } catch (_: SecurityException) {
            Log.w("Breu", "The app cannot be opened")
            false
        }
    }
}

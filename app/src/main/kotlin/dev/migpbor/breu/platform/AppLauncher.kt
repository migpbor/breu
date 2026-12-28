package dev.migpbor.breu.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.util.Log

/**
 * Opens other apps and what Android shows about them. Each function returns whether it opened. The log never says which
 * app it was, so it has no exception, whose text would.
 */
class AppLauncher(private val context: Context) {
    private val launcherApps: LauncherApps
        get() = context.getSystemService(LauncherApps::class.java)

    /** The way a tap on its launcher icon does. */
    fun open(packageName: String, activityName: String): Boolean = opening {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(packageName, activityName))
                // The second flag brings an open app back where the user left it.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        )
    }

    /** Opens the shortcut that the app published with [id]. */
    fun openShortcut(packageName: String, id: String): Boolean = opening {
        launcherApps.startShortcut(packageName, id, null, null, Process.myUserHandle())
    }

    /** Opens the page of the app in the settings of Android. */
    fun openInfo(packageName: String, activityName: String): Boolean = opening {
        launcherApps.startAppDetailsActivity(
            ComponentName(packageName, activityName),
            Process.myUserHandle(),
            null,
            null
        )
    }

    /** Android asks the user first, and uninstalls the app itself. */
    fun uninstall(packageName: String): Boolean = opening {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun opening(start: () -> Unit): Boolean = try {
        start()
        true
    } catch (_: ActivityNotFoundException) {
        Log.w("Breu", "The app is no longer there")
        false
    } catch (_: SecurityException) {
        Log.w("Breu", "The app cannot be opened")
        false
    } catch (_: IllegalStateException) {
        Log.w("Breu", "The phone is locked")
        false
    }
}

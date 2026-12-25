package dev.migpbor.breu.platform

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/** Tells whether Breu is the default Home app and how to ask the user to choose it. */
class HomeRole(private val context: Context) {
    private val roleManager: RoleManager?
        get() =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.getSystemService(RoleManager::class.java)
                    ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) }
            } else {
                null
            }

    fun isHeld(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            roleManager?.let { return it.isRoleHeld(RoleManager.ROLE_HOME) }
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val default =
            context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return default?.activityInfo?.packageName == context.packageName
    }

    /**
     * The system dialog that offers the Home role, or the Home settings screen where there is no
     * such dialog. Start it for a result: the dialog closes itself otherwise.
     */
    fun requestIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            roleManager?.let { return it.createRequestRoleIntent(RoleManager.ROLE_HOME) }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }
}

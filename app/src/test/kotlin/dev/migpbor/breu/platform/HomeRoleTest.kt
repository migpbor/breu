package dev.migpbor.breu.platform

import android.app.Application
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class HomeRoleTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val homeRole = HomeRole(app)
    private val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    @Test
    fun mainActivityAnswersTheHomeIntent() {
        val matches =
            app.packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)

        assertTrue(matches.any { it.activityInfo.name == MainActivity::class.java.name })
    }

    /** Robolectric does not emulate launch modes, so this guards the manifest value itself. */
    @Test
    fun pressingHomeReusesTheRunningActivity() {
        val info =
            app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)

        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode)
    }

    @Test
    fun followsTheHomeRole() {
        val roles = shadowOf(app.getSystemService(RoleManager::class.java))
        roles.addAvailableRole(RoleManager.ROLE_HOME)
        assertFalse(homeRole.isHeld())

        roles.addHeldRole(RoleManager.ROLE_HOME)
        assertTrue(homeRole.isHeld())
    }

    @Test
    @Config(sdk = [28])
    fun opensHomeSettingsBeforeAndroid10() {
        assertEquals(Settings.ACTION_HOME_SETTINGS, homeRole.requestIntent().action)
    }

    @Test
    @Config(sdk = [28])
    fun readsTheDefaultHomeAppBeforeAndroid10() {
        val packages = shadowOf(app.packageManager)
        val other = ComponentName("com.example.launcher", "com.example.launcher.Home")
        val filter =
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            }
        packages.addActivityIfNotPresent(other)
        packages.addIntentFilterForActivity(other, filter)

        app.packageManager.addPreferredActivity(filter, 0, null, other)
        assertFalse(homeRole.isHeld())

        app.packageManager.clearPackagePreferredActivities(other.packageName)
        app.packageManager.addPreferredActivity(
            filter,
            0,
            null,
            ComponentName(app, MainActivity::class.java)
        )
        assertTrue(homeRole.isHeld())
    }
}

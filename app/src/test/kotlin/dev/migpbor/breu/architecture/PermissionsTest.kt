package dev.migpbor.breu.architecture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionsTest {
    /** Reads the merged manifest, so a permission that a library adds counts too. */
    private val requested: List<String> by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        app.requestedPermissions.orEmpty().toList()
    }

    /** Only news may use the network: the change that adds `modules.news` is the one that may replace this test. */
    @Test
    fun theAppDoesNotRequestTheInternet() {
        assertFalse("android.permission.INTERNET" in requested)
    }

    /** A new event is written by the calendar app, which Breu only opens. */
    @Test
    fun theAppReadsTheCalendarAndNeverAsksToWriteToIt() {
        assertTrue(Manifest.permission.READ_CALENDAR in requested)
        assertFalse(Manifest.permission.WRITE_CALENDAR in requested)
    }
}

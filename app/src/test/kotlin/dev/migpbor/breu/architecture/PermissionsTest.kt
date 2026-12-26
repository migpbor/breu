package dev.migpbor.breu.architecture

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionsTest {
    /**
     * Reads the merged manifest, so a permission that a library adds counts too. Only news may use the network: the
     * change that adds `modules.news` is the one that may replace this test.
     */
    @Test
    fun theAppDoesNotRequestTheInternet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertFalse("android.permission.INTERNET" in app.requestedPermissions.orEmpty())
    }
}

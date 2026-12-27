package dev.migpbor.breu.platform

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class InstallHistoryTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun install(updated: Boolean) {
        val info = shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
        info.firstInstallTime = 1_000
        info.lastUpdateTime = if (updated) 2_000 else 1_000
    }

    @Test
    fun onlyAnUpdateWithTheFilesOfAnEarlierRunCounts() {
        app.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        install(updated = true)
        assertFalse("The data was cleared, or Breu was never opened", app.wasUsedBeforeUpdate())
        File(app.filesDir, "profileInstalled").writeText("")
        assertTrue(app.wasUsedBeforeUpdate())
        install(updated = false)
        assertFalse(app.wasUsedBeforeUpdate())
    }
}

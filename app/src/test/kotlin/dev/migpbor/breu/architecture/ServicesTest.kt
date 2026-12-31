package dev.migpbor.breu.architecture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.notifications.NotificationsService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ServicesTest {
    /** Reads the merged manifest, so a service that a library adds counts too. */
    private val services: Map<String, ServiceInfo> by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val flags = PackageManager.GET_SERVICES or PackageManager.MATCH_DISABLED_COMPONENTS
        context.packageManager.getPackageInfo(context.packageName, flags).services.orEmpty().associateBy { it.name }
    }

    /** The one of Room is for a database that several processes share. Breu does not ask for that, so nothing starts it. */
    @Test
    fun theOnlyServiceOfBreuIsTheOneOfTheNotifications() = assertEquals(
        setOf(NotificationsService::class.java.name, "androidx.room.MultiInstanceInvalidationService"),
        services.keys
    )

    @Test
    fun theServiceIsOffUntilTheUserSetsItUpAndOnlyAndroidStartsIt() {
        val service = services.getValue(NotificationsService::class.java.name)
        assertFalse("It is on in the manifest", service.enabled)
        assertFalse("Other apps can start it", service.exported)
        assertEquals(Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE, service.permission)
    }
}

package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Process
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

/** Native graphics, because Android measures a label and replaces it with the package name when nothing would show. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class AppsSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val launcherApps = shadowOf(context.getSystemService(LauncherApps::class.java))

    private val clock = App("com.clock", "com.clock.Main", "Clock")
    private val water = App("com.water", "com.water.Main", "Água")

    private fun install(app: App) = installApp(app)

    private fun <T> withSource(context: Context = this.context, block: suspend CoroutineScope.(AppsSource) -> T): T =
        runBlocking {
            val job = Job()
            try {
                withTimeout(10_000) { block(AppsSource(context, CoroutineScope(Dispatchers.IO + job))) }
            } finally {
                job.cancelAndJoin()
            }
        }

    @Test
    fun listsTheAppsSortedByLabel() {
        install(clock)
        install(water)

        assertEquals(DataResult.Ok(listOf(water, clock)), withSource { it.apps.first() })
    }

    @Test
    fun isMissingWithoutApps() = assertEquals(DataResult.Missing, withSource { it.apps.first() })

    /** Starts with [clock] and [water], and expects [after] as the only new list once [change] is made. */
    private fun assertListAfter(vararg after: App, change: () -> Unit) = withSource { source ->
        install(clock)
        install(water)
        val results = Channel<DataResult<List<App>>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.IO) { source.apps.collect(results::send) }
        assertEquals(DataResult.Ok(listOf(water, clock)), results.receive())

        change()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataResult.Ok(after.toList()), results.receive())

        collector.cancelAndJoin()
    }

    @Test
    fun readsTheListAgainWhenAnAppIsInstalled() {
        val zoom = App("com.zoom", "com.zoom.Main", "Zoom")
        assertListAfter(water, clock, zoom) {
            install(zoom)
            launcherApps.notifyPackageAdded(zoom.packageName)
        }
    }

    @Test
    fun readsTheListAgainWhenAnAppIsRemoved() = assertListAfter(clock) { uninstallApp(water) }

    @Test
    fun anUpdateMakesTheAppANewValue() {
        val updated = clock.copy(apkPath = "/data/app/second/base.apk")
        assertListAfter(water, updated) { updateApp(updated) }
    }

    @Test
    fun aDisabledAppLeavesTheList() = assertListAfter(clock) { disableApp(water) }

    @Test
    fun anEnabledAppIsBackInTheList() = withSource { source ->
        install(clock)
        install(water)
        disableApp(water)
        val results = Channel<DataResult<List<App>>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.IO) { source.apps.collect(results::send) }
        assertEquals(DataResult.Ok(listOf(clock)), results.receive())

        enableApp(water)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataResult.Ok(listOf(water, clock)), results.receive())

        collector.cancelAndJoin()
    }

    @Test
    fun noticesChangesMadeWhileNobodyCollected() = withSource { source ->
        install(clock)
        source.apps.first()
        install(water)

        assertEquals(DataResult.Ok(listOf(water, clock)), source.apps.first { it != DataResult.Ok(listOf(clock)) })
    }

    @Test
    fun aSystemErrorIsInvalidAndTheNextReadCanWork() {
        var broken = true
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                if (broken && name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed")
                return super.getSystemService(name)
            }
        }
        install(clock)

        withSource(failing) { source ->
            assertEquals(DataResult.Invalid, source.apps.first())
            broken = false
            assertEquals(DataResult.Ok(listOf(clock)), source.apps.first { it != DataResult.Invalid })
        }
    }

    /** The fixed ones first, each group in the order of the app, without the ones that are turned off. */
    @Test
    @Config(shadows = [OpensFromLauncherApps::class])
    fun offersTheFirstFourShortcutsOfTheApp() {
        install(clock)
        install(water)
        assertEquals(AppOffers(canUninstall = true), withSource { it.offers(clock) })

        addShortcut(clock, "c", "Third", rank = 1)
        addShortcut(clock, "b", "Second", rank = 0)
        addShortcut(clock, "off", "Off", enabled = false)
        addShortcut(clock, "a", "First", rank = 5, fixed = true)
        addShortcut(water, "other", "Of another app")
        addShortcut(clock, "e", "Fifth", rank = 3)
        addShortcut(clock, "d", "Fourth", rank = 2)
        val expected = listOf("a" to "First", "b" to "Second", "c" to "Third", "d" to "Fourth")
        assertEquals(expected.map { (id, label) -> AppShortcut(id, label) }, withSource { it.offers(clock).shortcuts })

        // As when Breu is not the Home app.
        launcherAppsShadow.setHasShortcutHostPermission(false)
        assertEquals(AppOffers(canUninstall = true), withSource { it.offers(clock) })
    }

    @Test
    fun anAppOfTheSystemOrThatIsGoneCannotBeUninstalled() {
        installApp(clock, cameWithPhone = true)
        install(water)
        assertEquals(
            listOf(false, true, false),
            withSource { source ->
                listOf(clock, water, App("com.gone", "com.gone.Main", "Gone")).map { source.offers(it).canUninstall }
            }
        )
        val users = shadowOf(context.getSystemService(UserManager::class.java))
        users.setUserRestriction(Process.myUserHandle(), UserManager.DISALLOW_UNINSTALL_APPS, true)
        assertFalse(withSource { it.offers(water).canUninstall })
    }

    @Test
    @Config(shadows = [OpensFromLauncherApps::class])
    fun whatAndroidRefusesToOpenDoesNotCrash() = withSource { source ->
        for (failure in listOf(ActivityNotFoundException(), SecurityException(), IllegalStateException())) {
            launcherAppsShadow.failure = failure
            source.openShortcut(clock, AppShortcut("a", "First"))
            source.openInfo(clock)
        }
        assertEquals(emptyList<String>(), launcherAppsShadow.opened)
    }

    @Test
    fun doesNotRequestToSeeEveryPackage() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertFalse("android.permission.QUERY_ALL_PACKAGES" in info.requestedPermissions.orEmpty())
    }

    /** Robolectric shows every app to every other, so this guards the manifest itself. */
    @Test
    fun manifestQueriesLauncherActivities() {
        val manifest =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val queries = manifest.getElementsByTagName("queries").item(0) as Element
        fun name(tag: String) = queries.getElementsByTagName(tag).item(0).attributes.getNamedItem("android:name")

        assertEquals(Intent.ACTION_MAIN, name("action").nodeValue)
        assertEquals(Intent.CATEGORY_LAUNCHER, name("category").nodeValue)
    }
}

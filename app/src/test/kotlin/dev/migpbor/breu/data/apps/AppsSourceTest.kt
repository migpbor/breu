package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Process
import android.os.UserHandle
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.w3c.dom.Element

/** Native graphics, because Android measures a label and replaces it with the package name when nothing would show. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class AppsSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val launcherApps = shadowOf(context.getSystemService(LauncherApps::class.java))

    private val clock = App("com.clock", "com.clock.Main", "Clock")
    private val water = App("com.water", "com.water.Main", "Água")

    private fun install(app: App) = launcherApps.addActivity(Process.myUserHandle(), app.toLauncherActivityInfo())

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

    @Test
    fun readsTheListAgainWhenAnAppIsInstalledOrRemoved() = withSource { source ->
        install(clock)
        val results = Channel<DataResult<List<App>>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.IO) { source.apps.collect(results::send) }
        assertEquals(DataResult.Ok(listOf(clock)), results.receive())

        install(water)
        launcherApps.notifyPackageAdded(water.packageName)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataResult.Ok(listOf(water, clock)), results.receive())

        // Robolectric cannot take an app off the list, so another one shows that the list was read again.
        val zoom = App("com.zoom", "com.zoom.Main", "Zoom")
        install(zoom)
        launcherApps.notifyPackageRemoved("com.other")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataResult.Ok(listOf(water, clock, zoom)), results.receive())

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

/** Android has no public way to create one. */
private fun App.toLauncherActivityInfo(): LauncherActivityInfo {
    val app = this
    val activity = ActivityInfo().apply {
        packageName = app.packageName
        name = app.activityName
        nonLocalizedLabel = app.label
        applicationInfo = ApplicationInfo().apply { packageName = app.packageName }
    }
    val internalClass = Class.forName("android.content.pm.LauncherActivityInfoInternal")
    val statesClass = Class.forName("android.content.pm.IncrementalStatesInfo")
    val internal = ReflectionHelpers.callConstructor(
        internalClass,
        ClassParameter.from(ActivityInfo::class.java, activity),
        ClassParameter(statesClass, null),
        ClassParameter.from(UserHandle::class.java, Process.myUserHandle()),
        ClassParameter.from(Boolean::class.javaPrimitiveType, false)
    )
    return ReflectionHelpers.callConstructor(
        LauncherActivityInfo::class.java,
        ClassParameter.from(Context::class.java, ApplicationProvider.getApplicationContext()),
        ClassParameter(internalClass, internal)
    )
}

package dev.migpbor.breu.core.setup

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.isEditorOpen
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.ui.theme.BreuTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val PERMISSION = Manifest.permission.POST_NOTIFICATIONS

/** Works only with a permission. It has the id of a module of the default layout, so nobody has to add it. */
class PermissionModule(private val source: PermissionSource) : BreuModule {
    val results = CopyOnWriteArrayList<Boolean>()
    private val granted = LastKnown(source.granted(PERMISSION))

    override val id = ModuleIds.CURRENT_BOOK
    override val name = R.string.pinned
    override val description = R.string.page_name_hint
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
    override val permissions = setOf(PERMISSION)

    override val setup = object : ModuleSetup {
        override val name = R.string.pin_app

        override suspend fun startsWhenAdded() = !source.isGranted(PERMISSION)

        @Composable
        override fun Content(session: SetupSession, modifier: Modifier) = Column(modifier) {
            Button(onClick = { session.ask(PERMISSION) }) { Text(ALLOW, style = BreuTheme.typography.body) }
        }

        override suspend fun onResult(session: SetupSession, result: ScreenResult) {
            results += result.accepted
            if (result.accepted) session.finish() else session.cancel()
        }
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = when (granted.value()) {
        null -> Loading(modifier)
        true -> Text(WORKS, modifier)
        false -> SetupLine(LINE, modifier)
    }

    companion object {
        const val LINE = "Tap to allow it."
        const val ALLOW = "Allow"
        const val WORKS = "It works."
    }
}

class PermissionTestApplication : UiTestApplication() {
    val module by lazy { PermissionModule(permissionSource) }

    override val modules by lazy { ModuleRegistry(super.modules.modules.filter { it.id != module.id } + module) }
}

/** A permission from the line on the page, through the question or the settings of Android, back to the page. */
@RunWith(AndroidJUnit4::class)
@Config(application = PermissionTestApplication::class, qualifiers = "en-w360dp-h780dp-xhdpi")
class PermissionSetupTest {
    private val app = ApplicationProvider.getApplicationContext<PermissionTestApplication>()

    private val file = File(app.filesDir, "layout.json")

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun waitForText(text: String) = waitUntil("$text is on screen") {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun askFromTheLine() {
        tap(PermissionModule.LINE)
        tap(PermissionModule.ALLOW)
    }

    private fun setGranted(granted: Boolean) =
        if (granted) shadowOf(app).grantPermissions(PERMISSION) else shadowOf(app).denyPermissions(PERMISSION)

    /** What Android says between the first refusal and the second one. */
    private fun setRefusedOnce(refusedOnce: Boolean) =
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(PERMISSION, refusedOnce)

    /** Takes the screen that Breu opened. */
    private fun opened(action: String): Int {
        waitUntil("$action was opened") { shadowOf(compose.activity).peekNextStartedActivityForResult() != null }
        val request = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(action, request.intent.action)
        return request.requestCode
    }

    /** Ends the question as Android does, with no results when something else ended it. */
    private fun answerQuestion(granted: Boolean?, refusedOnce: Boolean = false, afterRecreation: Boolean = false) {
        val code = opened(QUESTION)
        granted?.let(::setGranted)
        setRefusedOnce(refusedOnce)
        if (afterRecreation) compose.activityRule.scenario.recreate()
        val results = when (granted) {
            null -> intArrayOf()
            true -> intArrayOf(PackageManager.PERMISSION_GRANTED)
            false -> intArrayOf(PackageManager.PERMISSION_DENIED)
        }
        val data = Intent()
            .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES", arrayOf(PERMISSION).copyOf(results.size))
            .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS", results)
        compose.runOnUiThread {
            // Only this way the activity also knows that the question ended, and lets Breu ask again.
            ReflectionHelpers.callInstanceMethod<Unit>(
                Activity::class.java,
                compose.activity,
                "dispatchActivityResult",
                ClassParameter.from(String::class.java, "@android:requestPermissions:"),
                ClassParameter.from(Int::class.javaPrimitiveType, code),
                ClassParameter.from(Int::class.javaPrimitiveType, Activity.RESULT_OK),
                ClassParameter.from(Intent::class.java, data),
                ClassParameter.from(String::class.java, "test")
            )
        }
    }

    private fun leaveSettings(granted: Boolean, afterRecreation: Boolean = false) {
        val code = opened(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        setGranted(granted)
        if (afterRecreation) compose.activityRule.scenario.recreate()
        // They never say what the user did.
        compose.runOnUiThread { shadowOf(compose.activity).callOnActivityResult(code, Activity.RESULT_CANCELED, null) }
    }

    private fun refuseTwice() {
        askFromTheLine()
        answerQuestion(granted = false, refusedOnce = true)
        askFromTheLine()
        answerQuestion(granted = false, refusedOnce = false)
        waitForText(PermissionModule.LINE)
    }

    private fun assertNothingElseOpened() {
        compose.waitForIdle()
        assertEquals(null, shadowOf(compose.activity).peekNextStartedActivityForResult())
    }

    private fun waitUntilRemembered() = waitUntil("The question is remembered") {
        runWithMainThread { app.permissionSource.wasAsked(PERMISSION) }
    }

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    @Test
    fun lineOfTheDefaultLayoutAsksAndTheModuleWorksOnceGranted() {
        waitForText(PermissionModule.LINE)
        assertNothingElseOpened()
        askFromTheLine()
        assertEquals(PERMISSION, shadowOf(compose.activity).lastRequestedPermission.requestedPermissions.single())
        answerQuestion(granted = true)
        waitForText(PermissionModule.WORKS)
        assertEquals(listOf(true), app.module.results)
        assertNothingElseOpened()
    }

    @Test
    fun refusingChangesNothing() {
        waitForText(PermissionModule.LINE)
        val before = file.readText()
        refuseTwice()
        assertNothingElseOpened()
        assertEquals(listOf(false, false), app.module.results)
        assertEquals(before, file.readText())
    }

    @Test
    fun afterTwoRefusalsTheStepOpensTheSettingsOfAndroid() {
        refuseTwice()
        waitUntilRemembered()
        askFromTheLine()
        // Android answers by itself.
        answerQuestion(granted = false)
        leaveSettings(granted = false)
        waitForText(PermissionModule.LINE)
        assertNothingElseOpened()
        assertEquals(listOf(false, false, false), app.module.results)

        askFromTheLine()
        answerQuestion(granted = false)
        leaveSettings(granted = true)
        waitForText(PermissionModule.WORKS)
        assertEquals(listOf(false, false, false, true), app.module.results)
    }

    /** The address of the page, which the other test does not look at. */
    @Test
    fun settingsOpenOnThePageOfBreu() {
        refuseTwice()
        waitUntilRemembered()
        askFromTheLine()
        answerQuestion(granted = false)
        waitUntil("The settings are open") { shadowOf(compose.activity).peekNextStartedActivityForResult() != null }
        val page = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals("package:${app.packageName}", page.dataString)
    }

    /** Closing the very first question is no refusal for Android, which says the same as when it asks no more. */
    @Test
    fun closingTheFirstQuestionOpensNoSettings() {
        askFromTheLine()
        answerQuestion(granted = false, refusedOnce = false)
        waitForText(PermissionModule.LINE)
        assertNothingElseOpened()
    }

    @Test
    fun questionThatSomethingElseEndedOpensNoSettings() {
        refuseTwice()
        waitUntilRemembered()
        askFromTheLine()
        answerQuestion(granted = null)
        waitForText(PermissionModule.LINE)
        assertNothingElseOpened()
        assertEquals(listOf(false, false, false), app.module.results)
    }

    @Test
    fun questionAndSettingsGoOnWhenAndroidRebuildsBreu() {
        askFromTheLine()
        answerQuestion(granted = false, refusedOnce = true, afterRecreation = true)
        waitForText(PermissionModule.LINE)
        askFromTheLine()
        answerQuestion(granted = false, refusedOnce = false, afterRecreation = true)
        waitForText(PermissionModule.LINE)
        assertNothingElseOpened()
        waitUntilRemembered()

        askFromTheLine()
        answerQuestion(granted = false, afterRecreation = true)
        leaveSettings(granted = true, afterRecreation = true)
        waitForText(PermissionModule.WORKS)
        assertEquals(listOf(false, false, true), app.module.results)
    }

    @Test
    fun permissionRemovedInTheSettingsBringsTheLineBack() {
        setGranted(true)
        compose.activityRule.scenario.recreate()
        waitForText(PermissionModule.WORKS)

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        setGranted(false)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForText(PermissionModule.LINE)

        // And given back there.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        setGranted(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForText(PermissionModule.WORKS)
    }

    @Test
    fun addedModuleAsksOnlyInItsSetup() {
        waitForText(PermissionModule.LINE)
        // Room for one more.
        runWithMainThread { assertTrue(app.layoutStore.update { it.removing("favorites_1") }) }
        // The free space at the bottom of the page.
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
        compose.chooseInMenu("Edit page")
        waitUntil("The editor is open") { compose.isEditorOpen("Reading") }
        val before = savedLayout().instances.count { it.moduleId == ModuleIds.CURRENT_BOOK }
        tap("Add module")
        compose.onNodeWithText("Leave it empty to use the automatic name.").performScrollTo().performClick()
        waitForText(PermissionModule.ALLOW)
        assertEquals(before + 1, savedLayout().instances.count { it.moduleId == ModuleIds.CURRENT_BOOK })
        assertNothingElseOpened()

        tap(PermissionModule.ALLOW)
        answerQuestion(granted = true)
        waitUntil("The editor is back") { compose.isEditorOpen("Reading") }
        assertNothingElseOpened()
        assertTrue(app.module.results.single())
    }

    private companion object {
        const val QUESTION = "android.content.pm.action.REQUEST_PERMISSIONS"
    }
}

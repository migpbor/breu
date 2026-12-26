package dev.migpbor.breu

import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Setting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    private val roleManager =
        ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(RoleManager::class.java)

    /** Runs before the activity starts, since it reads the role as soon as it resumes. */
    @get:Rule(order = 0)
    val homeRoleExists =
        object : ExternalResource() {
            override fun before() = shadowOf(roleManager).addAvailableRole(RoleManager.ROLE_HOME)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val store = ApplicationProvider.getApplicationContext<BreuApplication>().layoutStore

    private fun savedLayout() = runBlocking { store.layout.first() }

    /** The layout is read in the background, so the first page takes a moment. */
    private fun openSettings(emptyPage: String = "Nothing here yet", settings: String = "Settings") {
        waitForText(emptyPage)
        compose.onNodeWithText(emptyPage, substring = true).performTouchInput { longClick() }
        compose.onNodeWithText(settings).assertIsDisplayed()
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    /** The option shows as selected only after the layout is saved. */
    private fun choose(option: String) {
        compose.onNodeWithText(option).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(option) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** The second page has modules, so the third is the next one without any. */
    private fun openThirdPage() {
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    private fun pressHome() = compose.runOnUiThread {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
    }

    @Test
    @Config(qualifiers = "en")
    fun switchingTheNavigationKeepsEveryModuleAndItsSettings() {
        val grayscale = Setting.Toggle("grayscale", label = 0, default = false, batteryImpact = false)
        val before = DefaultLayout.copy(
            pages = DefaultLayout.pages.map { page ->
                page.copy(modules = page.modules.map { it.copy(settings = it.settings.with(grayscale, true)) })
            }
        )
        runBlocking { store.update { before } }
        openSettings()

        choose("Bottom tabs")
        assertEquals(before.copy(navigation = NavigationStyle.Tabs), savedLayout())

        choose("Swipeable pages")
        assertEquals(before, savedLayout())
    }

    @Test
    @Config(qualifiers = "en")
    fun backClosesTheSettings() {
        openSettings()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun homeButtonClosesTheSettingsAndOpensTheFirstPage() {
        waitForText("Nothing here yet")
        openThirdPage()
        openSettings()

        pressHome()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun pageSurvivesRecreation() {
        waitForText("Nothing here yet")
        openThirdPage()

        compose.activityRule.scenario.recreate()
        waitForText("Nothing here yet")
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun searchSurvivesRecreationAndEndsWhenThePageIsLeft() {
        waitForText("Nothing here yet")
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Search apps").performTextInput("cam")

        compose.activityRule.scenario.recreate()
        waitForText("cam")

        pressHome()
        waitForText("Nothing here yet")
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("cam").assertDoesNotExist()
        compose.onNodeWithText("Search apps").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonRequestsTheHomeRole() {
        openSettings()
        compose.onNodeWithText("Set as Home app").performClick()

        val expected = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
        val started = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(expected.action, started.action)
        assertEquals(
            RoleManager.ROLE_HOME,
            started.getStringExtra("android.intent.extra.ROLE_NAME")
        )
    }

    @Test
    @Config(qualifiers = "pt")
    fun buttonIsTranslated() {
        openSettings(emptyPage = "Nada aqui ainda", settings = "Configurações")
        compose.onNodeWithText("Definir como app de início").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonGoesAwayOnceBreuIsTheHomeApp() {
        openSettings()
        compose.onNodeWithText("Set as Home app").assertIsDisplayed()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(roleManager).addHeldRole(RoleManager.ROLE_HOME)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Set as Home app").assertDoesNotExist()
    }
}

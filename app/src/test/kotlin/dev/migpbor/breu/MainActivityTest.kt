package dev.migpbor.breu

import android.app.Application
import android.app.role.RoleManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

    @Test
    @Config(qualifiers = "en")
    fun showsHelloInEnglish() {
        compose.onNodeWithText("Hello").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "pt")
    fun showsHelloInPortuguese() {
        compose.onNodeWithText("Olá").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonRequestsTheHomeRole() {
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
        compose.onNodeWithText("Definir como app de início").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonGoesAwayOnceBreuIsTheHomeApp() {
        compose.onNodeWithText("Set as Home app").assertIsDisplayed()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(roleManager).addHeldRole(RoleManager.ROLE_HOME)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Set as Home app").assertDoesNotExist()
    }
}

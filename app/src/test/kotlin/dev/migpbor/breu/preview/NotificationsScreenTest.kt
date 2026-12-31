package dev.migpbor.breu.preview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.notifications.NotificationsNow
import dev.migpbor.breu.data.notifications.PhoneNotification
import dev.migpbor.breu.ui.theme.BreuTheme
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class NotificationsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val morning =
        LocalDateTime.parse("2026-12-30T09:30").atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val shown = NotificationsNow.Shown(
        listOf(
            PhoneNotification(
                "1",
                "com.example.chat",
                "Ana",
                "Lunch?",
                morning,
                listOf("Reply", "Mark as read"),
                "chats"
            ),
            PhoneNotification("2", "com.example.chat", "Bia", "See you at 9", morning, group = "chats"),
            PhoneNotification("3", "com.example.mail", "Your order was sent", null, morning)
        )
    )

    private fun capture(name: String, now: DataResult<NotificationsNow>) {
        compose.setContent {
            BreuTheme(darkTheme = name.endsWith("dark")) {
                NotificationsScreen(now, onTurnOn = {}, onAllow = {}, onTurnOff = {})
            }
        }
        compose.captureScreen("notifications_debug_$name")
    }

    @Test
    fun shownDark() = capture("shown_dark", DataResult.Ok(shown))

    @Test
    fun shownLight() = capture("shown_light", DataResult.Ok(shown))

    @Test
    fun offDark() = capture("off_dark", DataResult.Ok(NotificationsNow.Off))

    @Test
    fun offLight() = capture("off_light", DataResult.Ok(NotificationsNow.Off))

    @Test
    @Config(qualifiers = "+pt")
    fun notAllowedDark() = capture("not_allowed_portuguese_dark", DataResult.Ok(NotificationsNow.NotAllowed))

    @Test
    fun notAllowedLight() = capture("not_allowed_light", DataResult.Ok(NotificationsNow.NotAllowed))

    @Test
    fun unreadableDark() = capture("unreadable_dark", DataResult.Invalid)

    @Test
    fun unreadableLight() = capture("unreadable_light", DataResult.Invalid)

    @Test
    fun turnsTheServiceOnAndOff() {
        ActivityScenario.launch(NotificationsActivity::class.java).use {
            compose.onNodeWithText("Turn on").performClick()
            compose.onNodeWithText("Android does not allow it yet.").assertIsDisplayed()
            compose.onNodeWithText("Turn off").performClick()
            compose.onNodeWithText("Off. Breu does not listen to notifications.").assertIsDisplayed()
        }
    }
}

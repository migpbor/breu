package dev.migpbor.breu

import android.graphics.BitmapFactory
import android.graphics.HardwareRenderer
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capturedColor() = compose.onRoot().captureToImage(timeoutMillis = 2_000).toPixelMap()[0, 0]

    /** Every frame drawn in the next seconds is older than this one, so Android skips all but the first of a window. */
    private fun drawAFrameFromTheFuture() {
        val future = SystemClock.uptimeNanos() + TimeUnit.SECONDS.toNanos(5)
        HardwareRenderer().run {
            createRenderRequest().setVsyncTime(future).syncAndDraw()
            destroy()
        }
    }

    @Test
    fun redrawShowsAFrameThatAndroidSkipped() {
        var color by mutableStateOf(Color.Red)
        drawAFrameFromTheFuture()
        compose.setContent { Box(Modifier.fillMaxSize().background(color)) }
        assertEquals(Color.Red, capturedColor())

        color = Color.Blue
        assertEquals("The frame was not skipped, so this test proves nothing", Color.Red, capturedColor())

        compose.redraw()
        assertEquals(Color.Blue, capturedColor())
    }

    @Test
    fun aBlankScreenIsRejected() {
        compose.setContent { Box(Modifier.fillMaxSize().background(Color(0xFFFAFAFA))) }
        val error = assertThrows(AssertionError::class.java) { compose.captureScreen(BLANK) }
        assertEquals("The screenshot $BLANK is blank: every pixel is #FFFAFAFA", error.message)
        assertTrue("The blank image was recorded", !File(SCREENSHOTS, "$BLANK.png").exists())
    }

    @Test
    fun aScreenWithContentIsAccepted() {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.White)) { Box(Modifier.size(1.dp).background(Color.Black)) }
        }
        compose.captureScreen("screen_with_content")
    }

    @Test
    fun noReferenceIsBlank() {
        val references = SCREENSHOTS.listFiles { file -> file.extension == "png" }.orEmpty()
        assertTrue("No references found", references.isNotEmpty())
        val blank = references.filter { BitmapFactory.decodeFile(it.path).flatColor() != null }.map { it.name }
        assertEquals(emptyList<String>(), blank)
    }

    /** The second picture proves nothing: what the test did before it changed nothing on screen. */
    @Test
    fun noTwoReferencesAreTheSamePicture() {
        val same = SCREENSHOTS.listFiles { file -> file.extension == "png" }.orEmpty()
            .groupBy { it.readBytes().contentHashCode() to it.length() }.values
            .filter { it.size > 1 }
            .map { files -> files.map { it.nameWithoutExtension }.toSet() }
            .filterNot { names -> THEMES.any { theme -> MEANT_TO_BE_THE_SAME.any { it.of(theme).containsAll(names) } } }
        assertEquals("Take another picture, or say in MEANT_TO_BE_THE_SAME why", emptyList<Set<String>>(), same)
    }

    @Test
    fun everyScreenshotGoesThroughCaptureScreen() {
        val users = File("src/test/kotlin").walk()
            .filter { file -> file.isFile && file.readLines().any { it.startsWith("import com.github.takahirom") } }
            .map { it.name }
        assertEquals(listOf("Screenshots.kt"), users.toList())
    }

    private companion object {
        const val BLANK = "blank_screen"
        val SCREENSHOTS = File("src/test/screenshots")
        val THEMES = listOf("dark", "light")

        /** The names without the theme. Dark and paper are never the same. */
        val MEANT_TO_BE_THE_SAME = listOf(
            // The list of the letters says the same as the module.
            setOf("alphabet_index_error", "app_list_error"),
            // The letters are hidden, and the margin of Fresta has room for them at the left.
            setOf("alphabet_index_left_rest", "alphabet_index_rest"),
            // The same in Reticula, whose margin begins outside the letters.
            setOf("reticula_letters_left_rest", "reticula_letters_rest"),
            // With large text a menu is as wide as the screen.
            setOf("app_menu_bottom_left_large_text_pt", "app_menu_bottom_right_large_text_pt"),
            setOf("app_menu_top_left_large_text_pt", "app_menu_top_right_large_text_pt"),
            setOf("app_menu_persiana_bottom_left_large_text_pt", "app_menu_persiana_bottom_right_large_text_pt"),
            setOf("app_menu_persiana_top_left_large_text_pt", "app_menu_persiana_top_right_large_text_pt"),
            setOf("app_menu_reticula_bottom_left_large_text_pt", "app_menu_reticula_bottom_right_large_text_pt"),
            setOf("app_menu_reticula_top_left_large_text_pt", "app_menu_reticula_top_right_large_text_pt"),
            setOf("press_menu_bottom_left_large_text_pt", "press_menu_bottom_right_large_text_pt"),
            setOf("press_menu_top_left_large_text_pt", "press_menu_top_right_large_text_pt"),
            // Without the date there is no word.
            setOf("clock_12h_no_date_en", "clock_12h_no_date_pt"),
            setOf("clock_24h_no_date_en", "clock_24h_no_date_pt"),
            // A finished book is drawn as a whole one.
            setOf("current_book_at_100", "current_book_finished_at_80"),
            // Only three fit.
            setOf("recent_books_3", "recent_books_5", "recent_books_10"),
            // Both show nothing, for another reason.
            setOf("search_nothing_to_suggest", "search_suggestions_off"),
            // The app list fills the page by default, and the other two are already as large as the width allows.
            setOf("size_app_list_default", "size_app_list_large"),
            setOf("size_clock_default", "size_clock_large"),
            setOf("size_current_book_default", "size_current_book_large")
        )

        fun Set<String>.of(theme: String) = map { "${it}_$theme" }
    }
}

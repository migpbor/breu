package dev.migpbor.breu.modules.apps

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.core.module.isDefault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The answers of the first-run setup about apps and color, as the layout keeps them. */
@RunWith(AndroidJUnit4::class)
class FirstRunChoicesTest {
    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private fun Layout.favoriteStyles() =
        instances.filter { it.moduleId == ModuleIds.FAVORITES }.map { AppStyle.of(it.settings) }

    /** Of everything but the favorites, by module. */
    private fun Layout.otherColors() = colors(registry)
        .filter { it.placed.instance.moduleId != ModuleIds.FAVORITES }
        .associate { it.placed.instance.moduleId to it.color.isOn }

    private fun assertAnswers(what: String, style: AppStyle, inColor: Boolean, layout: Layout) {
        assertEquals("$what: both favorites", listOf(style, style), layout.favoriteStyles())
        assertEquals("$what: the search and the letters", style, AppStyle.chosenIn(layout))
        val others = listOf("library", ModuleIds.CURRENT_BOOK, ModuleIds.CALENDAR, ModuleIds.TASKS)
        assertEquals("$what: the rest", others.associateWith { inColor }, layout.otherColors())
    }

    private fun AppStyle.inGray() = when (this) {
        AppStyle.ColorIcons -> AppStyle.GrayIcons
        AppStyle.Dots -> AppStyle.GrayDots
        else -> this
    }

    /** In the order of the setup. */
    @Test
    fun everyPairOfAnswersGivesALayoutThatAgreesWithBoth() {
        for (style in AppStyle.entries) {
            val styled = DefaultLayout.choosingStyle(style, registry)
            assertAnswers("$style in color", style, true, styled.choosingColor(true, registry))
            assertAnswers("$style in gray", style.inGray(), false, styled.choosingColor(false, registry))
        }
    }

    /** After going back to the styles. The last answer wins, so a style in color brings the colors back. */
    @Test
    fun aStyleChosenAfterTheColorAgreesWithItToo() {
        for (before in AppStyle.entries) {
            val gray = DefaultLayout.choosingStyle(before, registry).choosingColor(false, registry)
            for (style in AppStyle.entries) {
                val what = "$before in gray, then $style"
                assertAnswers(what, style, inColor = style.isInColor, gray.choosingStyle(style, registry))
            }
        }
    }

    /** As after a restart, when what was in color is not known any more: the style is the one that the setup shows. */
    @Test
    fun colorAfterGrayscaleKeepsTheStyleThatTheUserSees() {
        for (style in AppStyle.entries) {
            val gray = DefaultLayout.choosingStyle(style, registry).choosingColor(false, registry)
            assertAnswers("$style", style.inGray(), true, gray.choosingColor(true, registry))
        }
    }

    @Test
    fun answeringWithTheDefaultsChangesNothing() {
        assertAnswers("The default", AppStyle.ColorIcons, true, DefaultLayout)
        val answered = DefaultLayout.choosingStyle(AppStyle.ColorIcons, registry).choosingColor(true, registry)
        assertEquals(DefaultLayout, answered)
        assertTrue(answered.isDefault())
    }
}

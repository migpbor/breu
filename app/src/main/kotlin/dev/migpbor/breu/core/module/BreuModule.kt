package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.WideLine

/** One feature on screen. The user places it on a page, as many times as they want. */
interface BreuModule {
    /** Saved in the layout, so it must never change once released. */
    val id: String

    @get:StringRes
    val name: Int

    /** One short line for the list where the user picks a module. */
    @get:StringRes
    val description: Int

    val settings: List<Setting<*>>

    /**
     * Settings with one value for the whole layout, which every module that names them shows and changes. They are in
     * [Layout.shared] and not in the settings of an instance.
     */
    val sharedSettings: List<Setting.Choice>
        get() = emptyList()

    /**
     * The one of [sharedSettings] that moves the content of the module to another side, made with [positionSetting], or
     * null when it has only one place. The settings of Breu show it with the ones of the other modules.
     */
    val position: Setting.Choice?
        get() = null

    /**
     * Whether [setting], one of [settings][BreuModule.settings] or of [sharedSettings], changes anything in an instance
     * with these [settings]. The settings screen hides one that does not, which keeps its value.
     */
    fun hasEffect(setting: Setting<*>, settings: ModuleSettings): Boolean = true

    /**
     * What an instance with these [settings] shows that can have color, or null when nothing in it can. The settings of
     * Breu show it with every other one, and change the same settings.
     */
    fun colorOf(settings: ModuleSettings): ContentColor? = null

    /**
     * What tells an instance with these [settings] apart from the others of its type, such as the name of its widget, or
     * null when only its place does. Null also until it is read. A page says it in place of the [name] of the module.
     */
    @Composable
    fun nameOf(settings: ModuleSettings): String? = null

    /**
     * What is chosen for an instance with these [settings], in a few words, for the line below its name in edit mode.
     * Null when there is nothing to say, and empty while it is not known yet, which keeps the place of the line.
     */
    @Composable
    fun valueOf(settings: ModuleSettings): String? = null

    /** Whether the user can add it. False for one that only comes with the default layout. */
    val canBeAdded: Boolean
        get() = true

    /** Whether every page arrangement shows its full content, as for a list of apps that the user must always reach. */
    val neverCloses: Boolean
        get() = false

    /** Asks to be open when its page is first shown. A page arrangement that shows every module open ignores it. */
    val asksToStartOpen: Boolean
        get() = false

    /**
     * Whether the open module can be taller than its place, up to the room that the closed ones leave, in a theme of
     * slats. It is then only as tall as its [Content], which must not fill the height it gets.
     */
    val growsWhenOpen: Boolean
        get() = false

    /**
     * Whether another app draws the module, as with a widget. Breu then does not know its colors, so an open slat keeps
     * the ones of the page, which its app expects around it.
     */
    val bringsItsColors: Boolean
        get() = false

    /**
     * Whether what the module draws may go past the sides of its place, into the margins of the page, as the days of a
     * month do. Only for one that always has the full width. The page cuts any other module at its place.
     */
    val drawsInMargins: Boolean
        get() = false

    /** How small the module can be on its page, and how large it starts. */
    val sizes: ModuleSizes

    /**
     * The least space that the full form of the module needs, or null when it has only one form. A page with room to
     * spare draws a lower instance that tall, unless the user set its height by hand. The saved size does not change.
     */
    @Composable
    fun fullForm(): DpSize? = null

    /**
     * For a module that knows how tall it can get: the most pixels that an instance with these [settings] can use, by its
     * width in pixels. A page with room to spare gives a lower instance some of it, up to that height, and takes back
     * what a taller one cannot use, unless the user set its height by hand. The saved size does not change. Null when
     * the module only gets its own place.
     */
    @Composable
    fun usefulHeight(settings: ModuleSettings): ((width: Int) -> Int)? = null

    /**
     * For a module that knows how much of its height it can spare, or how much more it needs with other spaces: what an
     * instance with these [settings] does with the height of its place. A page asks it only when the user chose loose
     * spacing, and without an answer the module keeps the height that it has with the spacing of the theme.
     */
    @Composable
    fun heightUse(settings: ModuleSettings): HeightUse? = null

    /** The fewest rows that a page with too little room gives an instance with these [settings]. */
    fun minimumRows(settings: ModuleSettings): Int = sizes.minimum.rows

    /** One line for the settings screen when the module can raise battery use whatever its [settings] are, or null. */
    @get:StringRes
    val batteryNote: Int?
        get() = null

    /**
     * Android runtime permissions, requested when the user adds the module. One that has a [setup] asks for them there,
     * with [SetupSession.ask], and not a second time.
     */
    val permissions: Set<String>

    /** What the module asks before it can work, or null when it works at once. */
    val setup: ModuleSetup?
        get() = null

    /** What the module can open over the page, or null when it has nothing but its place there. */
    val screen: ModuleScreen?
        get() = null

    /** The size of an instance that has none: a new one, or one with these [settings] from before sizes were saved. */
    fun firstSize(settings: ModuleSettings): ModuleSize = sizes.default

    /**
     * The smallest space that what an instance with these [settings] shows can have, when that is known only once it is
     * chosen, as with a widget. The user cannot make the instance smaller than this nor than its [sizes].
     */
    fun smallestContent(settings: ModuleSettings): DpSize = DpSize.Zero

    /**
     * For a module whose settings decide how tall it must be: how many pixels it needs for some settings. A change to
     * one that needs another height then also changes the size of the instance, unless the user set it by hand. Null
     * when the height does not follow the settings.
     *
     * @param settings the ones of now.
     * @param width of the place, in pixels.
     */
    @Composable
    fun neededHeight(settings: ModuleSettings, width: Int): ((settings: ModuleSettings) -> Int)? = null

    /**
     * One quiet line below the title of a choice in the settings screen, when the page cannot show what it asks for, or
     * null.
     *
     * @param place how large the module is on its page, in pixels.
     */
    @Composable
    fun noteOf(setting: Setting.Choice, settings: ModuleSettings, place: IntSize): SettingNote? = null

    /**
     * An instance with these [settings] was removed, alone or with its page, and the removal is saved. Frees what only
     * that instance used. An answer that other modules share stays.
     */
    suspend fun onRemoved(settings: ModuleSettings) = Unit

    /**
     * The settings of an instance changed from [before] to [after], and the change is saved. Frees what only the old
     * ones used, such as the answer of an earlier setup.
     */
    suspend fun onReconfigured(before: ModuleSettings, after: ModuleSettings) = Unit

    /**
     * The launcher opened with no setup in progress, and [inUse] has the settings of every instance of this module.
     * Frees what an earlier run reserved for an instance and none of them uses.
     */
    suspend fun freeLeftovers(inUse: List<ModuleSettings>) = Unit

    /**
     * Renders the module inside the space its page gives, which has the size of the instance. The page does not scroll
     * and cuts what is taller, so the module must work at its minimum size and at larger ones. While it needs its setup,
     * it shows a [SetupLine]. It does not run while the module is closed.
     */
    @Composable
    fun Content(settings: ModuleSettings, modifier: Modifier)

    /**
     * What the module says in one line while it is closed. The theme draws the line, with the [name] of the module. It
     * only runs then, so it must not read more than it needs. A module that needs its setup or has a problem gives the
     * same quiet line that its [Content] shows.
     */
    @Composable
    fun summary(settings: ModuleSettings): ModuleSummary
}

/** What a module does with the height of its place, in pixels. */
interface HeightUse {
    /**
     * The least height that shows everything that [place] shows with the spacing of the theme, when the module is drawn
     * with [spacing]. Zero for a module that hides itself.
     */
    fun least(place: IntSize, spacing: Spacing): Int

    /**
     * How tall its content is in [place], with the spacing of the theme, for a module that leaves the rest to the page.
     * Null for one that uses its whole place.
     */
    fun used(place: IntSize): Int? = null
}

/**
 * What a module says about a choice.
 *
 * @param isAboutSize whether another size of the module solves it, so that a tap leads to it.
 */
class SettingNote(val text: String, val isAboutSize: Boolean = false)

/** The closed state of a module. */
sealed interface ModuleSummary {
    /** The module hides itself, so it leaves no line and no gap. */
    data object Hidden : ModuleSummary

    /** There is nothing to add to the name, also while the module still reads its data. */
    data object NameOnly : ModuleSummary

    /** @param wide the same in two parts, for a theme whose closed line has the width of the screen. */
    data class Line(val text: String, val wide: WideLine? = null) : ModuleSummary
}

/** Whether the user can change more than the size and the place of the module. */
internal val BreuModule.hasSettings: Boolean
    get() = settings.isNotEmpty() || sharedSettings.isNotEmpty() || setup != null

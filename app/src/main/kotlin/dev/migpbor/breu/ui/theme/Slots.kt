package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * One way to draw a part of the interface, or to arrange a page. A variant only draws: what a screen reader says comes
 * from the function that modules and screens call, such as [BreuProgress], so it is the same in every variant.
 */
@Stable
sealed interface SlotVariant {
    /** Themes name the variant with it, also in files, so it must never change. */
    val id: String
}

/**
 * [Full] is for the book of the current book module and [Compact] for lists. [Beside] is a narrow column on the left of a
 * cover, at most as tall as it, which fills from the top.
 */
enum class ProgressSize { Full, Compact, Beside }

interface ProgressVariant : SlotVariant {
    /**
     * The id of the page background that draws the [ProgressSize.Full] size of this variant, or null when the variant
     * draws it itself. A theme with this variant is valid only with that background.
     */
    val drawnByBackground: String?
        get() = null

    /**
     * @param fraction from 0 to 1, and always 1 for a finished book.
     * @param finished tells a finished book from one that is almost at its end.
     */
    @Composable
    fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier)
}

/** The two must look different in every variant. */
enum class CheckboxKind { OnOff, OneOfSeveral }

interface CheckboxVariant : SlotVariant {
    @Composable
    fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier)
}

interface DividerVariant : SlotVariant {
    /** Takes the whole width. */
    @Composable
    fun Divider(modifier: Modifier)
}

/** [Page] is the row for the pages. [Stack] fits in the space that every module leaves empty at its top. */
enum class PageIndicatorSize { Page, Stack }

interface PageIndicatorVariant : SlotVariant {
    /** One mark for each page, in the middle of the space that [modifier] gives. */
    @Composable
    fun Row(count: Int, current: Int, size: PageIndicatorSize, modifier: Modifier)

    /** Takes the same space when the tab is not the current one, so that the names of the tabs line up. */
    @Composable
    fun Tab(current: Boolean, modifier: Modifier)
}

/** What the frame of a module knows about it. One that [NeverCloses] is not the open one of its page. */
enum class ModuleState { Open, Closed, NeverCloses }

interface ModuleFrameVariant : SlotVariant {
    /**
     * Whether it makes each module a slat as wide as the page with its margins, right below the one before. The item in
     * focus of a list of apps or books is then an open slat too.
     */
    val makesSlats: Boolean
        get() = false

    /**
     * Draws nothing around a [content] without height, which is a module that hides itself. The content is cut at its own
     * edges, but the frame may also draw in the gap around it.
     *
     * @param keepsColors whether the content must have the colors of the page around it, also when it is open.
     */
    @Composable
    fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit)
}

interface PageBackgroundVariant : SlotVariant {
    /**
     * Draws on the background color, which is already there, and puts the page over it.
     *
     * @param marks what the page says about its modules, for a variant that shows any of it.
     */
    @Composable
    fun Background(marks: PageMarks, content: @Composable () -> Unit)
}

interface AppMarkerVariant : SlotVariant {
    /**
     * The mark beside the name of an app, without a border.
     *
     * @param color already seen on the background, or transparent to only keep the place.
     */
    @Composable
    fun Marker(color: Color, modifier: Modifier)
}

/** What a page arrangement knows about a module, or about the visible one of a stack. */
@Immutable
data class ArrangedModule(val id: String, val neverCloses: Boolean, val asksToStartOpen: Boolean)

interface PageArrangementVariant : SlotVariant {
    /** Whether it closes any module. Only then do screen readers say which ones are open. */
    val closesModules: Boolean
        get() = true

    /**
     * The ids of the open modules among [modules], which are all the ones on screen, from top to bottom. One that never
     * closes is open whatever this gives.
     *
     * @param opened the module that the user opened, or null while the page is as it starts. It may be one that never
     * closes, or no longer be here.
     */
    fun open(modules: List<ArrangedModule>, opened: String?): Set<String>
}

/** The variant of each slot that a theme draws with. */
@Stable
data class SlotVariants(
    val progress: ProgressVariant,
    val checkbox: CheckboxVariant,
    val divider: DividerVariant,
    val pageIndicator: PageIndicatorVariant,
    val moduleFrame: ModuleFrameVariant,
    val pageBackground: PageBackgroundVariant,
    val pageArrangement: PageArrangementVariant,
    val appMarker: AppMarkerVariant
) {
    /** Whether no variant needs another one that is not here. */
    internal val workTogether: Boolean
        get() = progress.drawnByBackground.let { it == null || it == pageBackground.id }
}

/** The variants that a theme can choose from. */
@Stable
data class SlotRegistry(
    val progress: List<ProgressVariant>,
    val checkbox: List<CheckboxVariant>,
    val divider: List<DividerVariant>,
    val pageIndicator: List<PageIndicatorVariant>,
    val moduleFrame: List<ModuleFrameVariant>,
    val pageBackground: List<PageBackgroundVariant>,
    val pageArrangement: List<PageArrangementVariant>,
    val appMarker: List<AppMarkerVariant>
) {
    /** Null when any of [ids] is not registered in its slot. */
    fun find(ids: SlotIds): SlotVariants? {
        return SlotVariants(
            progress = progress.withId(ids.progress) ?: return null,
            checkbox = checkbox.withId(ids.checkbox) ?: return null,
            divider = divider.withId(ids.divider) ?: return null,
            pageIndicator = pageIndicator.withId(ids.pageIndicator) ?: return null,
            moduleFrame = moduleFrame.withId(ids.moduleFrame) ?: return null,
            pageBackground = pageBackground.withId(ids.pageBackground) ?: return null,
            pageArrangement = pageArrangement.withId(ids.pageArrangement) ?: return null,
            appMarker = appMarker.withId(ids.appMarker) ?: return null
        )
    }

    private fun <T : SlotVariant> List<T>.withId(id: String): T? = find { it.id == id }
}

/** Every variant of the app. A new one only has to be added here. */
val BuiltInSlots =
    SlotRegistry(
        progress = listOf(LineProgress, DotsProgress, SlatsProgress),
        checkbox = listOf(SquareCheckbox, DotCheckbox, BarCheckbox),
        divider = listOf(LineDivider, DotsDivider),
        pageIndicator = listOf(LinesPageIndicator, DotsPageIndicator, BarsPageIndicator),
        moduleFrame = listOf(NoModuleFrame, DotsModuleFrame, SlatModuleFrame),
        pageBackground = listOf(PlainPageBackground, LinePageBackground),
        pageArrangement = listOf(AllOpen, OneOpen),
        appMarker = listOf(SlitMarker, LyingSlitMarker, BeamMarker, DiamondMarker, SquareMarker, DotMarker)
    )

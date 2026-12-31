package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val TEXT_CONTRAST = 4.5f

/** What a mark that says something needs on its background. */
internal const val MARK_CONTRAST = 3f

/** The weights that both fonts have. */
private val Weights = 200..900

/** How tall a line can be, compared with the size of its text. */
private val LineHeights = 1f..2f

/** The built-in theme with this [id], or the default one when there is none. */
fun themeWithId(id: String): Theme = BuiltInThemes.find { it.id == id }?.orDefault() ?: DefaultTheme

/** A theme that is not valid is replaced whole, never mixed with the default one. */
internal fun Theme.orDefault(registry: SlotRegistry = BuiltInSlots): Theme =
    if (isValid(registry)) this else DefaultTheme

/** Whether everything drawn with this theme can be read and fits its place, and [registry] can draw all its parts. */
internal fun Theme.isValid(registry: SlotRegistry = BuiltInSlots): Boolean = dark.areValid() &&
    paper.areValid() &&
    corners.areValid() &&
    spacing.isValid() &&
    margins.areValid() &&
    type.isValid() &&
    registry.find(slots)?.workTogether == true

private fun Grays.areValid(): Boolean {
    val all = listOf(background, text, mutedText, raised, raisedMore, outline, faintOutline, separator)
    val behindText = listOf(background, raised, raisedMore)
    return all.all { it.isGray() } &&
        listOf(text, mutedText).all { ink -> behindText.all { contrast(ink, it) >= TEXT_CONTRAST } } &&
        listOf(outline, faintOutline).all { contrast(it, background) >= MARK_CONTRAST }
}

private fun Color.isGray() = alpha == 1f && red == green && green == blue

/** The contrast of WCAG, from 1 to 21. */
internal fun contrast(one: Color, other: Color): Float {
    val (darker, lighter) = listOf(one.luminance(), other.luminance()).sorted()
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun Corners.areValid() = listOf(buttons, other).all {
    when (it) {
        Corner.Full -> true
        is Corner.Radius -> it.size.isIn(0.dp, 32.dp)
    }
}

private fun Spacing.isValid() = line.isIn(0.5.dp, 4.dp) &&
    extraSmall.isIn(2.dp, 8.dp) &&
    small.isIn(4.dp, 16.dp) &&
    medium.isIn(8.dp, 24.dp) &&
    large.isIn(16.dp, 40.dp) &&
    extraLarge.isIn(24.dp, 56.dp) &&
    favorite.isIn(40.dp, 96.dp)

private fun PageMargins.areValid() = left.isIn(8.dp, 80.dp) && right.isIn(8.dp, 40.dp)

private fun Dp.isIn(smallest: Dp, largest: Dp) = value in smallest.value..largest.value

private fun TypeScale.isValid() = listOf(clock, initial, indexLetter).all { it.isValid(sizes = 32f..96f) } &&
    bookProgress.isValid(sizes = 24f..96f) &&
    listOf(
        moduleTitle,
        sharedPageTitle,
        itemTitle,
        bookTitle,
        articleTitle,
        listTitle,
        groupInitial,
        pageTitle,
        sectionTitle,
        firstAppName,
        appName
    ).all { it.isValid(sizes = 14f..40f) } &&
    listOf(
        favoriteName,
        filter,
        chosenFilter,
        body,
        bodySmall,
        label,
        detail,
        strongDetail,
        coverTitle,
        caption,
        dayTitle,
        weekDay
    )
        .all { it.isValid(sizes = 10f..24f) }

private fun TypeToken.isValid(sizes: ClosedFloatingPointRange<Float>) =
    size in sizes && lineHeight / size in LineHeights && weight in Weights

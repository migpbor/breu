package dev.migpbor.breu.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R

/** Text styles by purpose. Literata is for the clock, books, titles and large letters, Inter for the rest. */
@Immutable
data class BreuTypography(
    val clock: TextStyle,
    /** The name of a module that fills its page, at the top of it. */
    val moduleTitle: TextStyle,
    /** The name of a module that shares its page and still has a title. */
    val sharedPageTitle: TextStyle,
    /** The name of the one thing that a screen is about, such as a task, where the user also changes it. */
    val itemTitle: TextStyle,
    val bookTitle: TextStyle,
    val articleTitle: TextStyle,
    /** A book in a list with one line for each. */
    val listTitle: TextStyle,
    /** The percentage beside the cover of the current book. */
    val bookProgress: TextStyle,
    /** The letter that the list of every app is at, above its apps. */
    val initial: TextStyle,
    /** The other letters in that list. */
    val groupInitial: TextStyle,
    /** The letter beside the finger in the alphabet index, which must be readable at a glance. */
    val indexLetter: TextStyle,
    /** The name of a screen that is not a page, such as the settings. */
    val pageTitle: TextStyle,
    val sectionTitle: TextStyle,
    /** The first app of the letter that the finger chose. */
    val firstAppName: TextStyle,
    /** An app in the list of every app. */
    val appName: TextStyle,
    /** An app or a folder among the favorites, two of which share a line. */
    val favoriteName: TextStyle,
    /** What a list can be limited to. */
    val filter: TextStyle,
    val chosenFilter: TextStyle,
    /** The name of an option, or of something to open, in the settings and in edit mode. */
    val entry: TextStyle,
    /** The main thing to do on a screen of the settings. */
    val strongEntry: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    /** At the end of a line, such as the date of a task. */
    val detail: TextStyle,
    /** The same when it must not be missed. */
    val strongDetail: TextStyle,
    /** On the gray cover of a book that has none. */
    val coverTitle: TextStyle,
    val caption: TextStyle,
    /** An event inside a day of the month, where there is room for a few letters. */
    val dayTitle: TextStyle,
    /** The number of a day in the view of one week. */
    val weekDay: TextStyle,
    /** The same for today. */
    val strongWeekDay: TextStyle,
    /** What the sizes of the theme were multiplied by. */
    val factor: Float = 1f
)

/** @param factor what every size is multiplied by. */
internal fun TypeScale.toTypography(factor: Float = 1f) = BreuTypography(
    clock = clock.style(R.font.literata, factor).copy(fontFeatureSettings = "lnum, tnum"),
    moduleTitle = moduleTitle.style(R.font.literata, factor),
    sharedPageTitle = sharedPageTitle.style(R.font.literata, factor),
    itemTitle = itemTitle.style(R.font.literata, factor),
    bookTitle = bookTitle.style(R.font.literata, factor),
    articleTitle = articleTitle.style(R.font.literata, factor),
    listTitle = listTitle.style(R.font.literata, factor),
    bookProgress = bookProgress.style(R.font.literata, factor).copy(fontFeatureSettings = "lnum"),
    initial = initial.style(R.font.literata, factor),
    groupInitial = groupInitial.style(R.font.literata, factor),
    indexLetter = indexLetter.style(R.font.literata, factor),
    pageTitle = pageTitle.style(R.font.literata, factor),
    sectionTitle = sectionTitle.style(R.font.literata, factor),
    firstAppName = firstAppName.style(R.font.inter, factor),
    appName = appName.style(R.font.inter, factor),
    favoriteName = favoriteName.style(R.font.inter, factor),
    filter = filter.style(R.font.inter, factor),
    chosenFilter = chosenFilter.style(R.font.inter, factor),
    entry = appName.style(R.font.inter, factor),
    strongEntry = appName.copy(weight = 600).style(R.font.inter, factor),
    body = body.style(R.font.inter, factor),
    bodySmall = bodySmall.style(R.font.inter, factor),
    label = label.style(R.font.inter, factor),
    detail = detail.style(R.font.inter, factor),
    strongDetail = strongDetail.style(R.font.inter, factor),
    coverTitle = coverTitle.style(R.font.literata, factor),
    caption = caption.style(R.font.inter, factor),
    dayTitle = dayTitle.style(R.font.inter, factor),
    weekDay = weekDay.style(R.font.inter, factor),
    strongWeekDay = weekDay.copy(weight = 600).style(R.font.inter, factor),
    factor = factor
)

/** Material components pick their own slots, so each slot gets the closest Inter style. */
internal fun BreuTypography.toMaterial() = Typography(
    displayLarge = pageTitle,
    displayMedium = pageTitle,
    displaySmall = pageTitle,
    headlineLarge = pageTitle,
    headlineMedium = pageTitle,
    headlineSmall = pageTitle,
    titleLarge = sectionTitle,
    titleMedium = sectionTitle,
    titleSmall = label,
    bodyLarge = body,
    bodyMedium = bodySmall,
    bodySmall = caption,
    labelLarge = label,
    labelMedium = caption,
    labelSmall = caption
)

/** Both files are variable fonts with a weight and an optical size axis, which Android does not set by itself. */
@OptIn(ExperimentalTextApi::class)
private fun TypeToken.style(font: Int, factor: Float) = TextStyle(
    fontFamily =
        FontFamily(
            Font(
                resId = font,
                weight = FontWeight(weight),
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(weight),
                        FontVariation.Setting("opsz", size)
                    )
            )
        ),
    fontWeight = FontWeight(weight),
    fontSize = (size * factor).sp,
    lineHeight = (lineHeight * factor).sp
)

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

/** Text styles by purpose. Literata is for the clock and for book and article titles, Inter for the rest. */
@Immutable
data class BreuTypography(
    val clock: TextStyle,
    val bookTitle: TextStyle,
    val articleTitle: TextStyle,
    /** The letter beside the finger in the alphabet index, which must be readable at a glance. */
    val indexLetter: TextStyle,
    val pageTitle: TextStyle,
    val sectionTitle: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val caption: TextStyle
)

internal fun TypeScale.toTypography() = BreuTypography(
    clock = clock.style(R.font.literata).copy(fontFeatureSettings = "lnum, tnum"),
    bookTitle = bookTitle.style(R.font.literata),
    articleTitle = articleTitle.style(R.font.literata),
    indexLetter = indexLetter.style(R.font.inter),
    pageTitle = pageTitle.style(R.font.inter),
    sectionTitle = sectionTitle.style(R.font.inter),
    body = body.style(R.font.inter),
    bodySmall = bodySmall.style(R.font.inter),
    label = label.style(R.font.inter),
    caption = caption.style(R.font.inter)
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
private fun TypeToken.style(font: Int) = TextStyle(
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
    fontSize = size.sp,
    lineHeight = lineHeight.sp
)

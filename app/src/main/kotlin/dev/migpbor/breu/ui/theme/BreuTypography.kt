package dev.migpbor.breu.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R

/** Text styles by purpose. Literata is for the clock and for book and article titles, Inter for the rest. */
@Immutable
data class BreuTypography(
    val clock: TextStyle =
        style(R.font.literata, FontWeight.Normal, size = 72.sp, lineHeight = 80.sp)
            .copy(fontFeatureSettings = "lnum, tnum"),
    val bookTitle: TextStyle = style(R.font.literata, FontWeight.Medium, size = 28.sp, lineHeight = 36.sp),
    val articleTitle: TextStyle = style(R.font.literata, FontWeight.Medium, size = 20.sp, lineHeight = 28.sp),
    /** The letter beside the finger in the alphabet index, which must be readable at a glance. */
    val indexLetter: TextStyle = style(R.font.inter, FontWeight.SemiBold, size = 48.sp, lineHeight = 56.sp),
    val pageTitle: TextStyle = style(R.font.inter, FontWeight.SemiBold, size = 24.sp, lineHeight = 32.sp),
    val sectionTitle: TextStyle = style(R.font.inter, FontWeight.SemiBold, size = 18.sp, lineHeight = 24.sp),
    val body: TextStyle = style(R.font.inter, FontWeight.Normal, size = 16.sp, lineHeight = 24.sp),
    val bodySmall: TextStyle = style(R.font.inter, FontWeight.Normal, size = 14.sp, lineHeight = 20.sp),
    val label: TextStyle = style(R.font.inter, FontWeight.Medium, size = 14.sp, lineHeight = 20.sp),
    val caption: TextStyle = style(R.font.inter, FontWeight.Normal, size = 12.sp, lineHeight = 16.sp)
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
private fun style(font: Int, weight: FontWeight, size: TextUnit, lineHeight: TextUnit) = TextStyle(
    fontFamily =
        FontFamily(
            Font(
                resId = font,
                weight = weight,
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(weight.weight),
                        FontVariation.Setting("opsz", size.value)
                    )
            )
        ),
    fontWeight = weight,
    fontSize = size,
    lineHeight = lineHeight
)

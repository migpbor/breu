@file:UseSerializers(GraySerializer::class, DpSerializer::class)

package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * How Breu draws its interface, as data. Any value can be here, so [BreuTheme] only draws one that [isValid]. The fonts
 * are the same in every theme.
 */
@Immutable
@Serializable
data class Theme(
    val id: String,
    /** Null in a built-in theme, whose name comes from the string resources, as all text of the app does. */
    val name: String? = null,
    val dark: Grays,
    val paper: Grays,
    val corners: Corners,
    val spacing: Spacing,
    val margins: PageMargins,
    val type: TypeScale,
    val slots: SlotIds
)

/**
 * The colors of one version of a theme. Each must have equal red, green and blue.
 *
 * @property faintOutline the faintest gray a shape may have, which must still reach 3:1 on [background].
 * @property separator the line between two things. It says nothing that their places do not, so it may be fainter.
 */
@Immutable
@Serializable
data class Grays(
    val background: Color,
    val text: Color,
    val mutedText: Color,
    val raised: Color,
    val raisedMore: Color,
    val outline: Color,
    val faintOutline: Color,
    val separator: Color = outline
)

@Immutable
@Serializable
data class Corners(val buttons: Corner, val other: Corner)

@Immutable
@Serializable
sealed interface Corner {
    /** Half a circle at each end, whatever the size of the shape. */
    @Serializable
    @SerialName("full")
    data object Full : Corner

    /** Zero is a square corner. */
    @Serializable
    @SerialName("radius")
    data class Radius(val size: Dp) : Corner
}

/**
 * The only distances to use for padding, gaps and lines.
 *
 * @property favorite how tall the line of a favorite gets at most, in text of the usual size.
 */
@Immutable
@Serializable
data class Spacing(
    val line: Dp,
    val extraSmall: Dp,
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    val extraLarge: Dp,
    val favorite: Dp = 64.dp
)

/** The empty space beside the modules of a page. The [left] one is where a page background can draw. */
@Immutable
@Serializable
data class PageMargins(val left: Dp, val right: Dp)

/** The size and weight of each style of [BreuTypography]. */
@Immutable
@Serializable
data class TypeScale(
    val clock: TypeToken,
    val moduleTitle: TypeToken,
    val sharedPageTitle: TypeToken,
    val itemTitle: TypeToken,
    val bookTitle: TypeToken,
    val articleTitle: TypeToken,
    val listTitle: TypeToken,
    val bookProgress: TypeToken,
    val initial: TypeToken,
    val groupInitial: TypeToken,
    val indexLetter: TypeToken,
    val pageTitle: TypeToken,
    val sectionTitle: TypeToken,
    val firstAppName: TypeToken,
    val appName: TypeToken,
    val favoriteName: TypeToken,
    val filter: TypeToken,
    val chosenFilter: TypeToken,
    val body: TypeToken,
    val bodySmall: TypeToken,
    val label: TypeToken,
    val detail: TypeToken,
    val strongDetail: TypeToken,
    val coverTitle: TypeToken,
    val caption: TypeToken,
    val dayTitle: TypeToken,
    val weekDay: TypeToken
)

/** The [size] and [lineHeight] are in sp, so they also follow the text size of Android. */
@Immutable
@Serializable
data class TypeToken(val size: Float, val lineHeight: Float, val weight: Int)

/** The id of the variant that draws each part of the interface, as registered in [BuiltInSlots]. */
@Immutable
@Serializable
data class SlotIds(
    val progress: String,
    val checkbox: String,
    val divider: String,
    val pageIndicator: String,
    val moduleFrame: String,
    val pageBackground: String,
    val pageArrangement: String,
    val appMarker: String,
    val numbers: String,
    val cover: String,
    val letters: String,
    val filter: String,
    val shortcutButton: String,
    val calendarDay: String
)

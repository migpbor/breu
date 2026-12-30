package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/** The only content that may show color. Everything else uses the grayscale theme tokens. */
enum class ColorContent {
    BookCover,
    AppIcon,
    AppMarker,
    TaskList,

    /** An event or a task in the calendar. */
    CalendarItem,
    NewsImage,
    Widget
}

/** Decides which content shows its own color. By default news images and widgets are grayscale; the user can change each one. */
@Immutable
data class ColorPolicy(
    private val inColor: Set<ColorContent> =
        setOf(
            ColorContent.BookCover,
            ColorContent.AppIcon,
            ColorContent.AppMarker,
            ColorContent.TaskList,
            ColorContent.CalendarItem
        )
) {
    fun allowsColor(content: ColorContent): Boolean = content in inColor

    /** The filter to draw an image with, or null when it keeps its colors. */
    fun imageFilter(content: ColorContent): ColorFilter? = if (allowsColor(content)) null else GrayscaleFilter

    /** The color to draw a flat shape with, such as the marker next to an app name. */
    fun flatColor(content: ColorContent, color: Color): Color = if (allowsColor(content)) color else color.toGray()
}

private val GrayscaleFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Uses the same weights as [GrayscaleFilter], so a marker matches its icon. */
private fun Color.toGray(): Color {
    val gray = (0.213f * red + 0.715f * green + 0.072f * blue).coerceIn(0f, 1f)
    return Color(red = gray, green = gray, blue = gray, alpha = alpha)
}

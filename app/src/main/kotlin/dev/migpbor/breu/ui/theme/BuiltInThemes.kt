package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Fresta =
    Theme(
        id = "fresta",
        dark =
            Grays(
                background = Color.Black,
                text = Color.White,
                mutedText = Color(0xFFB3B3B3),
                raised = Color(0xFF141414),
                raisedMore = Color(0xFF262626),
                outline = Color(0xFF8C8C8C),
                faintOutline = Color(0xFF666666)
            ),
        paper =
            Grays(
                background = Color(0xFFF5F5F5),
                text = Color(0xFF111111),
                mutedText = Color(0xFF555555),
                raised = Color(0xFFEBEBEB),
                raisedMore = Color(0xFFDEDEDE),
                outline = Color(0xFF737373),
                faintOutline = Color(0xFF888888)
            ),
        corners = Corners(buttons = Corner.Radius(0.dp), other = Corner.Radius(0.dp)),
        spacing =
            Spacing(line = 1.dp, extraSmall = 4.dp, small = 8.dp, medium = 16.dp, large = 24.dp, extraLarge = 32.dp),
        type =
            TypeScale(
                clock = TypeToken(size = 72f, lineHeight = 80f, weight = 400),
                bookTitle = TypeToken(size = 28f, lineHeight = 36f, weight = 500),
                articleTitle = TypeToken(size = 20f, lineHeight = 28f, weight = 500),
                indexLetter = TypeToken(size = 48f, lineHeight = 56f, weight = 600),
                pageTitle = TypeToken(size = 24f, lineHeight = 32f, weight = 600),
                sectionTitle = TypeToken(size = 18f, lineHeight = 24f, weight = 600),
                body = TypeToken(size = 16f, lineHeight = 24f, weight = 400),
                bodySmall = TypeToken(size = 14f, lineHeight = 20f, weight = 400),
                label = TypeToken(size = 14f, lineHeight = 20f, weight = 500),
                caption = TypeToken(size = 12f, lineHeight = 16f, weight = 400)
            ),
        slots =
            SlotIds(
                progress = LineProgress.id,
                checkbox = SquareCheckbox.id,
                divider = LineDivider.id,
                pageIndicator = LinesPageIndicator.id,
                moduleFrame = NoModuleFrame.id,
                pageBackground = LinePageBackground.id,
                pageArrangement = AllOpen.id
            )
    )

/** Made of dots, with the grays, the spacing and the type of Fresta. */
internal val Reticula =
    Fresta.copy(
        id = "reticula",
        corners = Corners(buttons = Corner.Full, other = Corner.Radius(12.dp)),
        slots =
            SlotIds(
                progress = DotsProgress.id,
                checkbox = DotCheckbox.id,
                divider = DotsDivider.id,
                pageIndicator = DotsPageIndicator.id,
                moduleFrame = DotsModuleFrame.id,
                pageBackground = PlainPageBackground.id,
                pageArrangement = AllOpen.id
            )
    )

/** An id is saved with the layout, so it must never change. */
internal val BuiltInThemes = listOf(Fresta, Reticula)

/** Also takes the place of any theme that cannot be shown. */
val DefaultTheme = Fresta

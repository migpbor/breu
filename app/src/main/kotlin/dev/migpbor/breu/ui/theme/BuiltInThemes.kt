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
        margins = PageMargins(left = 60.dp, right = 24.dp),
        type =
            TypeScale(
                clock = TypeToken(size = 84f, lineHeight = 92f, weight = 300),
                moduleTitle = TypeToken(size = 32f, lineHeight = 42f, weight = 400),
                sharedPageTitle = TypeToken(size = 26f, lineHeight = 34f, weight = 400),
                itemTitle = TypeToken(size = 28f, lineHeight = 42f, weight = 400),
                bookTitle = TypeToken(size = 28f, lineHeight = 32f, weight = 400),
                articleTitle = TypeToken(size = 20f, lineHeight = 28f, weight = 500),
                listTitle = TypeToken(size = 17f, lineHeight = 22f, weight = 400),
                bookProgress = TypeToken(size = 38f, lineHeight = 40f, weight = 300),
                initial = TypeToken(size = 64f, lineHeight = 72f, weight = 300),
                groupInitial = TypeToken(size = 22f, lineHeight = 28f, weight = 400),
                indexLetter = TypeToken(size = 38f, lineHeight = 48f, weight = 400),
                pageTitle = TypeToken(size = 32f, lineHeight = 42f, weight = 400),
                sectionTitle = TypeToken(size = 20f, lineHeight = 28f, weight = 400),
                firstAppName = TypeToken(size = 21f, lineHeight = 28f, weight = 400),
                appName = TypeToken(size = 18f, lineHeight = 24f, weight = 400),
                favoriteName = TypeToken(size = 15f, lineHeight = 20f, weight = 400),
                filter = TypeToken(size = 15f, lineHeight = 20f, weight = 400),
                chosenFilter = TypeToken(size = 15f, lineHeight = 20f, weight = 600),
                body = TypeToken(size = 16f, lineHeight = 24f, weight = 400),
                bodySmall = TypeToken(size = 14f, lineHeight = 20f, weight = 400),
                label = TypeToken(size = 14f, lineHeight = 20f, weight = 500),
                detail = TypeToken(size = 13f, lineHeight = 17f, weight = 400),
                strongDetail = TypeToken(size = 13f, lineHeight = 17f, weight = 600),
                coverTitle = TypeToken(size = 12f, lineHeight = 14f, weight = 400),
                caption = TypeToken(size = 12f, lineHeight = 16f, weight = 400),
                dayTitle = TypeToken(size = 10f, lineHeight = 14f, weight = 400),
                weekDay = TypeToken(size = 20f, lineHeight = 24f, weight = 400)
            ),
        slots =
            SlotIds(
                progress = LineProgress.id,
                checkbox = SquareCheckbox.id,
                divider = LineDivider.id,
                pageIndicator = LinesPageIndicator.id,
                moduleFrame = NoModuleFrame.id,
                pageBackground = LinePageBackground.id,
                pageArrangement = AllOpen.id,
                appMarker = SlitMarker.id,
                numbers = TextNumbers.id,
                cover = PlainCover.id,
                letters = TextLetters.id,
                filter = LineFilter.id,
                shortcutButton = SlitsButton.id,
                calendarDay = LineCalendarDay.id
            )
    )

/** Everything is made of dots, as in docs/design/reticula. What a page shows is apart by its room, without a line. */
internal val Reticula =
    Fresta.copy(
        id = "reticula",
        dark =
            Fresta.dark.copy(
                text = Color(0xFFF2F2F2),
                mutedText = Color(0xFFA9A9A9),
                outline = Color(0xFF8A8A8A),
                faintOutline = Color(0xFF6A6A6A)
            ),
        corners = Corners(buttons = Corner.Full, other = Corner.Radius(12.dp)),
        spacing = Fresta.spacing.copy(favorite = 42.dp),
        margins = PageMargins(left = 24.dp, right = 24.dp),
        type =
            Fresta.type.copy(
                bookTitle = TypeToken(size = 26f, lineHeight = 29f, weight = 400),
                articleTitle = TypeToken(size = 20f, lineHeight = 24f, weight = 400),
                bookProgress = TypeToken(size = 30f, lineHeight = 35f, weight = 300),
                groupInitial = TypeToken(size = 24f, lineHeight = 31f, weight = 400),
                firstAppName = TypeToken(size = 24f, lineHeight = 31f, weight = 400),
                favoriteName = TypeToken(size = 16f, lineHeight = 21f, weight = 400),
                filter = TypeToken(size = 14f, lineHeight = 20f, weight = 400),
                chosenFilter = TypeToken(size = 14f, lineHeight = 20f, weight = 600),
                label = TypeToken(size = 15f, lineHeight = 20f, weight = 600)
            ),
        slots =
            SlotIds(
                progress = DotsProgress.id,
                checkbox = DotCheckbox.id,
                divider = DotsDivider.id,
                pageIndicator = DotsPageIndicator.id,
                moduleFrame = NoModuleFrame.id,
                pageBackground = PlainPageBackground.id,
                pageArrangement = AllOpen.id,
                appMarker = LargeDotMarker.id,
                numbers = DotNumbers.id,
                cover = DotsCover.id,
                letters = DotLetters.id,
                filter = PillFilter.id,
                shortcutButton = DotsButton.id,
                calendarDay = DotsCalendarDay.id
            )
    )

/**
 * Made of slats as wide as the screen, with one open at a time, as in docs/design/persiana. The page has the same
 * background as in the other themes, so that the start of the app shows no flash. The open slat has the other version.
 */
internal val Persiana =
    Fresta.copy(
        id = "persiana",
        dark =
            Fresta.dark.copy(
                text = Color(0xFFF2F2F2),
                mutedText = Color(0xFFA9A9A9),
                faintOutline = Color(0xFF7A7A7A),
                separator = Color(0xFF3D3D3D)
            ),
        paper =
            Fresta.paper.copy(
                text = Color.Black,
                mutedText = Color(0xFF505050),
                faintOutline = Color(0xFF8A8A8A),
                separator = Color(0xFFC4C4C4)
            ),
        margins = PageMargins(left = 24.dp, right = 24.dp),
        type =
            Fresta.type.copy(
                clock = TypeToken(size = 60f, lineHeight = 60f, weight = 300),
                bookTitle = TypeToken(size = 26f, lineHeight = 30f, weight = 400),
                articleTitle = TypeToken(size = 18f, lineHeight = 23f, weight = 400),
                bookProgress = TypeToken(size = 30f, lineHeight = 30f, weight = 300),
                initial = TypeToken(size = 52f, lineHeight = 52f, weight = 300),
                groupInitial = TypeToken(size = 20f, lineHeight = 26f, weight = 400),
                firstAppName = TypeToken(size = 22f, lineHeight = 28f, weight = 600),
                appName = TypeToken(size = 17f, lineHeight = 22f, weight = 400),
                label = TypeToken(size = 15f, lineHeight = 20f, weight = 600),
                caption = TypeToken(size = 13f, lineHeight = 17f, weight = 400)
            ),
        slots =
            SlotIds(
                progress = SlatsProgress.id,
                checkbox = BarCheckbox.id,
                divider = LineDivider.id,
                pageIndicator = BarsPageIndicator.id,
                moduleFrame = SlatModuleFrame.id,
                pageBackground = PlainPageBackground.id,
                pageArrangement = OneOpen.id,
                appMarker = LyingSlitMarker.id,
                numbers = TextNumbers.id,
                cover = PlainCover.id,
                letters = TextLetters.id,
                filter = WeightFilter.id,
                shortcutButton = SlatsButton.id,
                calendarDay = SlatCalendarDay.id
            )
    )

/** An id is saved with the layout, so it must never change. */
internal val BuiltInThemes = listOf(Fresta, Reticula, Persiana)

/** Also takes the place of any theme that cannot be shown. */
val DefaultTheme = Fresta

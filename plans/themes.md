Status: filed
Pre-approved by the owner on 2026-12-26: may be filed after a check against the final code, if no owner decision changes.

# Themes

A modular theme system, to build after phase 2 and before phase 3. A theme is data: tokens plus one chosen variant per slot. Checked against main at ef56700, with phase 2 merged.

It can start now: #39 to #50 are merged. They changed the same module contract and added the widget and reading modules, which have to be migrated too.

## What exists today

| Part | Today | Consequence |
| --- | --- | --- |
| Gray levels | Two fixed sets, dark and light (`Grayscale.kt`). Tests check that every color is gray and every text has 4.5:1 | Becomes theme data; the same tests run on every theme |
| Spacing | One fixed object (`Spacing.kt`), used in 19 files | Becomes a token |
| Type | Fixed styles in Literata and Inter (`BreuTypography.kt`) | Sizes and weights become tokens; the two fonts stay |
| Corners | No token; Material buttons are rounded | Needs two tokens: one for buttons and one for everything else |
| Dark and light | Saved in the layout as `theme` (version 2), chosen in the settings | Keeps its name and values; "light" is the paper version |
| Chosen theme | Does not exist | New field in the layout, version 3 |
| Dividers | Drawn separately in `AppSearch.kt`, `ScreenFrame.kt` and `PagesScreen.kt` | Move to the divider slot |
| Checkbox and single choice | Drawn in `Controls.kt` | Move to the checkbox slot |
| Page dots and tab mark | Drawn in `NavigationBars.kt` | Move to the page indicator slot |
| App bullet dot | Drawn in `AppList.kt` | It is content, not a slot: it moves to the shared theme code and looks the same in every theme |
| Page arrangement | `PageContent.kt` shows every module in full, one below the other | Becomes "all open" |
| Closed state | Does not exist: a module has only `Content` | Module contract change |
| Progress | `CurrentBookModule.kt` draws a thin horizontal line, and none for a book marked as finished. `RecentBooksModule.kt` shows only text. `progressText` in `ReadingContent.kt` writes the text of both: the rounded percentage, or "Finished" for a book marked as finished | Moves to the progress slot; the recent books gain the compact size, and "Finished" becomes "read" |
| Cover outline | Drawn in `ReadingContent.kt`, and in `RecentBooksModule.kt` for a book without a cover | It is content, like the app bullet dot: it moves to the shared theme code |
| Calendar day | Not on main; the calendar comes in phase 3 | Only specified here |

## Docs that must change

All of them change in the first issue, except the skill, which has already changed.

| Doc | Change |
| --- | --- |
| docs/PRD.md | New feature F23, Themes, before phase 3. F7 and F8: a finished book shows "read" instead of a percentage. F5: a look is a theme plus dark or paper. F11 and F12: calendar days and checkboxes come from slots; the month view itself is added to F11 by the first calendar issue of phase 3. F14: the export includes the chosen theme. F15: becomes the custom theme editor with theme import and export, and no longer offers other fonts. F21: the first run also picks a theme. Battery list: add Persiana |
| docs/ARCHITECTURE.md | Packages: `ui.theme`, `ui.settings`, `core.nav`. Module contract: open, closed and the request to start open. Layout: chosen theme. New section "Themes": tokens, slots, registry, fallback, the three themes and the calendar day specification |
| docs/VERIFICATION.md | Screenshots: every variant in dark and paper, full pages in Fresta, one page in Persiana. Architecture gate: modules do not draw slot parts. Battery check: measured in Fresta, dark |
| AGENTS.md | Module rules: open and closed instead of "one Composable". UI rules: spacing, corners and parts come from the theme. Testing rules: the same screenshot policy |
| .claude/skills/file-issues/SKILL.md | Already changed, to file these issues: it uses the label "themes" for `plans/themes.md` |

README.md, CLAUDE.md, the other skills and the earlier plans do not change.

## Theme specification

The first issue copies this section to docs/ARCHITECTURE.md. The owner approved it on 2026-12-26.

**Data.** An id, a name, the tokens (gray levels for dark and for paper, corner shapes for buttons and for the rest, spacing, type sizes and weights) and one variant id per slot. The built-in themes are serializable values in the app, so nothing extra is read at start. A theme is valid when every color is gray, text has at least 4.5:1, marks have at least 3:1, sizes are within limits, every variant id is registered and the variants work together: Fresta's progress needs Fresta's page background, which draws it. Otherwise the whole theme is replaced by Fresta, never mixed with it. An unknown theme id shows Fresta but stays saved.

**Slots.** Progress, checkbox, divider, page indicator, calendar day marker, module frame, page background and page arrangement. The registry holds the variants of each slot. The calendar day slot joins the code in phase 3.

| Slot | Fresta | Reticula | Persiana |
| --- | --- | --- | --- |
| Progress | Full size: the vertical line of the page, beside the module. Compact: thin horizontal line, with the read part thick and bright | Full size: grid of 100 dots, one per 1%. Compact: one row of 10 dots, one per 10% | Stack of 10 horizontal lines, one per 10%, that get thick from top to bottom |
| Checkbox | Small square outline that is filled when on | Dot outline that is filled when on | Thin bar that becomes a solid bar |
| Divider | Thin line | Dotted line | Thin line |
| Page indicator | Row of short vertical lines, with the current one bright and taller | Row of dots | Row of bars |
| Calendar day, month cell (phase 3) | Number with a bright thin line on its left on the selected day; a short mark below the number of a day with items | A ring around the number of the selected day; below the number, a dot sized by how busy the day is | A normal month grid inside the open slat: the number of the selected day in a solid block, and a short bar below a day with items |
| Calendar day, week form (phase 3) | Number with a thin line on its left on every day, bright on the selected one; the same short mark | A dot sized by how busy the day is, with the number; the selected day also has a ring | Each day of the week is a slat, and the selected day is open |
| Module frame | None | None, with a dotted divider between modules | Full-width slat: closed in page colors with a thin line, open in inverted colors |
| Page background | Thin vertical line on the left, bright beside what matters now | Plain | Plain |
| Page arrangement | All open | All open | One open at a time |

**Calendar day.** One slot with two forms, and every theme has both: a cell of the month grid, which is the default view, and a day of the week view. One variant id covers the two. The slot gets the date, whether it is today, selected or in a neighboring month, how many items it has, and up to two titles. When titles are shown, they take the place of the mark, dot or bar, followed by "+N" for the rest; the week form never shows titles. Today has a bold, underlined number in every theme, so it can be told apart from the selected day, and one day can be both. Days of the neighboring months are dimmed but still readable, at 4.5:1. How an item looks is content and the same in every theme, drawn by the shared theme code: an event is a filled gray block, a task has a bar on its side, and a finished task is struck through. A screen reader reads a day once, with its full date, whether it is today or selected, and its number of items, never the titles.

**Shared rules.** Corners are square in Fresta and Persiana, buttons included. Reticula has rounded corners and fully rounded buttons. A checkbox for one of several values must look different from an on or off one. Progress has a full size, for the current book, and a compact size, for lists. It always comes with its percentage in text, for screen readers too. A finished book shows "read" in text instead of the percentage, in every theme, and its progress is drawn full. Finished means 100% read or marked as finished in KOReader, also below 100%. The page background is true black in dark and the current paper gray in paper, so the start of the app, which is not part of a theme, shows no flash.

**Progress in dots.** In Reticula a dot is filled when its whole share was read. In both sizes, a started book has at least one dot and only a finished book has all of them, also when KOReader marks it as finished below 100%.

**Open and closed.** A module gives its full content and a one-line text summary; the theme draws the line, so the summary is text only. A closed module does not run its full content. A module may say that it never closes; only the app list does. A module may also ask to start open; only the current book does for now. An arrangement that shows every module open ignores the request. A module that hides itself leaves no frame, line or gap, open or closed.

**One open at a time.** The first module from the top that asks to start open starts open, wherever it is on the page. When none asks, the first one that can close starts open. Tapping a closed one opens it and closes the other; tapping the open one does nothing. The open module is remembered per page until Home is pressed or the launcher restarts. It is never saved in the layout. The app list is always shown in full, in page colors, and does not count as the open one.

**Inverted colors.** The open slat uses the grays of the other version of the same theme: paper grays on a dark page, dark grays on a paper page. They pass the same contrast checks.

**Vertical line in Fresta.** Beside the current book module, the line is the progress: bright from the top of the module down to the percentage, with a small minimum so that a started book is always visible, and down to the end of the module when the book is finished. It is plain when the book was not started or its progress is unknown. It always shows the progress, because a plain line beside a started book would read as 0%. Apart from that, a page has at most one bright segment: beside the field being typed in, or else beside the first thing from the top that matters now, such as the next event in the calendar. With none of these, the line stays plain.

## Group A: contract and migration

### Issue: Write the theme rules in the docs (#79)
Description: Update docs/PRD.md, docs/ARCHITECTURE.md, docs/VERIFICATION.md and AGENTS.md as listed under "Docs that must change" in plans/themes.md, and copy its "Theme specification" to a new Themes section of docs/ARCHITECTURE.md. The later issues and the reviewer read those docs, so this comes first. Say in the Themes section that the calendar day slot is built with the calendar module. No code changes.
Specs: docs/PRD.md (F5, F11, F12, F14, F15, F21, Non-functional requirements), docs/ARCHITECTURE.md (Packages, Module contract), docs/VERIFICATION.md (CI gates, Battery check), AGENTS.md (Module rules, UI rules, Testing rules)
Depends on: none
Acceptance criteria:
- [ ] docs/ARCHITECTURE.md has the table of slots for the three themes, including both forms of the calendar day
- [ ] No doc still says that a module has a single Composable, or that phase 4 lets the user change fonts, and the module contract describes open, closed and the request to start open
- [ ] docs/PRD.md places themes before phase 3, and the custom theme editor with import and export in phase 4

### Issue: Make the theme data (#80)
Description: Turn the fixed grays, spacing, corners and type sizes into tokens of a serializable theme with a dark and a paper version, and make the whole app read them from the current theme. Add the check that decides whether a theme is valid, and the fallback to the default theme. The only theme is `fresta`, which for now holds today's values, including today's fully rounded buttons, which have their own corner token, so nothing changes on screen. Fonts stay Literata and Inter: a theme can choose sizes and weights, not a font.
Specs: docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: Write the theme rules in the docs
Acceptance criteria:
- [ ] Every existing screenshot passes without being recorded again
- [ ] A test writes the theme as JSON and reads the same theme back
- [ ] Tests show that a color that is not gray, text below 4.5:1, a size out of limits, an unknown theme and damaged data all give the default theme, without a crash

### Issue: Add the slots and their registry (#81)
Description: Add the contract and the registry for the divider, checkbox, page indicator, progress, module frame and page background slots, and one variant id per slot in the theme. Move what the settings, edit mode and navigation draw today to the first variants, with the same look. The checkbox slot covers on or off and one of several values. The page indicator slot covers the row for swipeable pages and the mark of the current tab. Progress has a full and a compact size, and is told whether the book is finished, apart from the percentage. Today only the current book draws one, a thin horizontal line, so the first variant uses that line in both sizes. Each slot describes itself to screen readers in the same way in every variant. The page arrangement comes in its own issue, and the calendar day only in phase 3.
Specs: docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: Make the theme data
Acceptance criteria:
- [ ] Every existing screenshot passes without being recorded again
- [ ] A theme that names an unknown variant shows the default theme, proved by a test
- [ ] Screenshots in dark and paper show each variant in its states, such as progress at 0%, 47% and finished

### Issue: Move the existing modules to the slots (#82)
Description: Make the app search screen, the current book and the recent books modules ask for the divider and progress slots instead of drawing them. The recent books show only text today, so they gain the compact progress here. Also check the clock, favorites, app list and widget modules for the same problem. Both book modules show "read" in text instead of the percentage when the book is finished, which means 100% read or marked as finished in KOReader, also below 100%. Today a book marked as finished says "Finished" and one that is only at 100% says "100% read" (`progressText` in `ReadingContent.kt`). The 100% is the rounded percentage that the text shows today, so the text and the drawing never disagree. A book on hold below 100% keeps saying so after its percentage. The rule and the text live in the shared theme code, so every theme has them. Move the app bullet dot to the shared theme code, because it is content that looks the same in every theme, and the outline of the book covers for the same reason, also the empty one of a book without a cover. Add an architecture rule that fails when a module draws a line, border, background, shape, checkbox or progress by itself. Covers, app icons and widgets stay content of their modules.
Specs: docs/ARCHITECTURE.md (Themes), docs/VERIFICATION.md (CI gates), AGENTS.md (Module rules)
Depends on: Add the slots and their registry
Acceptance criteria:
- [ ] Existing screenshots pass without being recorded again, except those of recent books with a known progress and of finished books; only those change and the PR lists them
- [ ] A test proves that the rule catches a module that draws its own divider, checkbox or progress
- [ ] Tests prove that the current book and the recent books change their progress when the theme names another variant, and that both show "read" and no percentage for a book at 100% and for one marked as finished at 80%, also to screen readers

### Issue: Open and closed state in the module contract (#83)
Description: Extend the module contract: every module gives its full content and a one-line text summary, and can say that it never closes or ask to start open. The request is part of the contract, so any module can make it. Add the page arrangement slot, which decides what each page shows, with "all open" as its first variant and today's behavior, which ignores that request. Write the summaries of the clock (the time) and favorites (how many apps, or its quiet line). The app list never closes. The widget and reading modules show only their name until the next issue. A closed module does not run its full content, and one that hides itself leaves no frame or gap.
Specs: docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (Module rules)
Depends on: Move the existing modules to the slots
Acceptance criteria:
- [ ] Every existing screenshot passes without being recorded again
- [ ] Screenshots in dark and paper show the closed clock and favorites, including empty, error and large text, always in one line
- [ ] A test proves that a closed module does not run its full content
- [ ] A test module can ask to start open, and with "all open" nothing changes on the page

### Issue: Closed state of the widget and reading modules (#84)
Description: Write the summaries of the widget slot (the widget's name), the current book (title and percentage, or "read" when it is finished) and the recent books (how many, and the latest title). When one of them needs setup or has a problem, its summary is the same quiet line it shows when open. A closed widget stops listening for updates, and closed books decode no cover. The data sources must allow both: `WidgetSource` does not give the name of a chosen widget yet, only the names in the list to choose from, and `KoreaderBooksSource` always reads a book together with its cover. The current book asks to start open, through the module contract.
Specs: docs/ARCHITECTURE.md (Module contract, Themes), docs/PRD.md (F7, F8, F10), AGENTS.md (Battery rules)
Depends on: Open and closed state in the module contract
Acceptance criteria:
- [ ] Screenshots in dark and paper show each closed module, with a long title, with a finished book, with setup missing and with a problem
- [ ] A test proves that a closed widget stops listening, and that opening it again shows the same widget
- [ ] Tests prove that a closed book module decodes no cover, and that the current book is the only module that asks to start open

### Issue: One open at a time (#85)
Description: Add the second page arrangement: only one closable module is open and the others show one line with their name and summary. A page starts with the first module that asks to start open, wherever it is, or else with the first one that can close. Use only the module contract for this, with no special case for the book. The page returns to that start when Home is pressed or the launcher restarts. The app list is always shown in full and does not count as the open one. Nothing is animated, and the module that opens is brought into view. Swiping between pages, a swipe up for the search and a long press for edit mode must still work on a closed module, and one that hides itself takes no line. Until the theme picker exists, show this arrangement in the debug-only theme preview.
Specs: docs/ARCHITECTURE.md (Themes), docs/PRD.md (F3, F4), AGENTS.md (UI rules)
Depends on: Closed state of the widget and reading modules
Acceptance criteria:
- [ ] On the emulator, the current book starts open below the clock, a page without it starts with its first module that can close, and tapping another one opens it and closes the first
- [ ] Tests prove that screen readers get "open" or "closed" for each module, and an action to open a closed one
- [ ] On the emulator, swiping changes page and a long press opens edit mode over a closed module, a swipe up opens the search, and apps can be opened with the app list and with only the search
- [ ] Tests prove that a page with two modules that ask starts with the upper one, that Home and a restart bring the start back, and that opening and closing never changes the saved layout

## Group B: built-in themes

### Issue: Fresta parts (#86)
Description: Replace today's look with the Fresta variants for compact progress, checkbox, divider and page indicator, no module frame, and square corners everywhere, buttons included. Fresta is the default theme, so everyone gets this look after the update; the layout, favorites and settings stay as they are. The current book keeps today's full-size progress until the next issue, which puts it in the vertical line. Keep the round dots only if Reticula uses them.
Specs: docs/ARCHITECTURE.md (Themes), docs/PRD.md (F5, F23)
Depends on: Closed state of the widget and reading modules
Acceptance criteria:
- [ ] Screenshots in dark and paper show each Fresta part in its states, and one of several values looks different from on or off
- [ ] Every page, the settings and edit mode are recorded again in Fresta, dark and paper, with square corners and no boxes around modules
- [ ] On the emulator, updating over the previous version keeps pages, favorites and module settings

### Issue: Fresta line and book progress (#87)
Description: Add the Fresta page background: a thin vertical line on the left of every page. Beside the current book module this line is the full-size progress: bright from the top of the module down to the percentage, with a small minimum for a started book, the percentage in text and no horizontal line. For a finished book the whole line beside the module is bright and the text is "read". The line also has one bright segment beside the field being typed in or, in phase 3, the next event. Extend the slots so that a module gives its progress, or says which part of it matters now, without knowing how it is drawn. A theme that uses this progress without this page background is not valid and shows the default theme. The bright parts follow their module when the page scrolls and change without animation.
Specs: docs/ARCHITECTURE.md (Themes), docs/PRD.md (F7), AGENTS.md (UI rules, Battery rules)
Depends on: Fresta parts
Acceptance criteria:
- [ ] Screenshots in dark and paper show the current book not started, at 1%, 47% and 100%, marked as finished at 80%, and without known progress: the bright part goes from the top of the module down to the percentage, 1% is visible, and there is no horizontal line
- [ ] Screenshots in dark and paper show the segment beside a field of a test module while typing, and a plain line on a page where nothing matters now
- [ ] On the emulator, the bright part stays beside its module when the page scrolls and with large text, and the line covers no text and no touch area
- [ ] Screen readers read the book's percentage, or "read", once, and a test proves that this progress without its page background gives the default theme

### Issue: Reticula (#88)
Description: Add the second built-in theme, all open, made of dots: full-size progress as a grid of 100 dots, compact progress as one row of 10 dots, dotted dividers, dot checkboxes and page dots. In both sizes, a started book has at least one dot and only a finished one has all of them. Corners are rounded and buttons are fully rounded. The dots are drawn in one piece, so a list with 10 books scrolls smoothly. Until the theme picker exists, show it in the debug-only theme preview. The calendar dots stay in the specification.
Specs: docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules, Battery rules)
Depends on: Fresta parts
Acceptance criteria:
- [ ] Screenshots in dark and paper show every Reticula part, with rounded corners and fully rounded buttons
- [ ] Tests and screenshots at 0%, 1%, 47%, 99% and 100% show 0, 1, 47, 99 and 100 dots in full size, and 0, 1, 4, 9 and 10 in compact size; a book marked as finished at 80% shows all dots and "read"
- [ ] Filled and empty dots can be told apart in dark and paper, checked by a contrast test of at least 3:1
- [ ] Screen readers read the percentage, or "read", once, and never the dots one by one

### Issue: Persiana slats (#89)
Description: Add the third built-in theme, which uses one open at a time, with every module as a full-width slat. Closed slats use the page background with a thin line between them, and the open slat has inverted colors for everything inside it, with square corners, including text, dividers and icons that follow the text color. Covers, app icons and widgets keep their own color rule. The app list keeps the page colors, because it never closes and would make the screen bright. Until the theme picker exists, show it in the debug-only theme preview.
Specs: docs/ARCHITECTURE.md (Themes), docs/PRD.md (Non-functional requirements), AGENTS.md (UI rules)
Depends on: One open at a time, Fresta parts
Acceptance criteria:
- [ ] Screenshots in dark and paper show the Reading page in Persiana, as it starts in the default layout: the clock closed and the current book open
- [ ] The contrast test covers the inverted colors, with text at 4.5:1 or more
- [ ] On the emulator, every existing module is readable when open, including a widget and each quiet line

### Issue: Persiana parts (#90)
Description: Add the Persiana variants for progress (lines that get thick as the book is read), checkbox (a thin bar that becomes solid) and page indicator (a row of bars). They must also work inside the inverted open slat. The month cell and the week made of slats stay in the specification.
Specs: docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: Persiana slats
Acceptance criteria:
- [ ] Screenshots in dark and paper show every Persiana part in its states, a finished book included, on the page and inside the open slat
- [ ] On and off, and one of several values, can be told apart without color
- [ ] The settings and edit mode are usable in Persiana on the emulator, with large text too

## Group C: choosing a theme

### Issue: Save the chosen theme (#91)
Description: Add the chosen theme to the saved layout, as version 3, with a fixture and a migration test. The saved dark or light choice keeps its name and values. A layout without a theme opens in Fresta. An unknown theme id shows Fresta and stays saved. A damaged theme value must not count as a damaged layout, because today that would reset every page: only the theme goes back to the default.
Specs: docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (Module rules)
Depends on: Fresta parts
Acceptance criteria:
- [ ] The fixtures of versions 1 and 2 open with the same pages and settings, in Fresta, and keep dark or light
- [ ] Tests show that an unknown, empty or damaged theme value opens Fresta with every page intact
- [ ] A test proves that changing the theme changes nothing else in the saved layout

### Issue: Theme picker (#92)
Description: Replace the theme choice in the launcher settings with a screen that shows a small preview of Fresta, Reticula and Persiana, plus the choice between dark and paper. The previews use fixed sample content and the real variants, never the user's books or apps, and follow the chosen dark or paper version. Persiana and paper each show the battery note. A tap applies the theme at once, including the status bar and window background. The app icon and splash do not change.
Specs: docs/PRD.md (F5, F23, Non-functional requirements), docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules, Battery rules)
Depends on: Fresta line and book progress, Reticula, Persiana parts, Save the chosen theme
Acceptance criteria:
- [ ] Screenshots in dark and paper, Portuguese and English and with large text, show the three previews and the battery notes
- [ ] On the emulator, each theme can be chosen in dark and paper and is still there after a restart, with no flash of another color
- [ ] On the emulator, switching through all themes leaves the pages, module settings and favorites as they were
- [ ] Screen readers read each theme's name, whether it is chosen, and its battery note

## Later phases

- Phase 3: the calendar day slot is built with the calendar module, as specified above: first the month cell of the three themes, then their week form. The calendar also reports the next event to Fresta's vertical line. The tasks module uses the checkbox slot. Both need a closed summary.
- Phase 4: custom theme editor, and theme import and export. An imported theme goes through the same check and fallback.

## Ambiguities

Decided by the owner on 2026-12-26:

- In Persiana the current book starts open wherever it is on the page. Without it, the first module that can close starts open. Asking to start open is a general part of the module contract.
- In Persiana the app list keeps the page colors and does not count as the open module.
- The open module is remembered per page until Home is pressed or the launcher restarts.
- In Fresta the bright segment goes to the field being typed in, then to the first thing from the top that matters now.
- In Fresta the full-size progress is the vertical line beside the current book. The horizontal line is only the compact size, for lists.
- Reticula has rounded corners and fully rounded buttons. Fresta and Persiana have square corners.
- Reticula's compact progress is one row of 10 dots.
- A finished book shows "read" in text instead of a percentage, in every theme, also when KOReader marks it as finished below 100%.
- The other proposed parts are approved as specified, and can be adjusted on the screenshots.
- Fresta replaces today's look, which is not kept as a fourth theme.
- The calendar opens in a month view, with a week view as an option. So the calendar day has two forms in every theme, and Persiana uses slats only in the week.
- The file-issues skill changes to accept this file, with the label "themes", only when the issues are filed.

Decided by the owner on 2026-12-26, after using the app on the phone (#96):

- A page is exactly one screen and never scrolls. Modules must work at their minimum size and at larger ones, and the docs win where an older plan or issue, of any phase, assumes a scrolling page.

Decided by the owner on 2026-12-26, after using the app on the phone (#97):

- There is no search module. A swipe up on any page opens the app search, a screen of its own. No theme draws a search module; the screen uses only the tokens and the divider slot.

Resolved here from those decisions:

- The owner described the month cell of Fresta by its line, of Reticula by its dots and of Persiana by its normal grid. The rest is proposed here, to adjust on the screenshots: the bold, underlined number of today, the ring of Reticula in the month, and the solid block and short bar of Persiana.
- The book progress and the bright segment share one line. The progress is always shown, so a page can also have a bright segment beside another module, for example the next event.
- "Only a finished book has all dots" means 100% read or marked as finished in KOReader. The same goes for the other themes: a finished book has a full progress, so that the drawing never disagrees with "read".

Contradictions in the docs, resolved in the first issue:

- F15 promises a choice of fonts in phase 4, but fonts stay Literata and Inter. F15 keeps sizes, grays and gestures.
- AGENTS.md asks for a battery note per module setting; the theme is not a module setting. The picker shows the same note.
- The roadmap has no place between phases 2 and 3. Themes get their own feature, F23, marked "before 3", and the MVP includes it.
- AGENTS.md asks every module for dark and light screenshots. Those stay, in Fresta only; Reticula is covered by its variants and previews, not by full pages.

Risk to watch: the open slat is bright, so Persiana may go above the 1% battery target. The phase gate measures the default theme only, and the note in the picker covers Persiana.

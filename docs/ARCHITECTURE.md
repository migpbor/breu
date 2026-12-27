# Architecture

A single-module Kotlin app built around a module system: a core that renders the user’s layout, independent feature modules on top of it, and one data source per external system underneath. KOReader is never modified; the launcher reads its files and hands books back to it with an Android intent.

## Stack

Kotlin, Jetpack Compose with Material 3, coroutines and Flow, kotlinx.serialization for the layout, DataStore for settings, Room for tasks, notes, RSS sources and cached items, WorkManager for feed refresh, AlarmManager for task reminders, Coil for news images and covers (with a grayscale transform), androidx.palette for each app icon’s main color (computed once and cached), LuaJ to parse KOReader’s Lua metadata. Gradle with a version catalog. Min SDK 26, target the latest stable SDK.

## Packages

| Package | Responsibility |
| --- | --- |
| `core.module` | Module contract, module registry, layout model and layout store |
| `core.nav` | Navigation host: renders the layout as swipeable pages or bottom tabs, places the modules of each page on its grid, lets the page arrangement of the theme decide which modules are open, and remembers the open module of each page |
| `core.setup` | Runs a module’s setup: shows its steps, opens system screens, survives a restart of the launcher |
| `core.edit` | Edit mode: add, remove, resize, drag modules; opens each module’s settings; create, delete, rename and reorder pages, and move modules between them |
| `ui.theme` | Themes: tokens (grays for dark and paper, corners, spacing, type sizes and weights), the slots with the registry of their variants, the built-in themes, and the check with its fallback. Also the shared drawing of content that looks the same in every theme, such as the app bullet dot, cover outlines and calendar items. A color policy decides where covers, icons, images and widgets may show color |
| `ui.settings` | App settings screen: navigation style, theme picker with dark or paper, Home app |
| `modules.apps` | App list and favorites modules, the app search screen (`AppSearch`) and the alphabet index (`AlphabetIndex`), which share their rows and styles |
| `modules.reading` | The choice of the reading folders; current book, recent books, later highlights, stats and goal modules |
| `modules.clock` | Clock and date module |
| `modules.widget` | Widget slot module: shows one widget of another app, chosen in its setup, with its own color setting. `data.widgets` hosts it |
| `modules.calendar` | Calendar module: reads `CalendarContract`, merges dated tasks |
| `modules.tasks` | Tasks and notes module: lists, checklists, reminders |
| `modules.news` | News module: RSS sources, cards, refresh |
| `data.*` | One data source per external system: apps, web search (`data.search`), clock, widgets (`AppWidgetHost`), folders (the KOReader and books folders the user picked), KOReader, books (EPUB files, with their cache), calendar, tasks DB, RSS, notifications |
| `platform` | Intents (open book, launch app, open calendar, open browser), Home role, alarms, permissions |

## Module contract

Every feature on screen is a module. A module declares an id, a display name, a one-line description, a settings schema with defaults and a battery-impact flag per setting (the settings screen shows the battery note from it), an optional battery note for a module that can raise battery use whatever its settings are, the permissions it needs, its minimum and default size, optionally the smallest space that the content of one instance needs, and its two states, open and closed.

**Open and closed.** The page arrangement of the theme decides which modules are open, and the module only provides both states:

- **Open.** Its full content, a Composable drawn inside the space its page gives.
- **Closed.** A one-line summary, as text only. The theme draws the line, with the module’s name, and the full content does not run. A module that needs setup or has a problem gives the same quiet line it shows when open.
- **Never closes.** A module may say so. Only the app list does.
- **Request to start open.** Any module may ask to start open. Only the current book does for now. An arrangement that shows every module open ignores the request.
- **Hidden.** A module that hides itself leaves no frame, line or gap, open or closed.

A module asks the theme’s slots for its dividers, checkboxes and progress and never draws them itself, as described in Themes.

A module can also declare a **setup** (`ModuleSetup`), for what it must ask before it can work, such as a widget or a folder:

- **Start.** It starts right after the user adds the module, unless the module says that a shared answer already exists. A module that still needs it shows one quiet `SetupLine` on the page, and a tap starts it. This also covers modules of the default layout, which are never added. The module’s settings have a button to start it again.
- **Steps.** The module draws its own steps in Breu’s setup screen. For a screen of Android or of another app it opens a `SystemScreen`, which a data source creates and which starts itself with the activity and a request code. So a step can be a plain intent or a call such as `AppWidgetHost.startAppWidgetConfigureActivityForResult`. The module gets back whether the user accepted and what was picked, and never starts an activity itself.
- **Draft.** What the user chose so far is a draft that survives Android closing Breu behind a system screen.
- **Answer.** An answer of one instance is a `SetupAnswer` saved in that instance’s settings when the setup finishes. An answer that several modules share is saved by their data source instead, and stays when one of them is removed.
- **Cancel.** Back, Home or Cancel closes the setup without changing the saved answer, and the module frees what the draft had reserved. If the answer cannot be saved, the setup stays open and says so.

**Cleanup** (`onRemoved`) receives the settings of a removed instance and frees what only it used. When the settings of an instance change, `onReconfigured` receives the old and the new ones, so that the widget slot can free a widget the user replaced. `onRemoved` runs once, after the removal is saved, for a removed module and for each module of a deleted page, and not when a module moves to another page. If Android stops the app between the save and the cleanup, the cleanup does not run later, so a module that reserves something in the system also has `freeLeftovers`. It runs when Breu opens anew, with the settings of every instance of the module, and frees what none of them uses.

**Gestures.** A sideways swipe, a swipe up and a long press belong to the page (`PageGestures`). The direction in which the finger went further decides which swipe it was, when it is lifted. What scrolls inside the page keeps its own drags, also at its end, and a drag that starts in Android’s gesture area at the bottom edge is left to Android. The dots and the tabs take the swipe up too, because an app list can fill its page. A module that shows views of another app, such as a widget, must not let them take a gesture of the page: it opens edit mode itself with `LocalEditPage`, and gives those views only taps and scrolling up and down. A drag up or down over a widget goes to the page only when nothing under the finger scrolls, and is never a tap.

**App search.** It is not a module but a screen that `MainActivity` opens in place of the page, from the swipe up, the button in the launcher settings or the action for screen readers. It is always available, so no module has to stay for the apps to be reachable. What is typed stays only in memory, survives turning the phone and is cleared when the search closes, also because Breu was left. `SuggestedAppsSource` saves which apps were opened from it, at most five, and nothing while the user has suggestions off. Install times are read only while the search is open. `WebSearchSource` (`data.search`) saves whether the user wants to search the web and hands the text over with `ACTION_WEB_SEARCH`, as an extra, so that it is not in the logs of Android. It goes to the app chosen for web searches, or else to the default browser when it can search. When neither exists, Android asks which app to use. Breu never builds the address of a search site. The style of the search is the one of the first app list in the layout, or else of the first favorites module.

**Alphabet index.** It is not a module either. `AlphabetIndex.Around` draws the page, or the list of every app in its place, and the letters over both. The letters are always the same node, because the finger that opens the list there also moves it. `IndexStrip` is the room it takes: 24 dp for the letters, just inside the area of Android’s back gesture (`systemGestures`), so nothing has to be reserved from Android and the gesture works along the whole edge. With button navigation that area is empty and the letters are at the edge. `NavigationHost` and the resize screen make the page narrower by the strip, less the margin that the page already has. A touch on the letters never reaches the page, and only starts there; after that the finger can be anywhere. When the letters do not fit, some are not drawn and the places stay. The open list is not saved in the layout, survives turning the phone and closes when Breu is left. The edge is in the layout (`index`, since version 4), and an older layout gets the right one and keeps its app list.

The layout is a serializable tree, layout → pages or tabs → module instances with their settings, saved in DataStore and exported as JSON. It also holds the navigation style, the edge of the alphabet index, the id of the chosen theme and the choice of dark or paper. Changing the theme changes nothing else in it, and a damaged theme value resets only the theme, never the pages. Each module instance also saves its size, as described in Page grid. Which module is open is never saved. Modules never import each other; they share data only through `data.*` repositories (for example, the calendar module reads dated tasks from the tasks repository). The search was a module until version 3 of the layout: `Layout.repaired` drops it on every read, whatever version saved it, and keeps its page. The id of a removed module is never used again. Adding a feature means adding a module and registering it, never editing the home screen.

## Page grid

A page is exactly one screen and never scrolls. It has 10 rows of the same height, with a gap of 16 dp between them, which always fill the area that the system bars and the dots or tabs leave.

- **Size.** A module instance has a height in rows and a full or half width (`ModuleSize`). Two of half width in a row share a line, which is as tall as the taller one. A module that hides itself takes no rows. The page cuts what is taller than its place.
- **Declared sizes.** Each type of module declares a minimum and a default size (`ModuleSizes`), and half width only when it works there. A minimum counts on rows of at least 50 dp, times the text size of the user. The app list fills its page: until it is given a size, none is saved and it takes every row that is left.
- **Using the space.** Content follows the size of the module, and starts at its left edge and 8 dp below its top, so that edges line up. The digits of the clock are as large as its width and height allow. The cover of the current book grows with the module up to 160 x 240 dp, the size that is cached, and its text is beside it. A recent book is as tall as its cover while its author and progress fit in one line. Favorites have two columns where a name fits in each; at the smallest size, styles with icons show only the icons. `textScale` tells how much more room large text needs.
- **Fitting.** `Layout.fitted` runs on every read and every save, so a saved page never has more than 10 rows. Modules first shrink, the tallest one first and never below their minimum. The ones that still do not fit move, in order, to a new page right after. It is also the migration to version 3: a module without a size gets its default, and the small, medium and large heights that a widget had become 2, 3 and 5 rows. A module that this version does not know keeps its place and takes no rows.
- **Resizing.** `ResizeScreen` draws the page at its real size and scales it down, without reacting to touches. The user drags the bottom edge of the selected module, or uses buttons, which also change the width. During a drag only the frames move, and each module gets its new size once, after the drop, so a widget redraws once. A module does not get lower than its declared minimum nor than `smallestContent`, unless it already is. The sizes edited are always those of the saved 10 rows.
- **No room.** Adding, moving, reordering and resizing are a `Placement`. A module grows only into free rows, or into those of an app list without a size. A new module takes its default size, or the free rows when there are fewer, down to its minimum. When a page would need more rows than it has, edit mode saves nothing and asks: make other modules smaller, or put the module on a new page right after. Cancel changes nothing. Fitting stays as the repair for everything else.
- **Limits of a widget.** `WidgetSource` reads the limits that the app of a widget declares. The view of the widget never gets larger than them and the rest of the slot stays empty; a widget that cannot be resized keeps the size it starts with. Its smallest size is the `smallestContent` of the slot.
- **Large text and small screens.** When 10 rows would be too low to read, the screen gets fewer and taller ones. The same fitting then runs only for drawing: a page that needs it goes on in one more screen, with its own dot or tab, and the saved layout does not change. With very large text, two modules of half width take a line each.
- **Scrolling.** Only the app list and widgets that scroll by themselves may scroll, inside their own area. A list in any other module shows as many whole items as fit (`WholeItems`).
- **Keyboard.** The keyboard never changes the grid. The page moves up only when the keyboard would cover the field being typed in.

## Themes

A theme decides how Breu draws its interface, never what the user has on each page. There are three built-in themes: Fresta, the default, Reticula and Persiana. Each has a dark and a paper version; the layout saves paper as `Light`.

Issues #80 to #92 build this section, in the order of `plans/themes.md`. No theme draws a search module: the app search is a screen of its own and uses only the tokens and the divider slot. The calendar day slot is the exception: it is built with the calendar module in phase 3, first the month cell of the three themes and then their week form. The custom theme editor and theme import and export come in phase 4, and an imported theme goes through the same check and fallback.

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

**Fonts and battery.** The fonts are Literata and Inter in every theme; a theme chooses only sizes and weights. The theme is not a module setting, so the theme picker itself shows the battery note, for Persiana and for paper.

## KOReader integration (read-only)

- Folders: the user picks the KOReader folder and one or more books folders once, in the setup that every reading module shares (`FoldersSetup`). `data.folders` saves the choice and keeps only read access to them; removing a module changes nothing. It accepts only the internal storage, and as KOReader's folder only one with `settings.reader.lua` or `styletweaks`, which a new KOReader makes before it saves any settings. A path that KOReader wrote, also one that starts with `/sdcard`, becomes a document by its place inside a chosen folder, never by a similar name.
- Current book: `lastfile` in `koreader/settings.reader.lua`. `KoreaderBooksSource` joins it with the progress and the EPUB each time a screen starts to collect it, so on every return to Breu, and opens only the files whose size or date changed. Nothing is watched. KOReader saves the progress when it closes a book, every 15 minutes by default while reading, and after it leaves the screen (1.3 seconds after Home on an emulator). Breu has usually read by then, so right after Home the percentage can be the one from before that visit, until the next return to Breu. A file that is not an EPUB, or an EPUB that Breu cannot read, shows its file name without a cover. A moved or deleted book is `Missing`. When `lastfile` is KOReader’s own guide, the current book is the newest one in the history that is not the guide.
- KOReader’s own guide: KOReader writes `koreader/help/quickstart-<language>-<version>.html` and opens it on its first start. It is never a current or recent book. Both the folder and the name must match, so an HTML file of the user stays.
- Recent books: `koreader/history.lua`, in its order, which is the newest first. `KoreaderBooksSource` leaves out the current book, KOReader’s own guide, books that are gone or outside the chosen folders, and entries without a path, and goes on down the history until it has as many books as asked. It reads when the current book does and shares the same caches, so each book is opened once.
- Progress and status: the sidecar next to each book, `<name>.sdr/metadata.<ext>.lua` (`percent_finished`, `summary.status`). KOReader can also keep this metadata in a central `docsettings` or `hashdocsettings` folder. Those two are not supported: show the book without progress and one line telling the user to set the metadata location to the book folder. That applies when there is no file next to the book and `document_metadata_folder` is `dir` or `hash`; a file still next to the book counts, because KOReader removes it when it saves elsewhere.
- Title, author, cover: the EPUB’s own OPF and cover image, read by `data.books` from one private temporary copy of at most 256 MB. The first title and the first author count. A small cover is cached with them in private storage until the size or date of the file changes. A book that is damaged, too large or points outside itself is `Invalid`; one whose cover is missing, unsupported (SVG), damaged or too large only has no cover.
- Stats (phase 5): a private copy of `koreader/settings/statistics.sqlite3`, never the live file.
- Opening a book: `ACTION_VIEW` with the book’s MIME type, targeted at package `org.koreader.launcher`, and the book’s address in KOReader’s own file provider: `content://org.koreader.launcher.provider/external/<path in the internal storage>`. KOReader turns the address into the real path. The SAF document URI is not used, because some phones with Android 16 resolve it to a path under `/mnt/user`, which KOReader v2026.07.1 cannot open: it then opens its last book, or stays on the open one, without a word. No access is granted, because the file is already KOReader’s to open. The SAF URI with `FLAG_GRANT_READ_URI_PERMISSION` is left only for a KOReader without that provider. KOReader also opens its last book when the file is gone, so Breu checks that the book exists first and shows a quiet line if not. Tests must check that the original file and position open, never an imported copy, because progress would then belong to the copy.
- Package id: keep it in one constant. The F-Droid build uses `org.koreader.launcher.fdroid` and is not supported yet.

InkNest (MIT license) already implements all of these readers and documents their edge cases in its `docs/en/koreader-integration.md`. Agents may port its parsers with the copyright notice kept; the fixtures and tests are written fresh for this repo.

## Constraints

- Network access only inside the news module’s data source; any other module touching the network fails CI.
- No account login.
- No background work outside the news refresh (WorkManager, user-set interval) and task reminder alarms.
- Each permission (calendar, notifications, exact alarms, KOReader folders) is requested only when the user adds the module that needs it.
- Installed apps are discovered through a `<queries>` element for launcher activities, and the apps that search the web and the default browser through two more. Do not request `QUERY_ALL_PACKAGES`; Google Play restricts it.
- Task reminders use `SCHEDULE_EXACT_ALARM`, which is denied by default on Android 14 and later. Ask for it when the user adds the module, and show a clear state when it is refused.
- No writes to KOReader folders. Lua parsing runs sandboxed with size and instruction limits. A Lua file of at most 2 MB may only build and return one table of plain values: there are no libraries, and a file with other code, such as a call, loop, condition or function, is `Invalid` and never runs. Each instruction therefore runs at most once, up to 1,000,000.
- Every data source returns a typed result (`Ok`, `Missing`, `Invalid`) instead of throwing, so a failing module degrades alone.

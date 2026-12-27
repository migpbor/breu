# Architecture

A single-module Kotlin app built around a module system: a core that renders the user’s layout, independent feature modules on top of it, and one data source per external system underneath. KOReader is never modified; the launcher reads its files and hands books back to it with an Android intent.

## Stack

Kotlin, Jetpack Compose with Material 3, coroutines and Flow, kotlinx.serialization for the layout, DataStore for settings, Room for tasks, notes, RSS sources and cached items, WorkManager for feed refresh, AlarmManager for task reminders, Coil for news images and covers (with a grayscale transform), androidx.palette for each app icon’s main color (computed once and cached), LuaJ to parse KOReader’s Lua metadata. Gradle with a version catalog. Min SDK 26, target the latest stable SDK.

## Packages

| Package | Responsibility |
| --- | --- |
| `core.module` | Module contract, module registry, layout model and layout store |
| `core.nav` | Navigation host: renders the layout as swipeable pages or bottom tabs |
| `core.setup` | Runs a module’s setup: shows its steps, opens system screens, survives a restart of the launcher |
| `core.edit` | Edit mode: add, remove, drag modules; opens each module’s settings; create, delete, rename and reorder pages, and move modules between them |
| `ui.theme` | Grayscale tokens only (dark and light), fonts, sizes; a color policy decides where covers, icons, images and widgets may show color |
| `ui.settings` | App settings screen: navigation style, theme, Home app |
| `modules.apps` | App list, search and favorites modules |
| `modules.reading` | The choice of the reading folders; current book, recent books, later highlights, stats and goal modules |
| `modules.clock` | Clock and date module |
| `modules.widget` | Widget slot module: shows one widget of another app, chosen in its setup, with its own height and color settings. `data.widgets` hosts it |
| `modules.calendar` | Calendar module: reads `CalendarContract`, merges dated tasks |
| `modules.tasks` | Tasks and notes module: lists, checklists, reminders |
| `modules.news` | News module: RSS sources, cards, refresh |
| `data.*` | One data source per external system: apps, clock, widgets (`AppWidgetHost`), folders (the KOReader and books folders the user picked), KOReader, books (EPUB files, with their cache), calendar, tasks DB, RSS, notifications |
| `platform` | Intents (open book, launch app, open calendar, open browser), Home role, alarms, permissions |

## Module contract

Every feature on screen is a module. A module declares an id, a display name, a one-line description, a settings schema with defaults and a battery-impact flag per setting (the settings screen shows the battery note from it), an optional battery note for a module that can raise battery use whatever its settings are, the permissions it needs, and one Composable that renders it inside the space its page gives. It can also react to the Home button, as the search module does to clear its text.

A module can also declare a **setup** (`ModuleSetup`), for what it must ask before it can work, such as a widget or a folder:

- **Start.** It starts right after the user adds the module, unless the module says that a shared answer already exists. A module that still needs it shows one quiet `SetupLine` on the page, and a tap starts it. This also covers modules of the default layout, which are never added. The module’s settings have a button to start it again.
- **Steps.** The module draws its own steps in Breu’s setup screen. For a screen of Android or of another app it opens a `SystemScreen`, which a data source creates and which starts itself with the activity and a request code. So a step can be a plain intent or a call such as `AppWidgetHost.startAppWidgetConfigureActivityForResult`. The module gets back whether the user accepted and what was picked, and never starts an activity itself.
- **Draft.** What the user chose so far is a draft that survives Android closing Breu behind a system screen.
- **Answer.** An answer of one instance is a `SetupAnswer` saved in that instance’s settings when the setup finishes. An answer that several modules share is saved by their data source instead, and stays when one of them is removed.
- **Cancel.** Back, Home or Cancel closes the setup without changing the saved answer, and the module frees what the draft had reserved. If the answer cannot be saved, the setup stays open and says so.

**Cleanup** (`onRemoved`) receives the settings of a removed instance and frees what only it used. When the settings of an instance change, `onReconfigured` receives the old and the new ones, so that the widget slot can free a widget the user replaced. `onRemoved` runs once, after the removal is saved, for a removed module and for each module of a deleted page, and not when a module moves to another page. If Android stops the app between the save and the cleanup, the cleanup does not run later, so a module that reserves something in the system also has `freeLeftovers`. It runs when Breu opens anew, with the settings of every instance of the module, and frees what none of them uses.

**Gestures.** A sideways swipe and a long press belong to the page. A module that shows views of another app, such as a widget, must not let them take either: it opens edit mode itself with `LocalEditPage`, and gives those views only taps and scrolling up and down.

The layout is a serializable tree, layout → pages or tabs → module instances with their settings, saved in DataStore and exported as JSON. Modules never import each other; they share data only through `data.*` repositories (for example, the calendar module reads dated tasks from the tasks repository). Adding a feature means adding a module and registering it, never editing the home screen.

## KOReader integration (read-only)

- Folders: the user picks the KOReader folder and one or more books folders once, in the setup that every reading module shares (`FoldersSetup`). `data.folders` saves the choice and keeps only read access to them; removing a module changes nothing. It accepts only the internal storage, and as KOReader's folder only one with `settings.reader.lua` or `styletweaks`, which a new KOReader makes before it saves any settings. A path that KOReader wrote, also one that starts with `/sdcard`, becomes a document by its place inside a chosen folder, never by a similar name.
- Current book: `lastfile` in `koreader/settings.reader.lua`. `KoreaderBooksSource` joins it with the progress and the EPUB each time a screen starts to collect it, so on every return to Breu, and opens only the files whose size or date changed. Nothing is watched. KOReader saves the progress when it closes a book, every 15 minutes by default while reading, and after it leaves the screen (1.3 seconds after Home on an emulator). Breu has usually read by then, so right after Home the percentage can be the one from before that visit, until the next return to Breu. A file that is not an EPUB, or an EPUB that Breu cannot read, shows its file name without a cover. A moved or deleted book is `Missing`.
- Recent books: `koreader/history.lua`, in its order, which is the newest first. `KoreaderBooksSource` leaves out the current book, books that are gone or outside the chosen folders, and entries without a path, and goes on down the history until it has as many books as asked. It reads when the current book does and shares the same caches, so each book is opened once.
- Progress and status: the sidecar next to each book, `<name>.sdr/metadata.<ext>.lua` (`percent_finished`, `summary.status`). KOReader can also keep this metadata in a central `docsettings` or `hashdocsettings` folder. Those two are not supported: show the book without progress and one line telling the user to set the metadata location to the book folder. That applies when there is no file next to the book and `document_metadata_folder` is `dir` or `hash`; a file still next to the book counts, because KOReader removes it when it saves elsewhere.
- Title, author, cover: the EPUB’s own OPF and cover image, read by `data.books` from one private temporary copy of at most 256 MB. The first title and the first author count. A small cover is cached with them in private storage until the size or date of the file changes. A book that is damaged, too large or points outside itself is `Invalid`; one whose cover is missing, unsupported (SVG), damaged or too large only has no cover.
- Stats (phase 5): a private copy of `koreader/settings/statistics.sqlite3`, never the live file.
- Opening a book: `ACTION_VIEW` with the book’s SAF document URI, its MIME type and `FLAG_GRANT_READ_URI_PERMISSION`, targeted at package `org.koreader.launcher`. KOReader resolves the URI to the real path. If it cannot read that path it imports a copy, and progress then belongs to the copy, so tests must check that the original file and position open.
- Package id: keep it in one constant. The F-Droid build uses `org.koreader.launcher.fdroid` and is not supported yet.

InkNest (MIT license) already implements all of these readers and documents their edge cases in its `docs/en/koreader-integration.md`. Agents may port its parsers with the copyright notice kept; the fixtures and tests are written fresh for this repo.

## Constraints

- Network access only inside the news module’s data source; any other module touching the network fails CI.
- No account login.
- No background work outside the news refresh (WorkManager, user-set interval) and task reminder alarms.
- Each permission (calendar, notifications, exact alarms, KOReader folders) is requested only when the user adds the module that needs it.
- Installed apps are discovered through a `<queries>` element for launcher activities. Do not request `QUERY_ALL_PACKAGES`; Google Play restricts it.
- Task reminders use `SCHEDULE_EXACT_ALARM`, which is denied by default on Android 14 and later. Ask for it when the user adds the module, and show a clear state when it is refused.
- No writes to KOReader folders. Lua parsing runs sandboxed with size and instruction limits. A Lua file of at most 2 MB may only build and return one table of plain values: there are no libraries, and a file with other code, such as a call, loop, condition or function, is `Invalid` and never runs. Each instruction therefore runs at most once, up to 1,000,000.
- Every data source returns a typed result (`Ok`, `Missing`, `Invalid`) instead of throwing, so a failing module degrades alone.

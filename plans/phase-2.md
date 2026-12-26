Status: filed

# Phase 2: reading, clock and widgets

Covers F7 to F10, page management, and fixes from the phase 1 audit of main at 4779ce4. Issue #17 is merged. Every issue can be finished without the owner, the owner's phone or the owner's files. Groups A and B never depend on group C.

"Owner decisions" in an issue lists what the owner decided on 2026-12-26, or the safest option taken while the owner was away (marked "safest option").

## Group A: fixes for confirmed audit findings

### Issue: Make the UI tests reliable (#23)
Description: CI run 51883926054 on main failed in `AppModulesTest.searchWithoutAListShowsItsOwnResultsDark` with `CalledFromWrongThreadException`. The test builds `AppsSource` with its default background scope (`AppModulesTest.kt:110`), so the result reaches the screen from a background thread. Issue #17 did not cover this. Give UI tests sources that deliver on the main thread, in one shared helper that new modules can reuse, and use it in every UI test that reads a real source. Also fix two tests that claim more than they check: `AppsSourceTest.anUpdateMakesTheAppANewValue` and `AppIconSourceTest.readsTheIconAgainAfterAnUpdate` never perform an update, and no test covers an app being changed, enabled or disabled.
Specs: docs/VERIFICATION.md (CI gates), AGENTS.md (Testing rules)
Depends on: none
Acceptance criteria:
- [ ] The UI tests pass 20 times in a row on this computer, with no retry and no disabled test, and the PR shows the command and the result
- [ ] A test proves that the shared helper delivers results on the main thread
- [ ] Tests fail if Breu stops reacting to an app being updated, enabled or disabled, or keeps showing the old icon after an update

### Issue: Stop the autopilot when main is broken (#24)
Description: CI on main failed after PRs #18, #19 and #20 and nothing stopped the work, because `scripts/autopilot.sh` looks only at PR checks. Before it merges a PR, and once at the end of a run, the autopilot must know that CI passed on the latest commit of main. If that run failed, rerun its failed jobs once, and stop with a clear message only if it fails again. Also stop `ci.yml` from cancelling a main run when the next push arrives (`cancel-in-progress`); older runs of a PR may still be cancelled.
Specs: docs/VERIFICATION.md (CI gates)
Depends on: Make the UI tests reliable
Owner decisions:
- If CI fails on main, rerun it once and stop only if it fails again.
- Safest option: the next issue may be written while main is being checked, but no PR is merged until main is green.
Acceptance criteria:
- [ ] A script test with a fake `gh` shows: green main merges, a main that fails once and then passes merges, and a main that fails twice stops the run before the merge
- [ ] A main run still in progress is waited for, and a time limit stops the run with a clear message
- [ ] A new push to main no longer cancels the main run in progress

### Issue: Report app size growth without blocking (#25)
Description: The size step fails any PR that grows the optimized app more than 10% (`scripts/check-apk-size.sh`). Phase 2 adds libraries, and the owner decided that growth must not block a merge. Keep measuring, show both sizes and the change in the CI summary, and show a warning above 10%. A size that cannot be compared also shows a warning instead of being skipped in silence, as `ci.yml` does today when main has no optimized build. The optimized build itself must still succeed. Update the Size row of docs/VERIFICATION.md, `ApkSizeTest`, and the PR body rule in AGENTS.md: growth above 10% is explained in the PR body.
Specs: docs/VERIFICATION.md (CI gates, Size), AGENTS.md (Workflow)
Depends on: none
Owner decisions:
- App growth above 10% never blocks a merge. CI reports it and the PR body explains it.
Acceptance criteria:
- [ ] A test shows that growth above 10% gives a warning with both sizes and a successful exit, and that smaller growth gives no warning
- [ ] A missing APK of main gives a visible warning and does not fail CI
- [ ] docs/VERIFICATION.md and AGENTS.md say that growth is reported and explained, not blocked

### Issue: Protect the saved layout format (#26)
Description: Every layout test writes and reads with the same code, so renaming a saved field would reset the user's pages or settings with CI green. Commit a literal version 1 `layout.json` fixture (tabs, a page name, every phase 1 module, the ids the default layout already holds for later modules: `clock`, `current_book`, `calendar` and `tasks`, a style that is not the default) and check exactly what it decodes to. `Layout.version` is also written but never read (`Layout.kt:17-20`): an older build that opens a newer layout drops the fields it does not know on the next save. Keep a copy of a newer layout before the first save over it. Do this before any phase 2 issue adds saved fields. From now on, raise the version whenever a saved field is added, and write the current version on every save, except over a newer layout, which keeps its own number; update the comment in `Layout.kt`.
Specs: AGENTS.md (Module rules, layout changes), docs/ARCHITECTURE.md (Module contract)
Depends on: Make the UI tests reliable
Acceptance criteria:
- [ ] A test fails when a saved field, a module id or a setting key is renamed without a migration
- [ ] The version 1 fixture opens with the same pages, modules, navigation and styles
- [ ] A layout from a newer version is copied before the first save replaces it, and a test proves it

### Issue: Recover from an unreadable layout and never drop an edit (#27)
Description: When `layout.json` cannot be read, Breu silently replaces it with a single app list page (`LayoutStore.kt:26-29, 60`). There is no way in the app to get the Reading and Day pages back, and on that single page edit mode opens only from the narrow side margin. Fall back to the default layout instead and keep the copy of the damaged file. Also save edits in a scope that outlives the screen: today `MainActivity.change` uses the activity's scope (`MainActivity.kt:117-122`), so an edit made just before the activity is destroyed can be lost. Existing tests assert the old fallback; change them on purpose and say so in the PR.
Specs: docs/PRD.md (Default layout), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules)
Depends on: Protect the saved layout format
Owner decisions:
- Safest option: the line appears in edit mode and launcher settings until the user taps it, because AGENTS.md does not allow interface on the home screen outside a module.
Acceptance criteria:
- [ ] With a damaged layout file, Breu opens on the default pages, and edit mode and launcher settings show one line saying that the layout was reset (screenshots in dark and light)
- [ ] The damaged file is kept as a copy, and a second failure does not erase the first copy
- [ ] A test destroys the screen right after an edit and the edit is still saved

### Issue: Keep favorites safe (#28)
Description: Three confirmed problems in `FavoritesSource.kt`. A damaged file reads as empty and the next pin erases every old one, with no copy (lines 85-91). A pin that cannot be saved is only logged, so a long press seems to do nothing (lines 59-67). A pinned app that changes its launcher entry, for example through an alternative icon, disappears from favorites, because the match needs the exact activity name (lines 47-48). Keep a copy of a damaged file and say that favorites could not be read, show the existing "could not be saved" line, and when the exact entry is gone and the app has only one entry, use that one. The test `aCorruptFileCountsAsEmptyAndPinningWorksAgain` asserts part of the old behavior; change it on purpose and say so in the PR.
Specs: docs/PRD.md (F6), docs/ARCHITECTURE.md (Constraints, typed results)
Depends on: Make the UI tests reliable
Acceptance criteria:
- [ ] A damaged favorites file is copied and reported in one line, and pinning works again afterwards
- [ ] A pin that cannot be saved shows one line on screen
- [ ] A pinned app stays pinned, in the same place, after its launcher entry changes, appears only once, and one long press unpins it

### Issue: Back and Home on the launcher pages (#29)
Description: Nothing handles Back when a page is open (`NavigationHost.kt`; only settings and edit mode do), so Android decides, which may close and rebuild the Home screen. Back should go to the first page, and do nothing when already there. Home has a related gap: if the search module is on the first page, pressing Home keeps the old search text, because the text is cleared only when the page is left (`AppSearchModule.kt:61-68`, `HomeState.kt`). Record the behavior of Back in F3 of the PRD.
Specs: docs/PRD.md (F1, F3, F5 static transitions)
Depends on: Make the UI tests reliable
Owner decisions:
- Back goes to the first page and does nothing there.
Acceptance criteria:
- [ ] On the emulator, Back on page 2 or 3 opens page 1, and Back on page 1 changes nothing and shows no black flash
- [ ] Back still closes settings and each edit mode screen one step at a time
- [ ] With search on the first page, pressing Home clears the text and shows the full list and the favorites again

### Issue: Let the user choose the light theme (#30)
Description: F5 promises the light "paper" theme as an option with a battery note, in phase 1. The theme exists, but only tests and the debug preview can turn it on: `MainActivity.kt:57` always uses dark and the settings screen has no choice. Add the choice to launcher settings, save it, and make the window background and the system bar icons follow it. Adding it to the layout needs a backward compatible field and raises the layout version. Android draws the first frame of a cold start before Breu runs, so on Android 12 and later use `SplashScreen.setSplashScreenTheme` to make the next cold start follow the choice; older versions may still start black.
Specs: docs/PRD.md (F5, Non-functional requirements), AGENTS.md (Battery rules)
Depends on: Protect the saved layout format
Acceptance criteria:
- [ ] Launcher settings offer dark and light, dark is the default, and light shows the battery note
- [ ] The choice survives a restart, and an existing layout keeps every page and module
- [ ] After light is chosen, opening Breu again shows no black flash, and the status bar icons are readable (emulator screenshots)

### Issue: Make editing and page dots easier to use (#31)
Description: The dots of the other pages are too faint (about 2.0:1 in dark and 1.6:1 in light, against the 3:1 guideline for graphics) and their touch strip is 40dp high instead of 48dp (`NavigationBars.kt:57-62`, `Grayscale.kt:27, 40`). Modules can be reordered only by dragging, except with a screen reader (`PageEditor.kt:149-172`), so add visible up and down buttons. The "could not be saved" line is not announced by screen readers and can be below the visible part of the screen. No screenshot covers large text or Portuguese screens, so clipped text would go unnoticed; record some and fix what they reveal.
Specs: docs/PRD.md (F3, F4), AGENTS.md (UI rules)
Depends on: Make the UI tests reliable
Acceptance criteria:
- [ ] Inactive dots reach 3:1 contrast in both themes, the current page still stands out, and the strip is at least 48dp high
- [ ] A module can be moved up and down without dragging
- [ ] A failed save is announced by screen readers and is visible without scrolling
- [ ] Screenshots of a page, edit mode and settings in Portuguese with 200% text show no cut or overlapping text

### Issue: Add a grayscale option for app dots (#32)
Description: The PRD requires a grayscale option for every kind of color content, app dots included. `ColorPolicy` supports it, but no setting reaches it: `AppList.kt:197-201` always uses the default policy. Add "Text with a gray dot" as a fifth app style, and update F6 in the PRD, which says four.
Specs: docs/PRD.md (F6, Non-functional requirements), AGENTS.md (UI rules)
Depends on: Protect the saved layout format
Owner decisions:
- Gray dots are a fifth app list style.
Acceptance criteria:
- [ ] The style setting of the app list and of favorites offers colored and gray dots, in Portuguese and English
- [ ] Screenshots of gray dots in dark and light contain no color
- [ ] A layout saved with an existing style still shows that style

### Issue: Enforce the module, network and background rules (#33)
Description: The architecture test catches less than the docs promise. A module could open files, use `ContentResolver` or `PackageManager`, or start activities directly. `URI(...).toURL()`, `DownloadManager` and socket channels escape the network rule (`ArchitectureRule.kt:38-42`), and the background rule misses job schedulers, services, timers and keep-screen-on (`ArchitectureRule.kt:43`). No code breaks these rules today; phase 2 brings the first modules that could. Add each missing case with a failing fixture. Also add a rule against writing, renaming or deleting in `data.koreader`, the package that will read KOReader folders. Code that saves Breu's own data (folder choice, cache, temporary copies) lives in another data package, so this rule needs no exception. Add a test that the app does not request the INTERNET permission until the news module exists.
Specs: AGENTS.md (Module rules, Architecture rules, Battery rules), docs/VERIFICATION.md (CI gates, Architecture)
Depends on: Make the UI tests reliable
Acceptance criteria:
- [ ] One fixture per missed case makes the architecture test fail, and the current app passes
- [ ] A fixture in `data.koreader` that writes, renames or deletes makes the test fail
- [ ] A test fails if the app requests the INTERNET permission

### Issue: Catch hard-coded text in Compose (#34)
Description: docs/VERIFICATION.md says that CI fails on a hard-coded string, but Android Lint checks only XML layouts and Breu has none, so `Text("Current book")` would pass and show English to a Portuguese user. Add a check to `./gradlew check` for literal text shown on screen or read by screen readers in Compose code. Allow text that is not language, such as test tags and setting keys. Prefer a rule in the existing architecture test over a new dependency.
Specs: docs/VERIFICATION.md (CI gates, Lint), AGENTS.md (UI rules)
Depends on: Make the UI tests reliable
Acceptance criteria:
- [ ] Fixtures with literal text in `Text`, in a content description and in an accessibility action label each make the check fail
- [ ] The current app passes, without exceptions for whole files


## Group B: phase 2 work without KOReader files

### Issue: Create and rename pages (#35)
Description: Edit mode changes the modules of a page, but the pages are fixed. Add a "Pages" screen, opened from edit mode, that lists the pages, creates one at the end and renames any of them. An empty name goes back to the automatic label. New pages have an id that no other page uses. Add page management (create, delete, rename, reorder, move modules) to docs/PRD.md as a new phase 2 feature with the next free id, and to the edit mode row of docs/ARCHITECTURE.md; this issue ships its first part.
Specs: docs/PRD.md (F2, F3, F4), docs/ARCHITECTURE.md (Packages, `core.edit`)
Depends on: Protect the saved layout format, Recover from an unreadable layout and never drop an edit, Make editing and page dots easier to use
Owner decisions:
- Users can create, delete, rename and reorder pages and move modules between pages.
- Safest option: a new page starts empty, and names are cut on screen instead of being limited when typed.
Acceptance criteria:
- [ ] A page can be created and named, appears in both navigation styles, and is still there after a restart
- [ ] Renaming the Reading page keeps its modules, and clearing the name brings back the translated label
- [ ] Screenshots of the Pages screen in dark and light, with a long name and with eight pages in both navigation styles
- [ ] docs/PRD.md describes the whole feature in one row

### Issue: Delete and reorder pages (#36)
Description: Complete the Pages screen with delete and reorder. Reorder with visible up and down buttons, reusing the ones from edit mode; the first page is the one Home opens. Deleting a page that has modules asks for confirmation and says how many modules go with it. The last page, and a page that holds the only app list or search, cannot be deleted; one line says why.
Specs: docs/PRD.md (page management, F2, Non-functional requirements), docs/ARCHITECTURE.md (Module contract)
Depends on: Create and rename pages
Owner decisions:
- Safest option: deleting always asks when the page has modules, because it cannot be undone.
- Safest option: modules that this version does not know also count, and the question says that they come in a later version.
Acceptance criteria:
- [ ] Pages can be moved up and down and deleted, and the result is the same after a restart
- [ ] Deleting a page with modules asks first, and cancelling changes nothing (screenshots in dark and light)
- [ ] The last page and the only page that reaches the apps cannot be deleted, and the screen says why
- [ ] Deleting the page that was open leads to the first page without a crash

### Issue: Move a module to another page (#37)
Description: Let the user move a module to another page from its settings screen in edit mode. The module goes to the end of the chosen page and keeps its identity and settings, so nothing has to be set up again. The option is hidden when there is only one page.
Specs: docs/PRD.md (page management, F2, F4), docs/ARCHITECTURE.md (Module contract)
Depends on: Create and rename pages
Acceptance criteria:
- [ ] A module moves to the chosen page with the same id and settings, and stays there after a restart
- [ ] The only app list or search can be moved, since the apps stay reachable
- [ ] Modules that this version does not know keep their place on both pages
- [ ] Screenshots of the page choice in dark and light

### Issue: Clock and date module (#38)
Description: Show the time and the date in the reading font, in the phone's language and 12 or 24 hour format, with one setting to hide the date. The module id must be `clock`: the default layout already holds it, so the module appears on the Reading page of existing installs. Update the display from the system's minute broadcast only while the page is on screen; no timer and no alarm. Several tests in `MainActivityTest` find the first page by its "Nothing here yet" text. Point them at a page that is still empty, without removing any check.
Specs: docs/PRD.md (F9, Default layout), docs/ARCHITECTURE.md (Packages), AGENTS.md (Battery rules)
Depends on: Make the UI tests reliable, Protect the saved layout format, Enforce the module, network and background rules, Catch hard-coded text in Compose
Owner decisions:
- Safest option: a tap on the clock does nothing, because F9 does not ask for it.
Acceptance criteria:
- [ ] Screenshots in dark and light, in Portuguese and English, with and without the date, in 12 and 24 hour format
- [ ] Tests show the clock changing on the minute, and right at once after a time zone, time or language change
- [ ] A test proves that nothing listens or ticks after the page leaves the screen
- [ ] The version 1 layout fixture with a `clock` module shows the clock without editing anything

### Issue: Let a module run its own setup (#39)
Description: Today a module only receives its settings and can ask only for Android permissions, right after being added (`BreuModule.kt`, `EditScreen.kt:58-62`). A widget and a KOReader folder need more: open a system screen, save its answer, and clean up when the instance is removed. Modules from the default layout are never "added", so they also need a way to start setup from the page. Extend the module contract with these three things and describe it in docs/ARCHITECTURE.md. Setup can have several steps, in Breu's own screens and in system screens, and can be started again from the module's settings. Its answer is saved either in the instance's settings or in a data source that several modules share. Android opens a widget's configuration through `AppWidgetHost.startAppWidgetConfigureActivityForResult`, which needs the activity, so the contract must not assume that every step is a plain intent. Modules still do not touch `platform`, start activities or save the layout themselves. Cleanup runs after the removal is saved, for a removed module and for each module of a deleted page, and not when a module moves to another page.
Specs: docs/ARCHITECTURE.md (Module contract, Constraints), AGENTS.md (Module rules)
Depends on: Protect the saved layout format, Recover from an unreadable layout and never drop an edit, Enforce the module, network and background rules, Delete and reorder pages, Move a module to another page
Acceptance criteria:
- [ ] A test module that needs setup shows one quiet line, and tapping it starts its setup (screenshots in dark and light)
- [ ] An instance's answer survives a restart and belongs only to that instance; a shared answer is kept when one of its modules is removed; cancelling changes nothing
- [ ] Removing the module or deleting its page runs its cleanup once; moving it to another page runs none, and other instances are not affected
- [ ] The version 1 layout fixture still opens unchanged

### Issue: Widget slot module (#40)
Description: A module that hosts one real Android widget. Setup lists the installed widgets, asks Android's permission to show the chosen one, and opens the widget's own configuration screen when it has one. The slot listens for widget updates only while Breu is on screen, and frees the widget when the module is removed or setup is cancelled. Keep the Android widget classes behind a data source, as the architecture rules require, and correct the `modules.widget` row of docs/ARCHITECTURE.md. This issue always shows the widget in grayscale, in one fixed height; the options come next. The docs do not name widgets among the content that may show color, so update the color rule in docs/PRD.md and AGENTS.md: grayscale by default, with a color option.
Specs: docs/PRD.md (F10, Non-functional requirements), docs/ARCHITECTURE.md (Packages), AGENTS.md (UI rules, Battery rules)
Depends on: Let a module run its own setup, Catch hard-coded text in Compose
Owner decisions:
- Widgets start in grayscale, with a color option.
Acceptance criteria:
- [ ] On the emulator, a widget can be chosen, shown in grayscale and tapped, and it is still there after a restart
- [ ] Two slots show two different widgets, and removing one leaves the other working
- [ ] Refusing the permission or cancelling shows the quiet setup line again and leaves no unused widget behind
- [ ] A test proves that the slot stops listening when Breu leaves the screen

### Issue: Widget slot size and color (#41)
Description: Add two settings to the widget slot: height (small, medium, large) and color. Tell the widget its real size, so that it picks the right version of itself. Color is off by default and carries the battery note. The settings also say that live widgets can use more battery, as the PRD asks.
Specs: docs/PRD.md (F10, Non-functional requirements), AGENTS.md (UI rules, Battery rules)
Depends on: Widget slot module
Owner decisions:
- Widgets start in grayscale, with a color option.
Acceptance criteria:
- [ ] Emulator screenshots of the three heights show a complete widget, with no other module covered
- [ ] Grayscale is the default, and the color option shows the widget's own colors and the battery note (screenshots in dark and light)
- [ ] Both settings survive a restart and belong only to that slot

### Issue: Missing widgets and gestures over a widget (#42)
Description: When the widget's app was uninstalled or disabled, show one quiet line that offers to choose another widget, and free the old one when it is replaced. The user can also replace a working widget from the module's settings. Swiping between pages and long-pressing to edit must still work with a widget on the page. A widget that scrolls up and down keeps its own scrolling.
Specs: docs/PRD.md (F3, F4, F10), AGENTS.md (Module rules)
Depends on: Widget slot module
Owner decisions:
- Safest option: sideways swipes and long presses belong to Breu, so a widget that needs them loses them.
Acceptance criteria:
- [ ] On the emulator, uninstalling a widget's app shows one line and does not affect the rest of the page
- [ ] Replacing a widget keeps the slot's place and settings and frees the old widget
- [ ] On the emulator, swiping sideways over a widget changes page, and a long press on it opens edit mode

### Issue: Read title, author and cover from an EPUB (#43)
Description: A data source that reads the title, first author and cover image from an EPUB, for the current and recent books. Books are treated as untrusted files: limit sizes, and refuse external references and paths that leave the archive. Read each book once and cache the result, including a small cover, until the file changes. Keep the cache and any temporary copy in Breu's private storage, in a package outside `data.koreader`. InkNest (`2techy/inknest`, MIT) documents limits and edge cases, and its parser may be ported with its copyright notice. Use only generated or public-domain EPUBs as fixtures.
Specs: docs/ARCHITECTURE.md (KOReader integration, title, author, cover), docs/VERIFICATION.md (Fixtures)
Depends on: Enforce the module, network and background rules
Acceptance criteria:
- [ ] Tests cover EPUB 2 and 3, accents, several authors, no author, no cover and an unsupported cover format
- [ ] A damaged, oversized or malicious file returns Invalid or Missing and never crashes
- [ ] A test proves that a second read uses the cache, and that a changed file is read again

### Issue: Read Lua data in a sandbox (#44)
Description: Read a file that returns a Lua table, the format KOReader uses for its settings, history and book progress, with LuaJ. No standard libraries, a file size limit and an instruction limit; only plain values leave the reader. The fixtures here are small files written by hand. The files made by KOReader come in group C, so this issue makes no claim about their exact content. Adds LuaJ, already listed in the stack. No screen uses the reader yet, so the size and the check of the optimized build come with the current book module.
Specs: docs/ARCHITECTURE.md (KOReader integration, Constraints), AGENTS.md (Architecture rules)
Depends on: Report app size growth without blocking, Enforce the module, network and background rules
Acceptance criteria:
- [ ] Tests read nested tables, lists in order, decimals, accents and escaped text
- [ ] An endless loop, a huge file, broken Lua and an attempt to open a file or run a command all return Invalid, and none takes more than a few seconds


## Group C: KOReader, on the emulator

Each issue here uses an emulator and test books only. Never use a physical phone or the owner's files. What must still be seen on the S25 is in "Morning checks".

### Issue: Open a book in KOReader (#45)
Description: Prove the riskiest assumption of the phase before building on it. Add the code that opens a book in KOReader (package `org.koreader.launcher` in one constant, read-only access to the file) and a debug-only screen, like the theme preview, where a person picks a folder and taps an EPUB. Nothing is added to the home screen. Add a small script that prepares the emulator: it downloads KOReader, checks the download against the SHA-256 that GitHub publishes, installs it, gives it file access, and copies generated or public-domain EPUBs to a folder named Books. Do not commit the APK. The installed emulator image (Android 37) runs only 64-bit apps, so use the arm64 release; the x86 release is 32-bit and cannot be installed. KOReader's log says what it did with a book: "Guessed path" means the original file, and "imported to" means a copy. If it makes a copy, look for the cause in its public source, `UriExtensions.kt`, and fix it on Breu's side.
Specs: docs/ARCHITECTURE.md (KOReader integration, Opening a book), docs/PRD.md (F7)
Depends on: Enforce the module, network and background rules
Owner decisions:
- KOReader comes from its official GitHub releases, which the owner approved downloading. If it does not run on the emulator, the files are built from its public source code and the PR says so.
- Safest option: if KOReader still makes a copy after the fix is tried, record it in the PR and go on, because the S25 check in the morning decides.
Acceptance criteria:
- [ ] A test checks the exact request sent to KOReader: package, action, file type, file address and read-only access
- [ ] On the emulator, a partly read book with spaces and accents in its name opens again at the same position; if KOReader does not run there, the PR shows the attempt and compares the request with KOReader's public source
- [ ] The PR says, with the log, whether KOReader opened the original or a copy; if KOReader does not run there, the PR says that this is still unknown
- [ ] Without KOReader installed, the screen shows one line and does not crash

### Issue: Add KOReader files as fixtures (#46)
Description: Make the `koreader/` test folder of docs/VERIFICATION.md with KOReader on the emulator and generated or public-domain EPUBs: `settings.reader.lua`, `history.lua`, and the progress files of books at about 0%, 47% and 100%, plus one marked as finished. Add by hand the missing progress file, the damaged Lua file and the EPUB without a cover. Remove device ids, keys and any account field before committing. Update the Fixtures section of docs/VERIFICATION.md: these files come from an emulator or from KOReader's source, and never from the owner's phone. Add a short README to the folder that says how each file was made and with which KOReader version.
Specs: docs/VERIFICATION.md (Fixtures), docs/ARCHITECTURE.md (KOReader integration)
Depends on: Open a book in KOReader
Owner decisions:
- KOReader comes from its official GitHub releases, which the owner approved downloading. If it does not run on the emulator, the files are built from its public source code and the PR says so.
Acceptance criteria:
- [ ] The folder holds every KOReader case listed in docs/VERIFICATION.md, and the README tells which files KOReader wrote and which were built from its source
- [ ] A test fails if a file in the folder has an account, password, key or device id field
- [ ] docs/VERIFICATION.md no longer asks the owner for real KOReader files

### Issue: Choose the KOReader and books folders (#47)
Description: Let the user pick the KOReader folder and one or more books folders with Android's folder picker, once for all reading modules. Keep read-only access across restarts, and save the choice in a package outside `data.koreader`. Turn a path that KOReader wrote into a file inside those folders, without guessing by name. Removing one reading module keeps the folders. Only the phone's internal storage is supported, including its `/sdcard` name. Say in one line what is wrong when the wrong folder is picked, a folder is gone or access was removed. The choice uses the module setup step. Until the current book module exists, reach it from the debug-only screen.
Specs: docs/ARCHITECTURE.md (KOReader integration, Module contract, Constraints), docs/PRD.md (Non-functional requirements)
Depends on: Let a module run its own setup, Open a book in KOReader, Add KOReader files as fixtures
Owner decisions:
- Books are EPUB files in a folder named Books.
Acceptance criteria:
- [ ] On the emulator, a `koreader` folder and a `Books` folder can be picked once and still work after restarting it
- [ ] Picking a folder that is not KOReader's explains it in one line (screenshots in dark and light)
- [ ] Tests cover accents, spaces, a similar folder name, a path outside the chosen folders and removed access
- [ ] A test proves that Breu keeps only read access

### Issue: Read the current book and its progress (#48)
Description: A data source that joins the last opened file from `settings.reader.lua` with the percentage and status in the `.sdr` folder next to the book, and with the EPUB's title, author and cover. A book that is not an EPUB shows its file name without a cover. When the book has no `.sdr` folder and KOReader is set to keep progress in a central folder, return the book without progress and with that reason. Read again when Breu comes back on screen, and only files that changed; never watch or poll.
Specs: docs/ARCHITECTURE.md (KOReader integration), AGENTS.md (Architecture rules, Battery rules)
Depends on: Read title, author and cover from an EPUB, Read Lua data in a sandbox, Add KOReader files as fixtures, Choose the KOReader and books folders
Owner decisions:
- Progress is assumed to be saved next to each book.
Acceptance criteria:
- [ ] Tests on the fixtures give about 0%, 47%, 100% and finished, and handle a missing or damaged progress file
- [ ] A central progress folder gives the book without progress and its own reason
- [ ] A moved or deleted book is Missing, and never another book with a similar name
- [ ] A test proves that returning to Breu with nothing changed parses no file again

### Issue: Current book module (#49)
Description: Show the cover, title, author and progress of the current book on the Reading page; a tap opens it in KOReader. The module id must be `current_book`, which the default layout already holds. One setting shows the cover in color, the default, or grayscale. Each problem has one quiet line: folders not chosen, which starts their setup, KOReader missing, no book opened yet, unreadable data, progress kept in a central folder. This is the first screen that uses LuaJ, so check the optimized build on the emulator, because code shrinking can break it.
Specs: docs/PRD.md (F7, Default layout, Non-functional requirements), docs/ARCHITECTURE.md (KOReader integration)
Depends on: Clock and date module, Open a book in KOReader, Read the current book and its progress, Catch hard-coded text in Compose
Owner decisions:
- KOReader comes from its official GitHub releases, which the owner approved downloading. If it does not run on the emulator, the files are built from its public source code and the PR says so.
Acceptance criteria:
- [ ] Screenshots in dark and light with color cover, grayscale cover, no cover, long title, and each problem line
- [ ] On the emulator, the optimized build shows the clock and the right book from KOReader files or the fixtures, and a tap sends that book to KOReader; if KOReader does not run there, a test of the request sent is enough
- [ ] The PR says when KOReader saves progress, from the emulator or from its source, and so how fresh the percentage is after pressing Home in the middle of a book
- [ ] Without KOReader, the module shows its line and the Apps page still works

### Issue: Recent books module (#50)
Description: List the last books from KOReader's `history.lua`, newest first, with cover, title, author and progress; a tap opens one. The number of books is a setting. The current book is left out, since it has its own module, and so are books that were deleted. One setting shows the covers in color or grayscale. The module is off by default and is added from edit mode. Read and cache each book once, as for the current book.
Specs: docs/PRD.md (F8, Default layout), docs/ARCHITECTURE.md (KOReader integration)
Depends on: Read the current book and its progress, Current book module
Owner decisions:
- The choices are 3, 5 or 10 books, 5 by default, without the current book.
Acceptance criteria:
- [ ] Screenshots in dark and light with 3, 5 and 10 books, grayscale covers, no history and unreadable history
- [ ] Tests on the fixtures give KOReader's order without the current book, and cover fewer books than asked for, deleted books and a damaged entry
- [ ] On the emulator, tapping a book sends that book to KOReader; if KOReader does not run there, a test of the request sent is enough
- [ ] A test proves that scrolling and returning to the page decode no cover again


## Morning checks

For the owner, on the S25, after the merges. None of these blocks an issue. Install with `./gradlew installOptimized`.

- [ ] The existing pages, favorites and settings are still there after the update.
- [ ] Back on page 2 or 3 goes to page 1, and does nothing on page 1, with no black flash.
- [ ] The light theme is readable, including the status bar icons.
- [ ] A Samsung widget can be added, shows in grayscale, and swiping over it still changes page.
- [ ] The KOReader folder and the Books folder can be picked, and still work after restarting the phone.
- [ ] A half-read book opens in KOReader at the same position, with KOReader closed and with another book open in it.
- [ ] No copy of that book appears in a KOReader folder named `imported`. If one does, stop using the module and report it, because progress would belong to the copy.
- [ ] The progress matches KOReader after closing a book. If the module says that progress is kept in a central folder, change the metadata location in KOReader to the book folder.
- [ ] The recent books follow KOReader's history, without the current book, and 10 covers scroll smoothly.
- [ ] Battery check of docs/VERIFICATION.md: 24 hours as the only launcher.

## Ambiguities

Decided by the owner on 2026-12-26:

- Growth above 10% is reported, not blocked. docs/VERIFICATION.md still says otherwise until its issue is done.
- Widgets start in grayscale with a color option. Gray dots are a fifth style. Back goes to the first page. Recent books are 3, 5 or 10, without the current book.
- Page management is part of phase 2, although the PRD does not have it yet.
- Apps in a work profile, Secure Folder or Dual Messenger are out of scope.
- The owner's KOReader comes from its GitHub releases, so the package is `org.koreader.launcher`. Progress next to each book is an assumption, checked in the morning.
- Test files come from an emulator or from KOReader's source, although docs/VERIFICATION.md still asks the owner for them.

Unclear in the docs, resolved here with the safest option:

- docs/ARCHITECTURE.md puts `AppWidgetHost` in `modules.widget`, but modules may not touch Android services directly. The plan keeps it behind a data source.
- docs/ARCHITECTURE.md names only permissions as what a module can ask for. The setup issue extends the contract and that section.
- F9 does not say what a tap on the clock does. The plan does nothing.
- F10 says "any real Android widget". Some widgets may refuse other launchers; those show the quiet line.
- The Day page stays empty until phase 3, as the default layout already implies.

Audit notes left out of group A:

- Not confirmed, needs a device: "Set as Home app" may do nothing after the user refuses it twice (`MainActivity.kt:42`); a screen reader may read the hint instead of the typed search text (`AppSearchModule.kt:91`); the Apps page may jump when favorites load after the app list (`AppList.kt:59-62`, `FavoritesModule.kt:32-35`).
- Confirmed, accepted for now: a PR can edit the gates that judge it and re-record screenshots that the Gemini review cannot see, so the owner's screenshot check stays necessary. No gate starts the optimized build; the current book issue checks it by hand. `ModuleSettingsTest.schemaTellsWhichSettingsCostBattery` proves nothing, but screenshots cover the same behavior.

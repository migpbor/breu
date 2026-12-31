Status: filed
Pre-approved by the owner on 2026-12-26: may be filed after a check against the final code, if no owner decision changes.

# Phase 4: focus, first run, presets and personalization

Covers F15 to F18 and F21. Written ahead of time and checked on 2026-12-31 against main at ffbe666, with phase 2, plans/themes.md and phase 3 merged, except the news (#223 to #228). It uses from phase 3 the screen that a module can open (`ModuleScreen`) and the export and import file.

No issue waits for the owner or the owner's phone. Every issue uses the emulator only. What needs the S25 is in "Phone checks". "Owner decisions" in an issue lists what the owner accepted on 2026-12-26; the main ones are together under "Owner decisions" at the end.

**Where to cut.** The issues are in order of use, so the plan can be cut from the end, after any group. Phase 3 was not cut before its news: export, import and the screen of a module are on main. An issue that needs a news issue that is still open names it in "Depends on".

**Saved data.** Any issue that saves something new also adds it to the export file, as a section of its own in `ExportSource` and `ImportSource`, with a new `ExportSource.VERSION` and a fixture of it. Any new field in the layout raises `Layout.CURRENT_VERSION` (15 on 2026-12-31), with a fixture and a migration test, and the version of the export file too.

### Issue: Audit the app after phase 3 (#249)
Description: Do again the audit of the issue "docs: audit the app before phase 3" (#134), with the same limits, for what was merged since then. Leave out its part about adding issues to this plan.
Specs: AGENTS.md, docs/PRD.md, docs/ARCHITECTURE.md, docs/VERIFICATION.md
Depends on: #223, #224, #225, #226, #227, #228
Acceptance criteria:
- [ ] The docs describe the app on main, and the PR body lists what was corrected
- [ ] Each mistake that happened more than once has a test or a rule, and a row in docs/agent-log.md
- [ ] At most three urgent issues were created, and the rest is under "Follow-ups"

### Issue: Read KOReader files without LuaJ (#250)
Description: KOReader saves its settings, history and book metadata as Lua tables of plain data, and `LuaReader.kt` runs a whole Lua interpreter to read them. First check that LuaJ is still not maintained and what it adds to the size of the optimized app, and write both in the PR. Then replace it with a small reader that accepts only data (tables, strings, numbers, booleans, nil and comments) and never runs anything. Keep the interface of the reader (`readLua`, which gives `LuaData`) and its limits of size (2 MB) and depth (200 tables). Remove the dependency and its license file (`luaj-MIT.txt`), and correct AGENTS.md and docs/ARCHITECTURE.md.
Specs: docs/ARCHITECTURE.md (KOReader integration, Constraints), AGENTS.md (Architecture rules, Testing rules)
Depends on: none
Acceptance criteria:
- [ ] Before LuaJ is removed, both readers give the same result for every valid fixture, and the PR body shows it
- [ ] Every existing test of the reader passes, with changes only where it tests LuaJ itself
- [ ] Tests cover escapes, long strings, accents, emoji, negative and decimal numbers, nested tables, a cut file, and code instead of data, which gives Invalid
- [ ] On the emulator, the optimized build shows the current book, its progress and the recent books

## Group A: focus

### Issue: Choose the focus apps (#251)
Description: Add a "Focus" screen to the launcher settings and the data source behind it, `data.focus`, which the modules can read. The user marks two groups of apps with `AppPicker`, the one screen that chooses apps, which already has the search: essential apps, which stay visible in focus mode, and apps that open after a pause. An app can be in only one of the groups. KOReader, the phone app, the messages app and Android's settings start as essential, found by asking Android and not by fixed names, and the phone app and Android's settings cannot be removed. An app that was uninstalled keeps its mark in case it comes back, but is not shown. This issue only saves the choice; the next ones use it.
Specs: docs/PRD.md (F17), docs/ARCHITECTURE.md (Packages, Module contract), AGENTS.md (Module rules, UI rules)
Depends on: none
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English and with large text, show both groups, the search and an app that cannot be removed
- [ ] On the emulator, both groups are the same after a restart
- [ ] Tests cover a phone without KOReader, a damaged file, which is copied and reported in one line, and a save that fails
- [ ] Export and import keep both groups

### Issue: Focus mode (#252)
Description: Let the user turn focus mode on and off by hand. While it is on, the app list, the search with its suggestions, the letters (`AlphabetIndex`) and the favorites with their folders show only the essential apps, with one quiet line that says that focus is on and lets the user leave. The shortcut button does not open an app that focus hides. The news module hides itself (`ModuleSummary.Hidden` when it is closed) and downloads nothing, in the background either. The reading modules, clock, calendar, tasks, notes and widgets stay. The switch is in the "Focus" screen and in a small optional module, `focus`, for any page. Leaving always works, also when nothing else can be read, but waits ten seconds before the button can be used, with no countdown on screen. Focus survives a restart. Nothing about the layout changes.
Specs: docs/PRD.md (F17, Non-functional requirements), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules, Battery rules)
Depends on: Choose the focus apps, #226, #228
Owner decisions:
- Focus hides apps, and news too, but never the reading modules, calendar, tasks or widgets.
Acceptance criteria:
- [ ] Screenshots in dark and paper show a page with the app list and the favorites in focus, the letters, a search for an app that focus hides, the `focus` module on and off, and its closed summary
- [ ] On the emulator, focus can be turned on and left, before and after a restart, and the phone app can always be opened
- [ ] Tests prove that a hidden app cannot be opened from the list, the search, the letters, the favorites, a folder or the shortcut button, and that favorites are the same after leaving
- [ ] A test proves that a page with only news leaves no frame or gap in focus, and that the layout did not change

### Issue: Focus schedule (#253)
Description: Turn focus on by itself at chosen times: days of the week, a start and an end, which can be after midnight, and more than one schedule. The rules allow no background work here, and none is needed, because focus matters only while Breu is on screen: work out whether it is on when Breu appears, and again on the minute broadcast that the clock uses (`ClockSource`) while the page is visible. Leaving a scheduled focus lasts until that period ends, and turning focus on by hand lasts until the user leaves it.
Specs: docs/PRD.md (F17, Non-functional requirements), docs/ARCHITECTURE.md (Constraints), AGENTS.md (Battery rules)
Depends on: Focus mode
Acceptance criteria:
- [ ] Tests cover a period past midnight, two that overlap, a changed time zone, a day when the clock changes, and leaving in the middle
- [ ] A test proves that no alarm, job or listener exists while Breu is not on screen
- [ ] On the emulator, focus begins while a page with apps is open, and has already begun when Breu is opened later
- [ ] Screenshots in dark and paper, in 12 and 24 hour format, show the list of schedules and one being edited

### Issue: Pause before opening apps (#254)
Description: When the user opens a marked app from the list, the search, the letters, the favorites, a folder or the shortcut button, or one of its shortcuts from the menu of the app, show a quiet screen with the name of the app and two choices: go back, which is ready at once, and open, which becomes ready after 5, 10 or 20 seconds, 10 by default. All of these already go through `AppsSource.open` and `openShortcut`. There is no countdown and nothing moves during the wait: the button changes once. The screen itself comes in as every other one does (Motion in docs/PRD.md). Leaving the screen, with Back, Home or the screen off, cancels, so that the wait starts again. The current book is never paused. The "Focus" screen says that the pause works only for apps opened from Breu, not from a notification or from the recent apps.
Specs: docs/PRD.md (F17), docs/ARCHITECTURE.md (Module contract), AGENTS.md (UI rules, Battery rules)
Depends on: Choose the focus apps
Owner decisions:
- Only apps opened from Breu are paused. Any other way needs access to everything on the screen, which the user should not have to give.
Acceptance criteria:
- [ ] Screenshots in dark and paper show the pause before and after the button is ready, with a long name and large text
- [ ] On the emulator, a marked app opens only after the wait, from each of these places, and an app that is not marked opens at once
- [ ] Tests prove that Back, Home and turning the screen off cancel, and that nothing runs after that
- [ ] Screen readers say that the user has to wait and when the app can be opened

## Group B: first run

### Issue: First-run setup: theme and navigation (#255)
Description: On a new install, open a short setup before the first page: one screen for the theme (Fresta, Reticula or Persiana), with dark or paper, and one for pages or tabs, each with a live preview made of sample content and the real parts of the theme. Reuse the previews of the theme picker (`BreuThemePreview`). What the default layout already has is preselected, so going through without choosing anything changes nothing. "Skip" is on every screen and keeps what was chosen so far. It appears only when Breu has never saved a layout: never after an update, after a layout was reset or after an import. `LayoutStore` saves the first layout as soon as it is shown, and an install from before layout version 6 may have no file, which `InstallHistory` recognizes. So decide before that first save, and keep how far the setup went in a file of its own. If Android closes Breu in the middle, it goes on where it stopped. No permission is asked here.
Specs: docs/PRD.md (F21, F3, F5, F23, Default layout), docs/ARCHITECTURE.md (Packages, Themes), AGENTS.md (UI rules, Module rules)
Depends on: none
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English and with large text, show both screens
- [ ] On the emulator, a new install shows the setup once, and skipping it at once gives the default layout
- [ ] On the emulator, updating over an existing install shows no setup and changes nothing
- [ ] Tests cover a restart in the middle, a damaged layout and a save that fails

### Issue: First-run setup: apps and color (#256)
Description: Add two more screens to the first-run setup: the style of the app list, out of the five that exist, and color or grayscale for all that can show color (`colorOf`): covers, icons, markers, events and tasks. The previews use drawn sample apps and a sample cover, never the user's own. The answers go to the settings of the modules of the default layout, and can be changed there later: the style to both favorites modules, which the search and the letters follow because that layout has no app list, and the color to every module that has one, as "Show in color" in Appearance does (`Layout.coloring`). Choosing grayscale moves a colored app style to its gray version, so that the two answers never disagree. The last screen opens the first page and tells in one line that a long press edits it.
Specs: docs/PRD.md (F21, F6, F7, F11, F12, F24, Non-functional requirements), docs/ARCHITECTURE.md (Module contract), AGENTS.md (UI rules)
Depends on: First-run setup: theme and navigation
Acceptance criteria:
- [ ] Screenshots in dark and paper show each style and both color choices, and the grayscale ones contain no color
- [ ] On the emulator, each answer is visible on the pages after the setup and in the settings of its module
- [ ] Tests prove that every pair of answers gives a layout that agrees with both, and that skipping keeps the defaults

## Group C: presets

### Issue: Layout presets (#257)
Description: Offer ready-made layouts, from "Restore" in the launcher settings, each with a small drawing of its pages and the names of its modules. Minimal: clock and current book, and a second page with the app list; the search is a swipe up on any page and no longer a module (#97). Reader: Minimal plus recent books and favorites. Everything: Reader plus a page with calendar, tasks and notes, and a page with news. A page is one screen of 30 rows, which has no room for calendar, tasks and notes one below the other, so the calendar and the tasks share one place as a stack, as in the default layout, with the notes below. Default: the pages of a new install (`DefaultLayout`). A preset replaces the pages, so it asks first and says how many modules will go, and the question offers the export. A module that is in both keeps its place in the new pages and its settings, so a widget or a style is not lost without need. The theme, the navigation, the tasks and the notes never change, not even with Default, which differs in that from "Restore default pages". The replaced pages are kept in `Layout.previous`, as that one does, so "Bring back previous pages" returns them, and the cleanup of removed modules runs when they can no longer come back.
Specs: docs/PRD.md (F18, Default layout), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules)
Depends on: #226
Owner decisions:
- "Default" is offered next to the three presets of F18, as the way back.
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English, show the four choices and the question
- [ ] On the emulator, each preset gives the pages described above, and they are the same after a restart
- [ ] Tests prove that every preset reaches the apps, that kept modules keep their settings, that removed ones are cleaned up once, and that cancelling changes nothing
- [ ] Tests prove that no module of a preset is unknown to this version

## Group D: sizes and gestures

### Issue: Text size (#258)
Description: Add the size of the text to the launcher settings: small, normal, large and very large, with a preview. It multiplies the sizes of the current theme and works together with the text size of the phone, in every theme. It is saved in the layout, apart from the theme, so that changing the theme keeps it, and so do restoring the default pages and undoing that. The two fonts stay the same. A widget keeps the size that its own app gives it.
Specs: docs/PRD.md (F15), docs/ARCHITECTURE.md (Themes, Module contract), AGENTS.md (UI rules)
Depends on: none
Acceptance criteria:
- [ ] Screenshots of the Library, Reading and Everyday pages, of a page with the app list and of edit mode in the smallest and the largest size show no cut or overlapping text, also with the phone's text at 200%
- [ ] On the emulator, the size changes at once, and survives a restart and a change of theme
- [ ] A layout of the version before opens with the same pages, in the normal size

### Issue: Gestures on a page (#259)
Description: Let the user choose what the free gestures do on a page: double tap on an empty place, and swipe down. A page never scrolls, so it has no top or end to reach first, and a swipe up on any page already opens the search (#97): it stays as it is, as the one gesture that always does. The choices are nothing, open the search, open the settings of Breu, open a page, open an app and turn focus on. All start at nothing, so nobody is surprised. A long press still edits and a sideways swipe still changes page. A gesture never takes a touch from a module, a widget or a list that scrolls, which keeps its drags also at its end. `PageGestures` stays the only one that decides what a swipe is. An app or page that no longer exists makes its gesture do nothing, and the settings say so. Reuse the action picker of the shortcut button (#106), `ActionPicker` with `QuickAction`, and add the actions that it does not have. An app marked for a pause is paused here too, and an app that focus hides does not open. Add the choices to the launcher settings.
Specs: docs/PRD.md (F15, F3, F4), docs/ARCHITECTURE.md (Packages), AGENTS.md (UI rules, Module rules)
Depends on: Focus mode, Pause before opening apps
Owner decisions:
- Locking the screen and pulling down the notifications are not offered, because Android gives a launcher no simple and allowed way to do them.
Acceptance criteria:
- [ ] On the emulator, each gesture does each of its actions, on a page with free room, on a full one and beside a widget
- [ ] Tests prove that scrolling a list, tapping an app twice, swiping sideways, swiping up for the search and a long press work as before with every gesture turned on
- [ ] Screenshots in dark and paper show the choices, and one whose app was uninstalled
- [ ] Choices survive a restart, and every action can also be reached without a gesture

## Group E: notifications

### Issue: Read the notifications (#260)
Description: Add the data source of the notifications on screen, with no module yet. Android gives them only to an app that the user allows on a system screen, and only through a service that Android itself starts, which the rules do not allow today. Record one exception, for this class only, in AGENTS.md, docs/ARCHITECTURE.md, docs/VERIFICATION.md and the architecture test, whose rule `NothingKeepsThePhoneBusy` does not know `NotificationListenerService` yet, so make it catch every other class of that kind too. The service stays turned off in the app until the user sets up the module, and is turned off again when no page has one, so nobody else pays for it. Keep the notifications in memory only: never save, log or export them. Give the app, title, text, time and buttons of each, without the permanent ones and with groups counted once. Add a debug-only screen to turn it on.
Specs: docs/PRD.md (F16, Non-functional requirements), docs/ARCHITECTURE.md (Constraints, Packages), docs/VERIFICATION.md (CI gates, Architecture), AGENTS.md (Battery rules)
Depends on: none
Acceptance criteria:
- [ ] Tests cover new, changed, removed, grouped and permanent notifications, and access given, refused and taken away
- [ ] The architecture test fails for any other service, and a test proves that this one is off by default
- [ ] On the emulator, turning it off leaves no service of Breu running, and no text of a notification is in the log or in Breu's files
- [ ] The PR shows wakeups and wake locks of Breu on the emulator, with the service on and off

### Issue: Notifications module (#261)
Description: Add the module `notifications`, off by default. Its setup explains in one step what the access allows and that nothing is saved, opens Android's screen, and then lets the user pick a style from previews with sample notifications: counts for each app, or a list of chosen apps only, with title and time. Counts for each app are preselected. The chosen apps are picked in the setup, with `AppPicker`, as for focus. A tap opens the notification, or the app for a count. The module carries the battery note (`batteryNote`). Only the modules on the pages count for turning the service off: `onRemoved` waits for the time to undo, and does not run for the ones that `Layout.previous` or `Layout.imported` keep. In focus mode it shows only the essential apps. The closed summary is how many there are. Android may refuse the access to an app that did not come from a store; in that case one line says where to allow it.
Specs: docs/PRD.md (F16, F17, Non-functional requirements), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules, UI rules)
Depends on: Focus mode, Read the notifications
Acceptance criteria:
- [ ] Screenshots in dark and paper show the previews, both styles, no notifications, access missing, a long title and the closed summary
- [ ] On the emulator, notifications appear and go away while the page is open, and a tap opens the right one
- [ ] Tests prove that removing the last module turns the service off, and that a second module keeps it on
- [ ] Screenshots in focus mode show only the essential apps

### Issue: Full notification list (#262)
Description: Add the third style of F16: all notifications, with title, text, time and their buttons. The user can dismiss one, or all that can be dismissed, which asks first. A button that needs typed text, such as a reply, opens the app instead. The list shows ten and says how many more there are. Ten do not fit on a page, which never scrolls, so the list scrolls inside the module: add it to the modules that may scroll in docs/PRD.md (One screen per page) and docs/ARCHITECTURE.md (Page grid). Add the style to the previews of the setup and to the module's settings.
Specs: docs/PRD.md (F16), docs/ARCHITECTURE.md (Module contract), AGENTS.md (UI rules)
Depends on: Notifications module
Owner decisions:
- No typing of replies inside Breu.
Acceptance criteria:
- [ ] Screenshots in dark and paper show the list with buttons, long texts, more than ten and large text
- [ ] On the emulator, a button of a notification works, and dismissing removes it from Android too
- [ ] Tests prove that a notification that disappears during a tap does nothing, and that permanent ones cannot be dismissed

## Group F: theme editor

### Issue: Save custom themes (#263)
Description: Let Breu keep themes that the user makes, next to the three that come with it, with no editor yet. Each is saved with a name and the same data as a built-in one, and goes through the same check when it is read. Today `themeWithId` finds only the built-in ones, and `themeFromJson` gives Fresta for a damaged one without saying so. A damaged or invalid theme is kept as a copy and reported in the picker, and never stops the others or the pages. The theme picker shows custom themes, and allows copying any theme, renaming and deleting a custom one. Deleting the one in use goes back to Fresta. Built-in themes cannot be changed. Only the chosen theme is read when Breu starts. Add custom themes to the export file.
Specs: docs/PRD.md (F15, F14, F23), docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: none
Acceptance criteria:
- [ ] On the emulator, a copy of each built-in theme looks the same as the original, survives a restart, and can be renamed and deleted
- [ ] Tests prove that a damaged, invalid or missing custom theme opens Fresta with every page intact
- [ ] Export and import bring back a custom theme that is in use
- [ ] Screenshots in dark and paper show the picker with custom themes, a long name and a damaged one

### Issue: Theme editor: parts (#264)
Description: Add an editor that opens a custom theme, or a copy when a built-in one is chosen, and lets the user pick the variant of each slot: progress, checkbox, divider, page indicator, calendar day, module frame, page background, page arrangement, app marker, numbers, cover, letters, filter and shortcut button. A preview with sample content follows each choice. Parts that do not work together, such as Fresta's progress without its page background, are offered together or explained in one line, so an invalid theme cannot be saved. Leaving with changes asks whether to keep them. "One open at a time" and inverted slats show the battery note.
Specs: docs/PRD.md (F15), docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules, Battery rules)
Depends on: Save custom themes
Acceptance criteria:
- [ ] Screenshots in dark and paper show the editor, its preview, a pair of parts that do not work together, and large text
- [ ] On the emulator, a theme that mixes parts of the three built-in ones is saved, used and still there after a restart
- [ ] A test goes through every combination that the editor allows and finds each one valid

### Issue: Theme editor: grays, corners and sizes (#265)
Description: Add to the editor the gray levels, for dark and for paper, the corners of buttons and of the rest, the spacing, and the sizes and weights of the text, each with a slider or a few steps inside the limits of the theme check (`ThemeCheck.kt`). Only grays can be chosen. When text or marks lose contrast, say which and do not save; offer the nearest gray that passes. The background stays true black in dark and the paper gray in paper, so that opening Breu shows no flash. The two fonts stay the same.
Specs: docs/PRD.md (F15, F5), docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: Theme editor: parts
Acceptance criteria:
- [ ] Screenshots in dark and paper show each group of values, a contrast warning and its suggestion
- [ ] Tests at both ends of every value give a valid theme, with no cut text on the Library, Reading and Everyday pages and on a page with the app list
- [ ] On the emulator, changing the values follows at once in the preview, and only saving changes the pages

### Issue: Share a theme as a file (#266)
Description: Export one custom theme to a file and import one, from the theme picker. The file has a version and only the data of the theme: no name of a person, layout or setting. An imported file is untrusted: limit its size, run the same check, and show a preview before saving it. `themeFromJson` leaves out what it does not know and gives Fresta for what is not valid, so the import needs a reading that says why. A theme made for a newer version, or with parts that this one does not know, is explained in one line and not saved. An imported theme never replaces another with the same name.
Specs: docs/PRD.md (F15), docs/ARCHITECTURE.md (Themes), AGENTS.md (Architecture rules)
Depends on: Save custom themes
Acceptance criteria:
- [ ] On the emulator, a theme is exported, deleted, imported again and looks the same
- [ ] Tests prove that a damaged, huge, newer or invalid file, and one with colors that are not gray, saves nothing and says why
- [ ] A literal version 1 theme file is kept as a fixture, and a test fails when the format changes without a new version
- [ ] Screenshots in dark and paper show the preview and each problem line

### Issue: Audit the app after phase 4 (#267)
Description: Do again the audit of the issue "docs: audit the app before phase 3" (#134), with the same limits, for what was merged since the last one. Leave out its part about adding issues to this plan.
Specs: AGENTS.md, docs/PRD.md, docs/ARCHITECTURE.md, docs/VERIFICATION.md
Depends on: none
Acceptance criteria:
- [ ] The docs describe the app on main, and the PR body lists what was corrected
- [ ] Each mistake that happened more than once has a test or a rule, and a row in docs/agent-log.md
- [ ] At most three urgent issues were created, and the rest is under "Follow-ups"

## Phone checks

For the owner, on the S25, after the merges. None of these blocks an issue. Install with `./gradlew installOptimized`.

- [ ] The update shows no first-run setup and changes no page, theme or setting.
- [ ] In focus mode, Samsung's phone and messages apps are visible and open.
- [ ] A scheduled focus is on when the phone is unlocked during it.
- [ ] A marked app waits before it opens, and the current book does not.
- [ ] The gestures work with Samsung's own gestures, and swiping down from the top edge still opens Samsung's panel.
- [ ] The access to notifications can be given on One UI. If Samsung blocks it, use the menu "Allow restricted settings" on Breu's page in Android's settings.
- [ ] The largest text is comfortable and nothing is cut.
- [ ] Battery check of docs/VERIFICATION.md with the default layout, and one more day with the notifications module, which may go above 1%.

## Owner decisions

Decided by the owner on 2026-12-26, who accepted every recommendation:

- Focus mode hides the apps that are not essential, news, and notifications of other apps. The reading modules, clock, calendar, tasks, notes and widgets stay.
- Leaving focus mode is always possible, after waiting ten seconds.
- The pause works only for apps opened from Breu, with 10 seconds by default. Anything more needs an access that can read the whole screen.
- The presets are Minimal, Reader and Everything as described, plus Default as the way back.
- No gesture starts turned on. All start at nothing.
- Notifications have the only exception to "no services". The service is turned off until the module is used, counts for each app are preselected, and replies are not typed inside Breu.

## Ambiguities

Unclear in the docs, resolved here and accepted by the owner:

- F17 says that focus shows "only reading and essential apps", but not what happens to the other modules, nor who can leave it. See "Owner decisions".
- F17 does not say that the pause cannot reach apps opened outside Breu. The screen says it.
- F18 names three presets and not what is in them. "Layout presets" says it.
- F15 promises sizes, grays, contrast and gestures. Size is a setting of its own, for every theme. Grays and contrast belong to the theme editor, as plans/themes.md decided.
- F21 does not mention becoming the Home app or choosing a preset. Both stay in the launcher settings, to keep the setup short.
- Focus and gestures are not modules, but AGENTS.md says that every feature on screen is one. Their choices are in the launcher settings; what appears on a page is a module or a quiet line of one.

Contradictions, resolved in the issue that meets them:

- docs/VERIFICATION.md forbids every service, and F16 needs one that Android starts. The owner accepted this one exception.
- "Only news and reminders run in the background" and "scheduled focus". The schedule is worked out only while Breu is on screen.

Risks to watch:

- While the notifications module is in use, Android wakes Breu for each notification. The 1% target is measured with the default layout, which does not have it.
- Android hides the content of some sensitive notifications from apps like this one, so a few may appear without text.
- The theme editor makes many combinations that no one has seen. The check protects contrast and limits, not taste.

## Owner decisions recorded by merged issues


### Phase 4

The owner decisions from merged issues that this plan follows.

### Owner decisions

Decided by the owner on 2026-12-26, after using the app on the phone (#97):

- Configurable gestures (F15) keep one way to open the search.

Decided by the owner on 2026-12-26, from daily use of another launcher (#106):

- There is an optional shortcut button beside the page marks or the tabs, off by default, with one action for a tap and another for a swipe up. Configurable gestures (F15) reuse its action picker.

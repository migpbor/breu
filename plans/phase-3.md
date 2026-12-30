Status: filed
Pre-approved by the owner on 2026-12-26: may be filed after a check against the final code, if no owner decision changes.

# Phase 3: tasks, calendar, export and news

Covers F11 to F14. Written ahead of time and checked on 2026-12-30 against main at 6856d3e, with phase 2 (#40 to #50) and plans/themes.md merged: modules draw checkboxes, dividers and progress through the theme slots, and have an open and a closed state.

No issue waits for the owner, the owner's phone or the owner's files. Every issue uses the emulator and made-up data only. What needs the S25 is in "Phone checks". "Owner decisions" in an issue lists what the owner decided or accepted on 2026-12-26; the main ones are together under "Owner decisions" at the end.

**Where to cut.** The issues are in order of use, so the plan can be cut from the end. Good places to stop are after the end of any group. Inside group B, the week view comes last, because the month is the default. Export and import come before the news and need nothing from them. Inside group C, "Export to one file" alone is already a backup, but stopping there also stops the news, because "Choose the news sources" adds the sources to both export and import. News come last: inside group D, the plan can also stop after "News cards", without images and background refresh.

**Fallback (PRD).** If a calendar or tasks piece cannot be made reliable, because the autopilot gives up on its issue or a phone check fails, that piece leaves the default layout and a widget slot takes its place, where the user picks the Samsung Calendar or Samsung Reminder widget. This needs the widget slot of phase 2 and one small new issue, written only if it happens. For tasks, only reminders are at risk: the list and the notes can stay, with the Samsung Reminder widget beside them.

## Group A: tasks and notes

### Issue: Let a module open its own screen (#204)
Description: Today a module draws only its place on the page and, once, its setup. Writing a task or a note needs a whole screen, and later the pause before opening an app needs one too. Extend the module contract so that a module can open a screen of its own over the page, saying what it is about, such as the id of one task. Back closes it and returns to the same page, and Home closes it and goes to the start page. The screen is opened again if Android closes Breu while it is on screen, with what the user had typed. It uses the frame that settings and edit mode already use (`ScreenFrame`), so it follows the theme, and it fades in as the other screens do (`LauncherScreens`), with no motion of its own. Modules still never touch the navigation host. Describe it in docs/ARCHITECTURE.md.
Specs: docs/ARCHITECTURE.md (Module contract, Themes), docs/PRD.md (F2, F3), AGENTS.md (Module rules, UI rules)
Depends on: none
Acceptance criteria:
- [ ] A test module opens its screen from the page, open and in one open at a time, and Back returns to the same page and place
- [ ] Tests prove that Home closes the screen and that it comes back with the typed text after Android closes Breu
- [ ] Screenshots in dark and paper show the screen of the test module, with large text too
- [ ] A module without a screen works as before, and every existing screenshot passes without being recorded again

### Issue: Store tasks and notes (#205)
Description: Add the data source of tasks and notes, with no screen yet. A task has a title, done or not, an optional date, an optional time and an optional list. Dates and times are kept as the user wrote them, without a time zone, so 9:00 stays 9:00 on a trip. A note has a title, a text and optional checklist items in order. Room is in the stack but not in the project, and it brings a code generator (KSP) that must work with the Kotlin and Android plugin versions in gradle/libs.versions.toml, so settle the build first. Commit the exported database schema, so that a later change without a migration fails a test. A damaged database is kept as a copy and reported, never erased in silence. Tasks and notes have a database of their own, so that nothing done to the news can reach them. A list has a color, one of a small fixed set, or gray. A new list gets the next color of the set.
Specs: docs/ARCHITECTURE.md (Stack, Packages, Constraints), docs/PRD.md (F12), AGENTS.md (Architecture rules)
Depends on: none
Acceptance criteria:
- [ ] Tests write, change, delete and read back tasks, lists, notes and checklists, and the result is the same after the database is opened again
- [ ] Tests prove that a damaged database is copied and gives Invalid, that a failed save is reported, and that nothing throws
- [ ] A test fails when the database changes without a new version and a migration
- [ ] The optimized build opens the database on the emulator

### Issue: Tasks module (#206)
Description: Show the open tasks on the page, with a field to add one and a checkbox to finish it. The module id must be `tasks`, which layouts from before #105 already hold on their Day page. This issue also adds the module to `DefaultLayout`, on the Everyday page, above the favorites; the calendar joins its place later. That page has 30 rows (`PAGE_ROWS`), of which the favorites now take 27 and the line with the gestures 3, so the favorites get lower. Tasks with a date come first, by date and time, late ones on top and marked in words, then the ones without a date. Typing a title and confirming on the keyboard adds a task. The checkbox comes from the theme slot. Its closed summary is the number of tasks for today, or of open tasks. Long lists scroll by themselves, as in the app list; docs/PRD.md (One screen per page) and docs/ARCHITECTURE.md (Page grid) name the only modules that may scroll, so add this one there. Each task has a thin bar in the color of its list before the checkbox. The bars go through the color policy, in color by default, and one setting of the module turns them gray, which `colorOf` also puts under "Show in color" in Appearance. The rule on color in docs/PRD.md (F5, Non-functional requirements) and in the UI rules of AGENTS.md does not allow this yet, so add the tasks to it.
Specs: docs/PRD.md (F12, Default layout), docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (Module rules, UI rules), docs/design/calendar/tasks (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Store tasks and notes
Owner decisions:
- A finished task stays on screen, checked, until the page is left, so that a wrong tap can be undone.
Acceptance criteria:
- [ ] Screenshots in dark and paper show tasks for today, late, later and without a date, a long title, no tasks, unreadable tasks and the closed summary
- [ ] On the emulator, a task can be added and finished on the Everyday page with the keyboard open, and is the same after a restart
- [ ] The version 1 layout fixture shows the module without editing anything
- [ ] Screen readers read the title, the date and whether a task is done

### Issue: Task details and lists (#207)
Description: A tap on a task opens the module's screen, where the user changes the title, date, time and list, or deletes the task. Offer today, tomorrow and no date in one tap, and a picker for the rest that follows the theme and has no motion of its own. Lists are created, renamed and deleted from the same screen; deleting a list keeps its tasks, without a list. One setting of the module chooses which list it shows, all by default, so two modules can show two lists. Because the lists are the user's own data, this setting cannot be a fixed choice of the settings schema; save it with the settings of the module as a `ChoiceOnPage`, as the library does with its tags, and let the user choose it on the page, as in the drawing of the tasks. It cannot be a `SetupAnswer`, because the launcher settings later start the setup of this module without an instance (`SetupState.startShared`). Finished tasks can be seen, reopened and deleted here. The color of a list is chosen here, from the fixed set or gray.
Specs: docs/PRD.md (F12), docs/ARCHITECTURE.md (Module contract), AGENTS.md (UI rules), docs/design/calendar/task (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Let a module open its own screen, Tasks module
Owner decisions:
- A task belongs to one list at most. "Lists or categories" in F12 is read as one thing.
- Finished tasks are kept until the user deletes them.
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English and with large text, show the task screen, the date and time choices and the lists
- [ ] On the emulator, a task gets a date, a time and a list, and shows them on the page after a restart
- [ ] Deleting a list keeps its tasks, and deleting a task asks first
- [ ] Two modules on the same page can show two different lists

### Issue: Remind at the right time (#208)
Description: Notify the user when a task with a date and a time is due. Breu keeps one exact alarm, for the next reminder; when it fires, it notifies every task that is due and sets the next one. This is light on battery and is what makes two tasks in the same minute safe. Android drops all alarms when the phone restarts, so set the next one again after a restart, an update of Breu, and a change of time or time zone, and each time Breu starts. A reminder whose time passed while the phone was off is shown once after the restart. When exact alarms are not allowed, use an inexact one, so the reminder still arrives but may be late, and move to exact as soon as Android says it was allowed. A finished, changed or deleted task never reminds at the old time. A tap on the notification opens Breu on the page with the tasks. Until the next issues ask for the permissions, turn them on by hand on the emulator. Keep the alarm code in `data.tasks`, as the Packages table of docs/ARCHITECTURE.md says.
Specs: docs/PRD.md (F12, Non-functional requirements), docs/ARCHITECTURE.md (Constraints, Packages), AGENTS.md (Battery rules)
Depends on: Task details and lists
Owner decisions:
- The reminder comes at the exact time of the task. A task with a date and no time does not notify.
Acceptance criteria:
- [ ] Automated tests cover a restart with a future and a missed reminder, the exact alarm permission denied, granted later and taken away, and two reminders in the same minute, which give two notifications
- [ ] Automated tests cover a changed time zone, and a task finished, moved to another time or deleted before its reminder
- [ ] On the emulator, a reminder arrives with the screen off, and again after restarting the emulator without opening Breu
- [ ] A test proves that no alarm is left when no task has a future reminder, and that at most one is set at any time

### Issue: Ask for permissions from a setup (#209)
Description: Android permissions are asked only right after the user adds a module (`EditScreen.kt`), but the calendar and the tasks come with the default layout and are never added, so nothing would ask for them. Let a setup ask for an Android permission as one of its steps and get the answer, as it does with system screens. Android stops showing its question after the user refuses twice, so in that case the step opens Breu's page in Android's settings instead. Permissions can also be changed outside Breu, so a module reads them again each time it comes on screen. A module that has a setup asks there and not twice. Update docs/ARCHITECTURE.md.
Specs: docs/ARCHITECTURE.md (Module contract, Constraints), AGENTS.md (Module rules)
Depends on: none
Acceptance criteria:
- [ ] A test module of the default layout shows its quiet line, asks for a permission when tapped, and works after it is granted
- [ ] Tests prove that refusing changes nothing, and that after two refusals the step opens Android's settings
- [ ] Tests prove that a permission removed in Android's settings brings the line back, without a crash
- [ ] A newly added module asks for each permission only once

### Issue: Ask for the reminder permissions (#210)
Description: Reminders need two answers from the user: permission to notify, on Android 13 and later, and permission for exact alarms, which Android 14 and later refuse by default and which is granted on a system screen. Add a setup to the tasks module with one short step for each, in plain words. It starts when the module is added and from one quiet line below the tasks, which appears only when a task has a time and something is missing. The line says what happens: reminders cannot be shown, or they may arrive late. Everything else in the module works without any permission. The settings of the module show the same state and can start the setup again, and so does a "Tasks" entry in the launcher settings, which is there only while a page has the module.
Specs: docs/PRD.md (F12), docs/ARCHITECTURE.md (Constraints, Module contract), AGENTS.md (Module rules)
Depends on: Remind at the right time, Ask for permissions from a setup
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English, show each step and the line for each missing permission
- [ ] On the emulator, granting both in the setup makes a reminder arrive on time, and refusing both leaves tasks working with the right line
- [ ] Tests cover Android versions where one or both permissions do not exist: nothing is asked and no line appears
- [ ] No permission is asked when Breu starts

### Issue: Notes module (#211)
Description: Add a second module, `notes`, in the same package as the tasks, as the app list and the favorites already do. It shows the latest notes with the title and first lines; a tap opens the note in the module's screen, where it is read, written and deleted. What is typed is saved without a save button, also when Home is pressed in the middle of a word. The module is off by default and is added from edit mode. Its closed summary is the number of notes and the latest title.
Specs: docs/PRD.md (F12, Default layout), docs/ARCHITECTURE.md (Packages, Module contract), AGENTS.md (UI rules)
Depends on: Let a module open its own screen, Store tasks and notes
Owner decisions:
- Notes are a module of their own, so they can go on any page or be left out.
Acceptance criteria:
- [ ] Screenshots in dark and paper show a few notes, a long note, no notes, unreadable notes, the closed summary and the note screen with large text
- [ ] On the emulator, a note is written, left with Home, and is complete after a restart
- [ ] Deleting a note asks first, and an empty new note is not kept
- [ ] A save that fails says so in one line and keeps the text on screen

### Issue: Checklists in notes (#212)
Description: Let a note have checklist items: add, edit, check, reorder with the up and down buttons of edit mode, and remove. Enter on the keyboard adds the next item. The checkboxes come from the theme slot. An item can be checked from the note screen; on the page the note shows only how many are done.
Specs: docs/PRD.md (F12), docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules)
Depends on: Notes module
Acceptance criteria:
- [ ] Screenshots in dark and paper show a checklist with checked and open items, a long item and large text
- [ ] On the emulator, items can be added in a row from the keyboard, checked and moved, and are the same after a restart
- [ ] Screen readers read each item with its state and offer to move and remove it

## Group B: calendar

### Issue: Read the calendar events (#213)
Description: Add the data source of the calendar events that Android already syncs, Google included, read-only. Give the events of a range of days, with repeated events already expanded by Android, in the time zone of the phone. One query covers the whole visible month, with the days of the neighboring months that complete its rows, and never one query per day. All-day events are saved by Android in UTC and must not move to the day before; an event past midnight belongs to each of its days. Use only the calendars that Android marks as visible, and leave out cancelled and declined events. Read when Breu is on screen and when Android says that something changed, and do nothing while it is not. Update F11 in docs/PRD.md with the owner's decision: a month view by default and a week view as an option, titles inside the days, the tasks of each day, and a button that opens the calendar app on a new event, with Breu itself still read-only. Build the test events by hand: docs/VERIFICATION.md asks the owner for them, so correct its Fixtures section for the calendar, tasks and news. Give each event the color that Android has for it: its own, or else the one of its calendar. Correct the rule on color in docs/PRD.md (F5, Non-functional requirements) and in the UI rules of AGENTS.md too: events and tasks may show color, always through the color policy, on by default, with one setting that turns them gray. "Tasks module" already added the tasks to that rule.
Specs: docs/PRD.md (F11), docs/ARCHITECTURE.md (Constraints), docs/VERIFICATION.md (Fixtures), AGENTS.md (Architecture rules, Battery rules)
Depends on: none
Acceptance criteria:
- [ ] Tests cover other time zones, a day when the clock changes, all-day, repeated, past midnight, several-day, hidden, cancelled and declined events
- [ ] Tests prove that a missing permission, no calendar and a failing calendar each give their own typed result, without a crash
- [ ] Tests prove that a month of six rows takes one query, and that nothing is read and nothing listens while Breu is not on screen
- [ ] A test fails if the app asks for permission to write to the calendar, and F11 describes the month and week views

### Issue: Add the calendar day slot (#214)
Description: Add the calendar day slot with its month cell in the three themes, as described in docs/ARCHITECTURE.md; the week form comes in its own issue. Fresta: a bright thin line beside the selected day, and a short mark below a day with items. Reticula: a dot sized by how busy the day is, and a ring on the selected day. Persiana: a normal month grid that works in the inverted colors of the open slat, with no slats. In every theme today is recognizable even when another day is selected, and days of the neighboring months are dimmed. The cell gets the state of the day and its number of items, and knows nothing about the calendar module. Add the slot to the theme data, to the check of a valid theme and to the previews of the theme picker. The mark of a day has one small segment for each item, three at most, in the color of the item. For Reticula follow its drawing, which has the dot above the number and the ring around the dot, and correct its row in the slots table of docs/ARCHITECTURE.md, which still has the older form.
Specs: docs/ARCHITECTURE.md (Themes), docs/PRD.md (F5, F11, F23), AGENTS.md (UI rules), docs/design/calendar/month-titles, docs/design/calendar/month-marks and docs/design/persiana/day (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up), docs/design/reticula/day (Reticula: the dot of a day has the color of its first item, or gray)
Depends on: none
Acceptance criteria:
- [ ] Screenshots in dark and paper show, in each theme, empty and busy days, today, the selected day, one day that is both, and dimmed days
- [ ] Text reaches a contrast of 4.5:1, dimmed days included, and marks 3:1, also inside the open slat of Persiana
- [ ] A theme that names an unknown variant shows the default theme, and the saved layout does not change
- [ ] Screen readers read the full date, whether it is today or selected, and the number of items, in the same way in every theme

### Issue: Calendar module (#215)
Description: Show a full month and, below the grid, the events of the selected day with full titles. The module id must be `calendar`, which layouts from before #105 already hold on their Day page. This issue also puts it in `DefaultLayout`, on the Everyday page: above the favorites, in one stack with the tasks and visible first, with sizes that fill one screen. The week starts as the phone's language does. Two buttons go to the previous and next month, because a sideways swipe changes page, and a third goes back to today. It opens with today selected, and Home brings that back. Tapping a day selects it; tapping a dimmed day also goes to its month. In the list, all-day events come first, and a tap on an event opens it in the calendar app. A setup asks for the permission through one quiet line; no calendars, no events and unreadable events have their own line, and the grid stays. The closed summary is the next event of today, or that there is none. The day changes at midnight on the same broadcast as the clock, with no timer. In this issue each day shows only the mark of the theme. The grid may pass the side margins of the theme as far as the drawing does, so that a day is as wide as possible. In the list, each event has a thin bar in its color. One setting shows events and tasks in color, the default, or in gray, and `colorOf` also puts it under "Show in color" in Appearance.
Specs: docs/PRD.md (F11, Default layout), docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (Module rules, Battery rules), docs/design/calendar/month-titles, docs/design/calendar/month-marks and docs/design/persiana/day (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Ask for permissions from a setup, Read the calendar events, Add the calendar day slot
Owner decisions:
- The month view is essential and is the default.
- The month calendar goes above the favorites on Everyday, stacked with the tasks. There is no Day page.
Acceptance criteria:
- [ ] Screenshots in dark and paper show the Everyday page of a new install, and a test proves that an existing layout stays as it is after the update
- [ ] Tests cover months of 4, 5 and 6 rows, weeks that start on Sunday and on Monday, and the change of year, and screenshots show one month of each size
- [ ] Screenshots at the width of the S25 (360dp), in dark and paper, show a busy month in each theme, plus the quiet lines, the closed summary and large text in Portuguese; no day number is cut
- [ ] On the emulator, with events added to its calendar, the days, the month buttons and the button for today work, and a tap opens the event in the calendar app
- [ ] Without the permission or a calendar app, the rest of the page works, and the version 1 layout fixture shows the module without editing anything

### Issue: Event titles inside the month (#216)
Description: Show the titles of up to two items inside each day of the month and then "+N" for the rest, in place of the mark of the theme. One setting turns the titles off, on by default; when off, the days are as in the issue before. An event is a block filled with its color, drawn by the shared theme code and the same in every theme. A color that is too light for its white text gets darker, with the same hue. In gray, the block is gray. Correct "Calendar day" in docs/ARCHITECTURE.md (Themes), which still says that the block is always gray. Titles are cut at the edge of the cell, because the full ones are in the list below. When the text is so large that the titles no longer fit, they give way to the marks by themselves, and the setting stays as it is. All-day events come first, then by time. Screen readers still read the date and the number of items, not the titles.
Specs: docs/PRD.md (F11), docs/ARCHITECTURE.md (Themes, Module contract), AGENTS.md (UI rules), docs/design/calendar/month-titles (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Calendar module
Owner decisions:
- Titles are on by default, with up to two items per day.
Acceptance criteria:
- [ ] Screenshots at the width of the S25, in dark and paper, show a busy month in each theme with titles on and off, in 5 and 6 rows
- [ ] Tests cover days with 0, 1, 2, 3 and 12 items, and an event of several days, which appears on each of them
- [ ] With the phone's text at 200%, the marks replace the titles and no day number is cut (screenshots)
- [ ] The text on the block reaches a contrast of 4.5:1 in every theme, for a wide range of colors and in gray, and the setting survives a restart

### Issue: Show dated tasks in the calendar (#217)
Description: Show each task with a date on its day, together with the events. In the list below the grid, a task with a time goes in its place among the events, and one without a time after the all-day events, each with the checkbox of the theme, so that it can be finished there. Inside the month, a task has a bar on its side instead of the filled block of an event, and a finished one is struck through, also in the list. Tasks count for the two items, for "+N" and for the marks. The calendar reads them from the tasks repository, never from the tasks module, and works without that module on any page. Without permission to read the calendar, the tasks still appear, together with the line that asks for it. The bar of a task has the color of its list.
Specs: docs/PRD.md (F11, F12), docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (Module rules), docs/design/calendar/month-titles and docs/design/calendar/month-marks (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Task details and lists, Event titles inside the month
Acceptance criteria:
- [ ] Screenshots in dark and paper show, in each theme, a busy month with events, tasks and finished tasks, which can be told apart without color, with titles on and off
- [ ] On the emulator, finishing a task in the calendar finishes it in the tasks module too, and the other way around
- [ ] Tests prove that a task without a date never appears, and that unreadable tasks leave the events on screen with one quiet line

### Issue: New event from the calendar (#218)
Description: Add a "+" button to the calendar that opens the calendar app on a new event for the selected day. Breu only asks the other app to open, saves nothing and never asks for permission to write to the calendar. The suggested time is the next full hour when the day is today, and 9:00 on any other day. When the user comes back, the new event appears without any action. Without an app that can create events, one quiet line says so.
Specs: docs/PRD.md (F11), docs/ARCHITECTURE.md (Constraints, Packages), AGENTS.md (Architecture rules)
Depends on: Calendar module
Acceptance criteria:
- [ ] A test checks the exact request: a new event, with the selected day and time, also near midnight, when the next full hour is on the next day, and in another time zone
- [ ] On the emulator, "+" opens the calendar app on the chosen day, and a saved event appears in Breu on return
- [ ] A test proves that Breu still does not ask for permission to write, and that a phone without a calendar app shows the line and does not crash
- [ ] Screen readers read what the button does and for which day

### Issue: Mark the next event (#219)
Description: Tell the theme which event matters now, through the contract that the search field already uses (`Modifier.mattersNow`, here with `MattersNow.Next`), so that Fresta brightens its vertical line beside the next event of today, or the one happening now. The segment is beside that event in the list below the days, while today is selected; with another day selected, the line stays plain. The other themes ignore it. It moves on when the event ends, on the minute broadcast that runs only while the page is on screen. A page still has at most one bright segment: a field being typed in comes first, then the item in focus of a list, and then the first thing from the top. The progress of the book beside the current book does not count, nor does the line that Fresta draws beside the selected day of the grid.
Specs: docs/ARCHITECTURE.md (Themes), AGENTS.md (UI rules, Battery rules)
Depends on: Calendar module
Acceptance criteria:
- [ ] Screenshots in dark and paper show the segment beside the next event, beside an event happening now, and a plain line when nothing is left today or another day is selected
- [ ] Tests show it moving to the next event on the minute, and to the tasks field while typing
- [ ] A test proves that a page with the current book and the calendar shows both the progress and the segment

### Issue: Week view of the calendar (#220)
Description: Add the week form of the calendar day slot in the three themes, and one setting of the calendar that chooses month, the default, or week. Fresta: every day has a thin line, bright on the selected one. Reticula: a dot sized by how busy the day is, with a ring on the selected one. Persiana: each day is a slat, and the selected one is open. The week shows one row of days with the marks of the theme and no titles inside them, and the same list below. The buttons go to the previous and next week and to today. The events, the tasks, the "+" button and the next event work as in the month, with the same code. The marks and the list have the same colors as in the month.
Specs: docs/PRD.md (F11), docs/ARCHITECTURE.md (Themes, Module contract), AGENTS.md (UI rules), docs/design/calendar/week (PNG and HTML with every measure in dp: build this layout, and put the result beside the drawing in the PR; its names and events are made up)
Depends on: Show dated tasks in the calendar, New event from the calendar, Mark the next event
Owner decisions:
- Month is the default and week is an option.
- The setting for titles changes only the month, and its text says so.
Acceptance criteria:
- [ ] Screenshots at the width of the S25, in dark and paper, show a busy week in each theme, with today and another day selected, and large text
- [ ] On the emulator, changing the setting keeps the selected day, survives a restart and belongs only to that module
- [ ] Tests run the tasks, the next event and the new event in both views, and cover a week that crosses a month and a year
- [ ] Every screenshot of the month passes without being recorded again

## Group C: export and import

### Issue: Export to one file (#221)
Description: Add "Export" to the "Restore" screen of the launcher settings, below the ways to restore the layout. It writes one readable file, where the user chooses, with the layout and chosen theme, the favorites, the order that the user gave to the library (docs/PRD.md, My order), and the tasks, lists and notes. The small files already give their text with `SavedChoices.saved`. The file has a version and one separate section for each kind of data, so that later data, such as the news sources, can be added and a missing section is not an error. Leave out what is valid only on this phone: the answers of a setup, such as the id of a widget, the KOReader folders and the permissions, and also the pages that the layout keeps only to undo something (`previous` and `removed`). The screen says that the file is not encrypted and can be read by whoever has it. If some data cannot be read, say which and write nothing. The colors of the lists are part of them.
Specs: docs/PRD.md (F14), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules, Architecture rules)
Depends on: Store tasks and notes
Owner decisions:
- Favorites are included, although F14 does not name them, because losing them would surprise the user.
Acceptance criteria:
- [ ] On the emulator, the file is saved in a chosen folder and holds the pages, theme, favorites, order of the library, tasks, lists and notes, and no widget id or chosen folder
- [ ] A literal version 1 file is kept as a fixture, and a test fails when the format changes without a new version
- [ ] A full disk, a cancelled choice and unreadable data each give one line and leave no half-written file
- [ ] Screenshots in dark and paper, in Portuguese and English, show the export screen and its result

### Issue: Import from a file (#222)
Description: Add "Import" next to it, on the same "Restore" screen. Read and check the whole file first, then show what it holds and ask before replacing anything. Everything the file holds replaces what is on the phone; a section that is missing leaves that data as it is. Before that, keep a copy of the current data, and offer to bring it back from the same screen. If one part cannot be saved, put everything back as it was; `SavedChoices.replace` does each small file in one save. After an import, set the next reminder again, free the widgets that were replaced, but only once they can no longer be brought back, as with `Layout.previous`, and show the setup line of modules that need the user. A damaged file, or one from a newer version, changes nothing.
Specs: docs/PRD.md (F14, Non-functional requirements), docs/ARCHITECTURE.md (Module contract, Constraints), AGENTS.md (Module rules)
Depends on: Remind at the right time, Export to one file
Owner decisions:
- Import replaces and does not merge, with one step back.
Acceptance criteria:
- [ ] On the emulator, export, clearing the app's data and import bring back pages, theme, favorites, order of the library, tasks, lists and notes, and a widget slot shows its setup line
- [ ] Tests prove that a damaged, huge or newer file changes nothing, and that a failure in the middle leaves everything as it was
- [ ] A test proves that an imported task with a future time reminds, and that a replaced one does not
- [ ] Screenshots in dark and paper show the question, the result and the way back

## Group D: news

### Issue: Read RSS and Atom feeds (#223)
Description: Turn the text of an RSS 2.0 or Atom feed into items with title, link, date, summary and image address, with no network yet. Feeds are untrusted: limit size and number of items, refuse external entities, and remove HTML and scripts from titles and summaries, so that only plain text leaves the reader. Keep only web links. A broken item is skipped without losing the others. Write the example feeds by hand; do not copy real articles.
Specs: docs/PRD.md (F13), docs/ARCHITECTURE.md (Constraints), docs/VERIFICATION.md (Fixtures), AGENTS.md (Testing rules)
Depends on: none
Acceptance criteria:
- [ ] Tests on fixtures cover RSS and Atom, accents and other encodings, HTML in the text, several date formats, missing dates, relative links, and images given in each common way
- [ ] A feed without images is Ok, and a broken, huge or malicious one gives Invalid, quickly and without a crash
- [ ] A test proves that no HTML, script or link other than http and https leaves the reader

### Issue: Fetch and keep the feeds (#224)
Description: Add the sources the user follows and the download of their feeds, in `data.rss`, the only package that uses the network. Keep the items in a database of their own, so that the last news stay readable without a connection. Ask the server whether anything changed before downloading again, and limit time, size and the number of items kept. Use only secure connections (https); an address typed without it is tried with it. This issue adds the INTERNET permission, so replace the test that forbids it (`PermissionsTest`) with one that allows it and lists every permission of the app, including those that libraries add. Correct the Architecture row of docs/VERIFICATION.md too, which forbids the permission until the news module exists. Prefer what Android offers over a new network library; if one is needed, say why in the PR. Nothing calls this on its own yet.
Specs: docs/PRD.md (F13, Non-functional requirements), docs/ARCHITECTURE.md (Constraints), docs/VERIFICATION.md (CI gates, Architecture), AGENTS.md (Architecture rules, Battery rules)
Depends on: Read RSS and Atom feeds
Acceptance criteria:
- [ ] Tests with a local server cover a good answer, nothing new, no connection, a slow server, a redirect, an error and an answer that is too large
- [ ] Tests prove that a failed download keeps the older items, that one broken source does not stop the others, and that removing a source removes its items
- [ ] The architecture test still fails when any other package uses the network, and a test fails when a permission is added without changing the list
- [ ] No test uses the real internet

### Issue: Choose the news sources (#225)
Description: Register the module `news`, off by default, with a setup where the user adds an address, sees the name of the feed that was found, and removes sources. A "News" entry in the launcher settings, there only while a page has the module, leads to the same screen. Many people paste the address of a site and not of its feed, so look for the feed that the page announces. The sources are one shared answer, kept by their data source. Add them to export and import as a section of their own, with a fixture and a new version of the file. News items are not exported. A file without news, such as the version 1 fixture, still imports and leaves the sources on the phone as they are. Until the next issue the module shows one quiet line: no sources yet, which starts the setup, or how many there are.
Specs: docs/PRD.md (F13, F14), docs/ARCHITECTURE.md (Module contract), AGENTS.md (Module rules)
Depends on: Fetch and keep the feeds, Import from a file
Acceptance criteria:
- [ ] Screenshots in dark and paper, in Portuguese and English, show no sources, a few sources, an address without a feed, an address already added and no connection
- [ ] On the emulator, with a feed served by this computer, a source is added by feed address and by site address, and is still there after a restart
- [ ] Tests prove that a wrong address is explained in one line and saves nothing
- [ ] Export and import bring back the sources, a file with news is kept as a fixture, and a test proves that the version 1 file, without news, still imports and keeps the sources of the phone

### Issue: News cards (#226)
Description: Show the latest items of all sources as cards with title, source, age and summary, newest first; a tap opens the article in the browser. Cards are plain blocks separated by the divider of the theme, with no box of their own. The cards scroll inside the module, so add it to the modules that may scroll in docs/PRD.md (One screen per page) and docs/ARCHITECTURE.md (Page grid). The module refreshes when its page is opened, which means on screen and not only ready beside it (`ScreenLayer`), and the last refresh is more than three hours old, and when the user taps "Refresh". Nothing runs in the background. Older items stay on screen while it refreshes and when it fails, with one quiet line. One setting chooses how many cards to show, 5, 10 or 20, and there is no endless list. The closed summary is the latest title. This is the first screen with the feed database, so check the optimized build.
Specs: docs/PRD.md (F13, Non-functional requirements), docs/ARCHITECTURE.md (Module contract, Themes), AGENTS.md (UI rules, Battery rules)
Depends on: Choose the news sources
Owner decisions:
- Refresh when the page is opened, at most every three hours. Background refresh comes later and starts off.
Acceptance criteria:
- [ ] Screenshots in dark and paper show cards with and without a summary, long titles, nothing yet, no connection with older items, and the closed summary
- [ ] On the emulator, a tap opens the article in the browser, and the last news are readable in airplane mode after a restart
- [ ] Tests prove that opening the page again within three hours downloads nothing, and that a closed module downloads nothing
- [ ] The optimized build shows and refreshes the news on the emulator

### Issue: Images in the news (#227)
Description: Show the image of each card, in grayscale by default, through the color policy, with one setting for color, which carries the battery note and is also under "Show in color" in Appearance (`colorOf`), and one to hide images, which also stops downloading them. Load each image once, at the size of the card, and keep a limited cache. An image that fails leaves no gap. Coil is in the stack; its network part may be used only in `data.rss`.
Specs: docs/PRD.md (F13, Non-functional requirements), docs/ARCHITECTURE.md (Stack, Constraints), AGENTS.md (UI rules, Battery rules)
Depends on: News cards
Acceptance criteria:
- [ ] Screenshots in dark and paper show cards with grayscale, color, missing and hidden images, and the battery note
- [ ] Tests prove that grayscale is the default, that hidden images are never downloaded, and that scrolling back downloads nothing again
- [ ] On the emulator, the optimized build shows 20 cards with images and scrolls without a crash

### Issue: Refresh the news in the background (#228)
Description: Add one setting to the news module: refresh in the background never, every 6, 12 or 24 hours, with the battery note. It starts at never. The work uses WorkManager, runs only with a connection and when the battery is not low, and ends when the last news module is removed or the setting goes back to never. Only the modules on the pages count: `onRemoved` waits for the time to undo, and does not run for the ones that `Layout.previous` keeps after a restore. Two news modules share one refresh. WorkManager starts itself with every app by default and brings permissions of its own, wake lock included, so start it only when this setting is used, and record in docs/VERIFICATION.md that the permission comes from the library while Breu's code still holds no wake lock.
Specs: docs/PRD.md (F13, Non-functional requirements), docs/ARCHITECTURE.md (Constraints), docs/VERIFICATION.md (CI gates, Battery check), AGENTS.md (Battery rules)
Depends on: News cards
Owner decisions:
- Background refresh is off until the user turns it on.
Acceptance criteria:
- [ ] Tests prove that nothing is scheduled by default, that each choice schedules one refresh, and that never, removing the module and deleting its page all cancel it
- [ ] Tests prove that two modules give one refresh, at the shorter interval, and that it is still there after a restart
- [ ] On the emulator, a forced run brings new items with Breu closed, and with the default layout Breu has no scheduled work
- [ ] Screenshots in dark and paper show the setting with its battery note

## Phone checks

For the owner, on the S25, after the merges. None of these blocks an issue. Install with `./gradlew installOptimized`.

- [ ] The pages, theme, favorites, widgets and books are still there after the update.
- [ ] A reminder arrives on time with the phone locked for an hour, and another one after a restart without opening Breu. If not, use the fallback.
- [ ] The Google events appear on the right days, all-day ones included, and a tap opens Samsung Calendar. If not, use the fallback.
- [ ] A busy month is readable on the S25, with every day number whole, and each day is easy to tap.
- [ ] "+" opens Samsung Calendar on a new event for the selected day.
- [ ] A calendar hidden in Samsung Calendar: does it still appear in Breu?
- [ ] One of your real news sources can be added, and its articles open in the browser.
- [ ] Export, then import the same file: nothing is lost.
- [ ] Battery check of docs/VERIFICATION.md: 24 hours as the only launcher, with the default layout.

## Owner decisions

Decided by the owner on 2026-12-26, who accepted every recommendation:

- A task with a date and no time does not notify. Only tasks with a time do.
- When exact alarms are refused, the reminder still comes, maybe late, and a line says so.
- Notes are a module of their own, off at first.
- News refresh when their page is opened, at most every three hours. Background refresh is off until the user turns it on.
- The export includes the favorites and stays readable, without a password.
- An import replaces what is on the phone, after asking, with one step back.
- The calendar and the tasks modules must work inside a stack (#103): sharing one place at the top of the page, one swipe apart, with the size of the place. A sideways swipe on them belongs to the stack and then to the page, and the one that is not visible reads nothing.
- Export and import come before the news and do not depend on them. The issue that adds the news sources also adds them to export and import, and files without news still import.

Decided by the owner on 2026-12-26, in #105:

- The default layout puts the month calendar above the favorites on the Everyday page, stacked with the tasks, instead of a separate Day page. An existing layout never changes by itself: one that still has the Day page shows both modules there, and any other gets them from edit mode or from "Restore default layout".

Decided by the owner on 2026-12-28:

- Events and tasks have color, to tell calendars and lists apart. Events use the color of the calendar app, and each list of tasks has a color that the user chooses. Color is on by default, and one setting turns it gray.
- The drawings in docs/design/calendar and docs/design/persiana are approved. The month starts with titles.
- Color never carries a meaning alone: events are blocks, tasks have a bar and a checkbox, and finished tasks are struck through.

## Ambiguities

Decided by the owner on 2026-12-26:

- The month view is essential and is the default; the week is an option. F11 in docs/PRD.md changes in the first calendar issue.
- Titles appear inside the days, on by default, up to two and then "+N". Events are filled blocks, tasks have a side bar and finished tasks are struck through, in color (see 2026-12-28).
- "+" opens the calendar app on a new event. Breu never writes to the calendar.

Unclear in the docs, resolved here and accepted by the owner:

- F12 describes one "Tasks and notes module". The plan makes two modules in one package, as `modules.apps` already does.
- F12 says "lists or categories". The plan has lists only.
- F12 does not say whether a date without a time reminds. It does not.
- The decision on the month does not say whether the week also shows titles, nor which time "+" suggests. The plan shows only marks in the week, and suggests the next full hour today and 9:00 on other days.
- F11 does not say what happens with hidden calendars. The plan follows Android's own mark; Samsung Calendar may keep its own, which only the phone can show.
- F14 lists layout, sources, tasks and notes. The plan adds favorites, the sources join with the news, and the theme comes from plans/themes.md.

Contradictions, resolved in the issue that meets them:

- docs/VERIFICATION.md says that the owner supplies calendar, tasks and news samples. That would stop the autopilot, so they are made up.
- docs/ARCHITECTURE.md listed alarms under `platform`, but the architecture test allows them only in the news and tasks packages. It is already corrected: the reminders are in `data.tasks`.
- Permissions are "requested when the user adds the module", but the calendar and tasks of the default layout are never added. Their quiet line starts the setup instead.
- The docs forbid wake locks, and WorkManager declares that permission by itself. Breu's own code still uses none.

Risks to watch:

- On the S25 a day of the month is about 46dp wide, so a title shows only its first letters, about one short word. A day is also slightly narrower than the 48dp advised for touch, so its height must make up for it.
- The month takes about half of the screen before the list and the tasks module, and a page never scrolls. On the Everyday page the calendar, the favorites and the line with the gestures share 30 rows, so the sizes of both need care, also with large text.
- Android may delay a second alarm by several minutes when the phone has been still for a long time, even an exact one. Tests cover Breu's side; the phone check covers the S25.
- Room needs a code generator that must match the project's Kotlin and Android plugin. If it cannot be made to work, its issue stops and tasks, notes, export and news stop with it; the calendar without tasks can go on. This is why it comes second.

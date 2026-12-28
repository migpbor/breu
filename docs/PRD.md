# Product requirements

Breu is a modular, battery-light Android launcher with an e-ink look. The MVP is done when the phone opens on the current book, one tap resumes it in KOReader, and apps, widgets, the day’s calendar, tasks, notes and news are each one swipe away, all from modules the user chose.

## User and problem

**User.** The owner first, on a Samsung Galaxy S25 (One UI, OLED), reading EPUBs in KOReader with the ZenOS plugin, and today using Niagara, Samsung Calendar synced with Google Calendar, and Samsung Reminder. Other Android users later, through a public release.

**Problem.** Niagara puts the app list first, so the phone invites scrolling apps before reading. Existing reading launchers (InkNest, PageFlow) target e-ink, have no dark mode, and do not match the ZenOS and Niagara look.

**Design principle: modular and minimal.** The home screen is built from modules the user picks, orders and configures. Nothing is hard-wired except the app search, which keeps the apps always reachable. The default layout is the smallest useful one; every extra function is one module away, never forced on screen.

## Features

| ID | Feature | Phase |
| --- | --- | --- |
| F1 | Installable as the default Home app; Home button always returns to it | 1 |
| F2 | Module system: each page or tab is exactly one screen, which never scrolls, with the modules the user adds, removes, reorders and configures. Each module has a height in rows and a full or half width. Two or three modules can share one place, as a stack (see Stacks below) | 1 |
| F3 | Navigation chosen by the user: swipeable pages, which follow the finger, or a bottom tab bar. Back opens the first page and does nothing when it is already open | 1 |
| F4 | Long press: a small menu near the finger, on any page, that leads to edit mode, to the settings of a module and to the settings of Breu (see Long press below). Edit mode: add, remove, resize and drag modules; tap a module for its settings. When a page has no room, Breu says so and lets the user make another module smaller or use a new page | 1 |
| F5 | E-ink look: the whole interface in black, white and grays only, with short, subtle motion that answers a touch, or none (see Motion below). A look is a theme (F23) plus its dark or paper version: dark (true black) by default, paper as an option with a battery note | 1 |
| F6 | App list module with five display styles: color icons, grayscale icons, plain text, text with a bullet dot in the app icon’s main color, or text with the same dot in gray; favorites module, with folders (see Folders below); app search, a screen that a swipe up opens from any page (see App search below); alphabet index, a column of letters beside every page that opens the list of all apps (see Alphabet index below) | 1 |
| F7 | Current book module: cover (color or grayscale), title, author, progress from KOReader, with “read” instead of the percentage for a finished book; tap opens it at the last position | 2 |
| F8 | Recent books module (last N, N configurable), each with its progress, or “read” when finished | 2 |
| F9 | Clock and date module | 2 |
| F10 | Widget slot module: hosts any real Android widget | 2 |
| F11 | Calendar module: events from the calendars Android already syncs (Google included), read-only; tapping opens the calendar app; dated tasks appear on their day. The theme draws the calendar days | 3 |
| F12 | Tasks and notes module: tasks with due date and reminder notification, lists or categories, notes with checklists. The theme draws the checkboxes | 3 |
| F13 | News module: RSS sources the user adds, shown as cards with title, summary and image (grayscale by default); tap opens the browser | 3 |
| F14 | Layout and data export/import as one file (layout with the chosen theme, RSS sources, tasks, notes) | 3 |
| F15 | Personalization: a custom theme editor (type sizes and weights, gray levels and contrast, spacing, corners and the variant of each part), theme import and export, and configurable gestures, of which one always opens the search. The fonts stay Literata and Inter | 4 |
| F16 | Notifications module: the user picks one style from previews (full list with actions, list of chosen apps only, or counts per app) | 4 |
| F17 | Focus tools: a pause before opening marked apps; scheduled focus mode that shows only reading and essential apps | 4 |
| F18 | Layout presets (Minimal, Reader, Everything) | 4 |
| F19 | KOReader highlights module (a quote from your books) | 5 |
| F20 | Reading stats and daily goal modules | 5 |
| F21 | First-run setup: a short, skippable flow with live previews where the user picks a theme and its dark or paper version, app list style, color or grayscale, and pages or tabs; the defaults come preselected | 4 |
| F22 | Page management: a Pages screen, opened from edit mode, to create, delete, rename and reorder pages, and moving a module to another page. A new page starts empty; an empty name brings back the automatic one; the first page is the one Home opens | 2 |
| F23 | Themes: three built-in themes, Fresta (default), Reticula and Persiana, chosen in the launcher settings from small previews, each in dark and paper. A theme changes how the interface is drawn and how a page arranges its modules, never the pages, modules, favorites or settings of the user | Before 3 |

The MVP is phases 1 to 3 and the themes (F23), which are built after phase 2 and before phase 3. Fallback rule: if a calendar or tasks feature cannot be made reliable, that piece ships as the Samsung Calendar or Samsung Reminder widget inside a widget slot instead.

**One screen per page.** A page never scrolls and never grows. Each module takes a height in rows and the full or half width, and two of half width can sit side by side. Every type of module works at its minimum size and at larger ones, also with large text. Only the app list and widgets that scroll by themselves may scroll, inside their own area. When a saved page does not fit the screen, for example with large text, the rest of its modules show on a screen right after it, and nothing in the layout changes.

**Stacks.** Two or three modules or widgets can share one place, with one visible at a time and all with the size of the place, which is never smaller than the largest minimum among them. A sideways swipe that starts on the stack shows the next or the previous module; at the last or the first one it changes the page as usual. Small marks at the top of the place show the position. In edit mode, the user makes a stack by adding a module, new or already on the page, to the place of another, puts its modules in order, chooses the visible one and takes modules out, which keep their settings. Breu remembers the visible module, also after a restart, and the others read nothing.

**Long press.** A long press anywhere on a page opens a small menu near the finger: “Edit page”, “Settings of this module” when the press is on a module that has settings, and “Breu settings”. It works on a full page and over a widget, and on the dots and the tabs, where it is about the page and never changes it. A long press on an app still pins or unpins it at once, and opens the same menu; in the search and in the alphabet index the menu has only “Breu settings”. A long press on a folder leads to its own screen instead. Tapping outside, Back or Home closes the menu, and the finger that opened it does nothing else until it is lifted. Back from the settings returns to the page. The menu opens and closes at once; a light vibration follows the setting of the phone. Screen readers have an action for the same menu. Edit mode has a button for the settings of Breu too.

**App search.** Swiping up on any page opens a search screen with the keyboard ready. Suggestions change with each letter and ignore accents and case: names that start with the text come first, then names with a word that starts with it, then the rest. They use the style of the app list. Before typing, it shows up to five apps: the last ones opened from the search, then the last ones installed. Only the names of those apps are kept, on the phone, never the text, and the user can turn this off. Tapping an app opens it, and Enter opens the first one. A setting, off by default, also offers to search the web for the text, in a row below the apps; Enter does it when no app matches. Breu hands the text to the default search app or browser of the phone, and never uses the network, asks for a permission or keeps the text for it. When no app can do it, the row is hidden and the setting says why. Typing “Breu” or the word for settings, in the language of the phone, also offers “Breu settings” below the apps; Enter opens them when no app matches. Back, Home, swiping down or leaving Breu closes the search and clears the text. The launcher settings have a button for it, and screen readers an action.

**Alphabet index.** A thin column on the right edge of every page has one letter for each initial in use, without accents; names that start with a number or a symbol are under #. Touching it opens a full screen list of every app at that letter, and the list follows the finger along the column, with the current letter large beside the finger. Lifting the finger keeps the list open: it scrolls, a tap opens an app and a long press pins it and offers the settings of Breu. Back, Home or leaving Breu closes it. The list uses the style of the app list. The column stays clear of Android’s back gesture, and the page is a little narrower to make room for it. A setting moves it to the left edge or turns it off. With large text or on a small screen some letters are not drawn, but the finger still finds them. The list fades in, as Motion below says, and nothing in it is in color.

**Motion.** Screens move only as an answer to a touch, and briefly. A page follows the finger and settles in at most 200 ms when it is let go, on the next page or back where it was. The next page is already drawn while it comes in. The search follows the swipe up in the same way. The app list opened by the letters, settings and module screens fade in within 120 ms. Tabs, Back, Home and the modules of a stack change at once. Nothing moves by itself, loops, or runs while the screen is off. The setting “Motion” has two values: subtle, the default, and none, which changes every screen at once. When animations are off in Android, Breu uses none and the setting says so. After its first load, a page is never drawn empty or in parts: each module shows its last known content at once and updates it in place. While Breu starts, each module keeps its place until its content is read.

**Shortcut button.** An optional button, off by default, with one action for a tap and another for a swipe up. Each one can open an app, the search, the settings of Breu, or do nothing, and starts at nothing. The button is at the right or the left end of the row of page marks, or of the tab bar, as the user chooses, so it never covers a module or the alphabet index. With a single page, which has no marks, that row has only the button. A swipe up that starts on the button runs its action; anywhere else it opens the search. A long press on the button opens its own settings, which the launcher settings lead to as well. It is gray, with a thin outline and a simple mark. If a chosen app is uninstalled, its action does nothing and the settings of the button say why. Screen readers announce both actions with the names of the apps. The button is not part of the layout, so restoring the default layout does not change it.

**Folders.** A favorite can be a folder of apps. It is one row in the style of the app list, with a quiet mark: a gray dot and a small folder, or a folder in place of the icon. Tapping it opens its apps over the page, and nothing on the page moves. Tapping outside, Back, Home or opening an app closes it. The settings of the favorites module, a long press on a folder and a button in the open folder lead to one screen, where the user puts the favorites in order and creates, names, fills, orders and deletes folders. Every change is saved at once. Deleting a folder asks first and leaves its apps in its place among the favorites. An app can be in several folders and also be a favorite by itself. An app that is uninstalled leaves its folders, and an empty folder stays until the user deletes it. Every favorites module shows the same favorites and folders.

**Default layout.** Swipeable pages, each sized to fill one screen. Page 1, Reading: clock and date, current book, recent books. Page 2, Everyday: favorites, and from phase 3 the month calendar above them, stacked with the tasks. The search and the alphabet index have every other app, so the app list is optional. One quiet line below the favorites shows each gesture once: the swipe up, the letters, the long press. Making the gesture or tapping the line goes on to the next one, and after the last one the line is gone for good. Before the reading folders are chosen, the place of the current book has the outline of a cover and one button that chooses them, and the recent books wait without a line of their own. Everything else starts off and is added from edit mode. Interface in Portuguese and English from the first release.

**Existing layouts.** A layout never changes by itself: a new default reaches only new installs and who asks for it. The launcher settings have “Restore default layout”, which asks first. It replaces the pages, the modules with their sizes and settings, pages or tabs and the edge of the alphabet index; the theme, the motion, the favorites, the reading folders and the shortcut button stay. The previous layout is kept until the next restore, also after a restart, and “Bring back previous layout” returns all of it after asking too.

## Non-functional requirements

- Home screen visible in under 500 ms after pressing Home on the S25.
- Light on battery: with the default layout, the launcher stays under 1% of the phone’s daily battery use in Android’s battery screen (target, measured on the S25).
- No background work by default: no polling, no wake locks, and no motion that a touch did not start. Only the news refresh and task reminders may run in the background, and only when those modules are on.
- Every option that costs battery (news refresh interval, notifications module, paper version on OLED, the Persiana theme, color images, subtle motion, live widgets) shows a one-line note in its settings saying so.
- Color appears only in content the user lets through: book covers, app icons, app bullet dots, news images and widgets, each with a grayscale option. Book covers, app icons and app dots start in color; news images and widgets start in grayscale, with a color option. All interface chrome stays black, white and gray.
- Only the news module uses the network; every other module works offline. No login to any account.
- Every module is optional and independent: removing one never breaks another. The app search and the alphabet index are not modules. The search is always available, so every module, the app list too, can be removed.
- A module that cannot load its data shows one quiet line or hides itself; it never blocks the page.
- Reads KOReader data only through folders the user picks (Storage Access Framework); never writes to them.
- If KOReader is missing or its data cannot be read, the apps page still works.

## Out of scope and success

**Out of scope (MVP).** Google login or cloud sync, location-based reminders, recurring tasks (later, if needed), icon packs, other readers than KOReader, any AI feature inside the app.

**Success criteria.** The owner uses it as the only launcher for 14 days in a row. Every feature ships through the agent workflow, with CI green and no hand-written Kotlin.

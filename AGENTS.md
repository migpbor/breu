# AGENTS.md

## Project
Breu: a modular, battery-light Android launcher with an e-ink look. Package dev.migpbor.breu. The user builds each page or tab from modules (current book, apps, calendar, tasks, news, widgets...). KOReader is the reader engine and is never modified. MVP targets one device (Galaxy S25); code must stay ready for a public release.
Specs live in docs/: PRD.md, ARCHITECTURE.md, VERIFICATION.md. Read the ones your issue links before writing code.

## Stack
Kotlin, Jetpack Compose (Material 3), coroutines/Flow, kotlinx.serialization, DataStore, Room, WorkManager, Coil, androidx.palette, LuaJ. Gradle version catalog in gradle/libs.versions.toml. Min SDK 26.
Do not add a dependency without stating why in the PR description.

## Commands
- Build: ./gradlew assembleDebug
- Optimized build, for daily use and measurements: ./gradlew assembleOptimized
- Unit tests: ./gradlew testDebugUnitTest
- Screenshot tests: ./gradlew verifyRoborazziDebug (record with recordRoborazziDebug only when the issue asks for a visual change)
- Lint and format: ./gradlew spotlessCheck lintDebug (fix with spotlessApply)
- All gates: ./gradlew check
Run all gates before saying a task is done.

## Module rules
- Every feature on screen is a module in modules.<name>, registered in core.module. Never add UI to the home screen or navigation host directly.
- A module declares: id, display name, settings schema with defaults (each setting with batteryImpact), required permissions, its full content (a Composable) and a one-line text summary for when it is closed. It may also say that it never closes, or ask to start open.
- A closed module does not run its full content. The theme decides which modules are open and draws the closed line; a module never does.
- Modules never import other modules. Shared data goes through data.* repositories.
- A module that cannot load its data shows one quiet line or hides itself. It never crashes or blocks its page.
- Permissions are requested when the user adds the module, never at app start.
- Layout changes must stay backward compatible: add a migration and a test when the layout schema changes.

## Architecture rules
- Layers: ui and modules -> data -> platform. Modules never touch ContentResolver, PackageManager, files or the network directly.
- Only modules.news and its data source may use the network.
- Data sources return a sealed result (Ok / Missing / Invalid). No exceptions cross a layer boundary.
- State in memory that follows a file is set under the same lock that reads or changes the file, never after going back to another thread. Two reads may run at once.
- KOReader folders are read-only. Never write, rename or delete anything there.
- No analytics, no telemetry, no account login.
- Lua is parsed with LuaJ in a sandbox: no standard libraries, size and instruction limits.

## UI rules
- All user-facing text in strings.xml with Portuguese and English. No hard-coded strings.
- Interface colors are grayscale theme tokens only. Color may appear only in covers, app icons, app markers, news images and widgets, always through the color policy, each with a grayscale option. News images and widgets start in grayscale.
- Fonts, sizes, spacing and corners come from theme tokens only.
- Parts come from the slots of the theme: progress, checkbox, divider, page indicator, calendar day, module frame, page background, page arrangement and app marker. Modules and screens never draw their own. See Themes in docs/ARCHITECTURE.md.
- Motion is short and only an answer to a touch: a page and the search follow the finger and settle in at most 200 ms, and the app list of the letters, settings and module screens fade in within 120 ms. While a list scrolls, its focus goes from item to item in at most 120 ms. Nothing moves by itself, loops or runs while the screen is off. Everything else changes at once.
- All motion goes through `LocalMotion` (`core.nav`). With the setting "Motion" at none, or with Android's animations off, every screen changes at once.
- A module never draws an empty page after its first load: it keeps what it showed last with `LastKnown`, and shows `Loading` in its place until the first read. What is not on screen reads nothing.
- The plans for phases 3 and 4 still say that nothing is animated. These rules win where they differ.

## Battery rules
- No polling, no wake locks, no foreground services, no timers that tick while the screen is off.
- Background work only in modules.news (WorkManager, user-set interval) and modules.tasks (exact alarms for reminders).
- Every setting that raises battery use sets batteryImpact = true in its schema, so the settings screen shows the battery note. The theme is not a module setting: its picker shows the same note for Persiana and for paper.
- Expensive work (icon colors, cover decoding, feed parsing) runs once and is cached, never per frame or per recomposition.

## Testing rules
- Every parser change ships with fixture-based unit tests in app/src/test/resources/.
- Every module ships with screenshot tests in Fresta, dark and paper, including its empty and error states and its closed line.
- Every slot variant ships with screenshot tests of its states in dark and paper. Full pages are recorded in Fresta, plus one page in Persiana.
- UI tests give real data sources `UiTestSources.scope()` or `UiTestSources.dispatcher`, so results arrive on the main thread. Sources take their scope or dispatcher as a parameter without a default.
- A UI test that reads or changes a file of the running app uses `runWithMainThread`, never `runBlocking`: the app may hold that file until the main thread goes on, and then the test never ends.
- A test that counts or orders what a flow gives needs a flow that never gives the same value twice (`distinctUntilChanged`). Wait for a condition or for the work to end, never for some time to pass.
- A fake that sources call from the background can be called by several threads at once, so its lists must allow it.
- Never delete or weaken a failing test to make CI pass. If a test is wrong, say so in the PR.

## Workflow
- Work only on the issue you were given. Out-of-scope findings go into the PR description under "Follow-ups".
- Branch name: issue-<number>-<short-slug>. One PR per issue.
- PR description: what changed, how it was verified, screenshots for UI, follow-ups.
- App growth never blocks a merge. If the optimized app grows more than 10% compared with main (CI shows a warning), the PR description gives both sizes and explains the growth.
- Commit messages: Conventional Commits, English, imperative.
- When reviewing, report only blocking problems; never review your own implementation.

## GitHub CLI
- Read issues and PRs with `--json` (for example `gh issue view N --json title,body,state,comments`). Older gh versions fail without it.

## Known pitfalls
- `gh pr edit` fails on the installed gh version (2.45.0). Update PR descriptions with `gh api -X PATCH repos/{owner}/{repo}/pulls/<number> -F body=@<file>`.

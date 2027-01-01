# Verification

No PR merges unless every automated gate is green and the owner has checked the behavior on the phone or in screenshots. Since nobody reads the Kotlin, these gates are the quality system.

## CI gates (GitHub Actions, every PR)

| Gate | Tool | Fails when |
| --- | --- | --- |
| Build | `assembleDebug` | Code does not compile |
| Format | Spotless + ktlint | Any formatting difference |
| Lint | Android Lint, warnings as errors | New lint warning, including a string missing in Portuguese or English |
| Unit tests | JUnit, fixture-based | Any test fails |
| Screenshots | Roborazzi, dark and paper: every variant of every theme slot in its states, modules and full pages in Fresta, and one page in Persiana | Pixel diff above threshold without a re-record in the PR |
| Architecture | Konsist rules and a manifest test | A module imports another module or `platform`; a layer imports one above it, such as `data` a screen, or a screen a module; a module uses files, `ContentResolver`, `PackageManager` or the Android widget classes, or starts an activity; a module draws a part that belongs to a theme slot, such as a line, border, background, shape, checkbox or progress; code outside `ui.theme`, the previews of the debug build included, has its own color, shape, font, text size or distance in place of a token; a screen of settings, edit mode, a setup or a module draws its own frame; network code outside the news module, or the INTERNET permission before that module exists; WorkManager or AlarmManager outside the news and tasks modules; wake locks, keep-screen-on, job schedulers, timers or services anywhere, also one that a library adds, except `NotificationsService`, which must be off in the manifest; a notification that is saved, logged or exported by `data`; code in `data.koreader` that writes, renames or deletes; a data source throws across a layer; a file that uses Compose has literal text instead of a string resource |
| Size | APK size report | The optimized build fails. Growth is reported and explained, never blocked: CI shows the size on main, the size in the PR and the change, and warns above 10% or when there is no APK of main to compare with |

The text check reports every string literal with a letter, unless its name or function says that it is not language: test tags, ids and keys (`id`, `pageId`, `SETTINGS_KEY`), annotations, regular expressions, font settings, and log or exception messages. Name the argument (`key = "style"`) when a key is reported. It does not read files without Compose, so text that one of them passes to the screen is left to the review.

The check of the tokens finds a value written where it is used, and a distance with a name (`TextGap = 12.dp`) that a padding or `spacedBy` uses. `ArchitectureTest` lists the two such distances that come from a drawing and have no token. Any other measure with a name, such as a height, is left to the review, and so is a `background` without a shape.

Two more checks read the code for mistakes that came back. A module waits for a save only with `rememberSaves`, which stops when its page is left. A UI test never looks at the screen right after `recreate()`, because the layout is read again first.

Two reference pictures are never the same file: a second one that equals the first proves nothing. `ScreenshotsTest` has the few that are meant to be the same, each with its reason.

GitHub may not enforce these gates on a private repository, so treat a red or missing check as a hard stop: do not merge.

CI runs all gates in one call of `./gradlew check --continue`, so every test runs once, and one failed gate does not hide another. The screenshots are compared while the tests run: a second call would run every test again.

The last step of a run that passed everything keeps an artifact named after the git tree that it tested, with the size of its optimized APK. It is used twice, through `scripts/find-tested-tree.sh`:

- When a run of main has exactly the tree of a run that passed, it finishes at once, and its log and summary name that run. It compares trees, never names or numbers, and never accepts a run of a fork. If the artifact, the run or the Gradle cache of main is missing or not sure, every gate runs. A PR never skips a gate.
- The size gate of a PR reads the size of main from it, and builds main only when there is none.

CI also runs on main after each merge. Before it merges a PR, and once at the end of a run, `scripts/autopilot.sh` waits for CI to pass on the latest commit of main. It reruns a failed run once, and stops if CI does not finish within a time limit. The next issue may be written while main is being checked.

The repository may be public, so the scripts do not depend on GitHub to keep strangers from writing. `scripts/read-github.sh` is the one place with the rule: an issue counts only if the owner of the repository opened it, a PR only if it is also from a branch of this repository, and a comment or review only if the owner wrote it. The autopilot finds PRs through it, checks the issue before it starts and the PR again before it merges. The skills and `scripts/review-pr.sh` read through it, so no other text reaches Claude or Gemini, and `.claude/settings.json` denies Claude the `gh` commands that do not filter.

If the rerun fails too, the autopilot repairs main:

1. It starts one Claude session in its own worktree, with the link to the failed run. The session may never weaken, retry, skip or delete a test, raise a tolerance, or change a reference image unless the new picture is really correct.
2. The repair is a PR from a branch named `repair-<run id>-<slug>`. It closes no issue, so the reviewer gets the repair task instead. It needs green CI and a review that starts with "No blocking problems", with at most three rounds of fixes and a last one with high effort, as for any other PR. It is the only PR that merges while main is red.
3. After the merge, the autopilot waits for CI on main again. If it passes, the run goes on with its issues. If the session, the PR or main fails, the autopilot stops and says why. It never repairs a failed repair; only a new failure, after main was green again, starts another one.

## Battery check

At the end of every phase, the owner runs the optimized, non-debuggable build (`./gradlew installOptimized`, signed with the debug key, so it installs over the debug build and keeps the layout) as the only launcher for 24 hours with the default layout, in Fresta dark, and reads Android’s battery screen plus `adb shell dumpsys batterystats` for the app: wakeups, wake locks and background jobs. A phase does not pass its gate if the launcher is above 1% of daily use or shows wakeups the spec does not allow. The other themes and the paper version are not measured; Persiana and paper may use more, and the theme picker says so.

## Fixtures

The `koreader/` test folder (`app/src/test/resources/koreader`) holds `settings.reader.lua`, `history.lua`, sidecars at about 0%, 47% and 100%, a finished book, a missing sidecar, a corrupt Lua file and an EPUB without a cover. These files come from KOReader running on an emulator, or are built from its public source code, and never from the owner’s phone. Its README says how each one was made and with which KOReader version, and a test fails if one has an account, password, key or device id field.

Those of the calendar, the tasks and the news are made up and built by hand, never copied from real use, so the owner supplies nothing and there is nothing personal to strip. The events are rows as Android’s calendar provider gives them, written in the tests (`FakeCalendars`): other time zones, a day when the clock changes, all-day, repeated, past midnight, of several days, hidden, cancelled and declined. The tasks have at least one with a date and one without, and their database files are in `app/src/test/resources/tasks`. The feeds are files too: a valid one, one without images and a broken one.

The `layout` folder has a saved layout of every version of the schema, and `export` an exported file of every version of its format. An old one never changes: a new version adds a file.

Use generated or public-domain EPUBs, never purchased books.

## Definition of done

- [ ] All CI gates green.
- [ ] Acceptance criteria in the issue checked one by one in the PR description.
- [ ] UI change: dark and paper screenshots attached.
- [ ] Reviewer agent ran and its blocking comments are resolved.
- [ ] Owner installed the debug build on the S25 (for phase-level milestones) or approved the screenshots. In an autopilot run this happens after the merge, before the phase gate.

## Review layers

1. A reviewer agent from a different model family (Gemini), in a fresh session with only the issue, the diff and `AGENTS.md`, never the implementer’s context.
2. The owner, who checks behavior against the acceptance criteria.
3. An audit agent reads the whole app against `AGENTS.md`, `docs/` and the owner decisions: before phase 3, after it and after phase 4. It corrects the docs, turns mistakes that happened more than once into tests or rules, and creates at most three urgent issues.

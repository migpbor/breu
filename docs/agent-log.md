# Agent log

One row per mistake worth remembering.

| Date | Issue | What went wrong | Rule or test added |
| --- | --- | --- | --- |
| 2026-12-25 | #1 | `scripts/review-pr.sh` returned nothing on PR #11 because Gemini tried to run a shell command. | The review prompt says the reviewer has no shell and must not run commands. |
| 2026-12-25 | #1 | `gh pr edit` failed on the installed gh version (2.45.0). | Known pitfall in `AGENTS.md`: update PR descriptions with `gh api`. |
| 2026-12-25 | #2 | The reviewer returned nothing on PR #12 because a file read was denied. | `scripts/review-pr.sh` allows reads in the repo and the PR folder, and retries up to three times. |
| 2026-12-27 | #101 | CI failed on main after PR #114 passed: a UI test installed apps after the launcher had started, without telling it, so it only passed when the layout loaded late. | `installNewApp` tells who listens, as Android does. Use it once the app list may have been read. |
| 2026-12-28 | #132 | CI failed on main twice and passed on the rerun: `LayoutStore` asked in one thread whether the layout was reset and kept the answer later in another, so a reset found in between was forgotten, also in the app. | Rule in `AGENTS.md` about state that follows a file, and two tests in `LayoutStoreTest` that let the other read happen at each step of the first. |
| 2026-12-28 | #132 | CI failed on PR #141 in a new test that counted how often a coroutine came back from real background work. `withContext` does not come back through the dispatcher when that work ends first. | The helper in `LayoutStoreTest` runs the screen and the file work in the thread of the test. Do the same in a test that needs an exact order. |
| 2026-12-28 | #139 | CI failed on main after PR #147 passed: a test took the second list of suggestions as the one without the removed app. The favorites follow the apps too, so one change reaches the suggestions twice, and when the favorites came first the old list was given again. | Rule in `AGENTS.md` about flows whose values a test counts. The suggestions use `distinctUntilChanged`, and a test in `SuggestedAppsSourceTest` runs the same change in 50 fixed orders. |
| 2026-12-28 | #138 | Found while checking #148: three modules at once wrote to a plain list in `FakePhone`, which failed `twoModulesOpenEachBookOnce` in 142 of 3000 runs. `LibrarySourceTest` also took 400 ms of silence as the end of the reading. | Rules in `AGENTS.md` about fakes and about waiting. `FakePhone` has lists for several threads, and the test waits until nothing runs. |
| 2026-12-28 | #149 | Gemini often returned nothing because a file read was denied. All 58 denied reads in its logs were for a folder that does not exist: the model mixed the user name in the path of the checkout with the package name. | `scripts/review-pr.sh` gives the reviewer a copy of the committed files in the PR folder and allows reads only there. `AutopilotTest` checks that no path of the checkout reaches it. |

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

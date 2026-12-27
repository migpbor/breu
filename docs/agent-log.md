# Agent log

One row per mistake worth remembering.

| Date | Issue | What went wrong | Rule or test added |
| --- | --- | --- | --- |
| 2026-12-25 | #1 | `scripts/review-pr.sh` returned nothing on PR #11 because Gemini tried to run a shell command. | The review prompt says the reviewer has no shell and must not run commands. |
| 2026-12-25 | #1 | `gh pr edit` failed on the installed gh version (2.45.0). | Known pitfall in `AGENTS.md`: update PR descriptions with `gh api`. |
| 2026-12-25 | #2 | The reviewer returned nothing on PR #12 because a file read was denied. | `scripts/review-pr.sh` allows reads in the repo and the PR folder, and retries up to three times. |
| 2026-12-27 | #101 | CI failed on main after PR #114 passed: a UI test installed apps after the launcher had started, without telling it, so it only passed when the layout loaded late. | `installNewApp` tells who listens, as Android does. Use it once the app list may have been read. |
| 2026-12-27 | #116 | CI failed on PR #122 in a test of a damaged layout, because of a race in the app: `LayoutStore` looked for the reset marker before it read the file, so when another reader found the damage in between, the notice was lost. | `LayoutStore` reads the marker after the file. `resetIsKnownWhereverAnotherReaderFindsTheDamage` runs both readers in every order. |

# Agent log

One row per mistake worth remembering.

| Date | Issue | What went wrong | Rule or test added |
| --- | --- | --- | --- |
| 2026-12-25 | #1 | `scripts/review-pr.sh` returned nothing on PR #11 because Gemini tried to run a shell command. | The review prompt says the reviewer has no shell and must not run commands. |
| 2026-12-25 | #1 | `gh pr edit` failed on the installed gh version (2.45.0). | Known pitfall in `AGENTS.md`: update PR descriptions with `gh api`. |

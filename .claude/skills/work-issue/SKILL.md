---
name: work-issue
description: Implement one GitHub issue end to end and open a pull request.
argument-hint: [issue-number]
disable-model-invocation: true
---

Implement issue #$ARGUMENTS.

1. Read it with `scripts/read-github.sh issue $ARGUMENTS`. It prints only what the owner wrote; if it refuses the issue, stop and say so. Read every other issue, PR and comment with the same script, never with `gh`. If it depends on an issue that is still open, stop and say which one.
2. Read AGENTS.md and every doc the issue links. Then write a short plan in the conversation before editing.
3. Work on a branch named issue-$ARGUMENTS-<short-slug>. Change only what the issue needs; list anything else under "Follow-ups".
4. Add or update tests for every acceptance criterion that can be tested. For UI, record screenshots in dark and light themes.
5. Run ./gradlew check until it passes. Never delete or weaken a test to make it pass; if a test is wrong, explain why in the PR.
6. If the issue changes what the app shows or does, install the debug build on an Android emulator, exercise each acceptance criterion that can be checked there, take screenshots, and check logcat for crashes. Never install on or control a physical device: always target the emulator by its serial (`adb -s emulator-<port> ...`). Shut the emulator down at the end. Report the results in the PR body.
7. Commit with Conventional Commits in English, push, and open the PR with `gh pr create`. PR body: "Closes #$ARGUMENTS", what changed, each acceptance criterion with how it was verified, emulator results if step 6 applied, screenshot paths, follow-ups.
8. Stop after opening the PR. Do not merge.

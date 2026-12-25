---
name: work-issue
description: Implement one GitHub issue end to end and open a pull request.
argument-hint: [issue-number]
disable-model-invocation: true
---

Implement issue #$ARGUMENTS.

1. Read it with `gh issue view $ARGUMENTS --json title,body,state,comments`. If it depends on an issue that is still open, stop and say which one.
2. Read AGENTS.md and every doc the issue links. Then write a short plan in the conversation before editing.
3. Work on a branch named issue-$ARGUMENTS-<short-slug>. Change only what the issue needs; list anything else under "Follow-ups".
4. Add or update tests for every acceptance criterion that can be tested. For UI, record screenshots in dark and light themes.
5. Run ./gradlew check until it passes. Never delete or weaken a test to make it pass; if a test is wrong, explain why in the PR.
6. Commit with Conventional Commits in English, push, and open the PR with `gh pr create`. PR body: "Closes #$ARGUMENTS", what changed, each acceptance criterion with how it was verified, screenshot paths, follow-ups.
7. Stop after opening the PR. Do not merge.

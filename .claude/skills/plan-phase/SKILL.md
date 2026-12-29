---
name: plan-phase
description: Draft the GitHub issues for one roadmap phase from the specs. Never creates issues or writes code.
argument-hint: [phase-number]
disable-model-invocation: true
---

Plan phase $ARGUMENTS of Breu.

1. Read AGENTS.md, docs/PRD.md, docs/ARCHITECTURE.md and docs/VERIFICATION.md.
2. List the PRD features marked for phase $ARGUMENTS. Run `scripts/read-github.sh issues`, which lists only the issues of the owner, so you do not repeat work that already has an issue.
3. Split the features into issues that one agent session can finish in one PR. Prefer more small issues over fewer large ones.
4. Order them so that dependencies come first.
5. Write plans/phase-$ARGUMENTS.md in exactly this format:

   Status: draft

   ### Issue: <title>
   Description: <one paragraph>
   Specs: <links to the doc sections it depends on>
   Depends on: <titles of earlier issues in this file, or "none">
   Acceptance criteria:
   - [ ] <2 to 4 criteria the owner can check on the phone or in screenshots>

6. End the file with a section "Ambiguities" listing anything in the docs that was unclear or contradictory.

Do not create GitHub issues. Do not write code. Do not change the docs.

---
name: file-issues
description: Create GitHub issues from an approved plan file.
argument-hint: [plan-file]
disable-model-invocation: true
allowed-tools: Bash(gh issue create *) Bash(scripts/read-github.sh issues) Bash(gh label create *) Bash(gh label list *)
---

File the issues in $ARGUMENTS.

1. Read the file. If its first line is not exactly "Status: approved", stop and say that the owner has not approved it.
2. Take the phase number from the file name (plans/phase-N.md). For plans/themes.md, use the label "themes" wherever these steps say "phase-N". Create the label if it does not exist.
3. Run `scripts/read-github.sh issues`, which lists only the issues of the owner, and skip any issue whose title already exists.
4. Create the issues in file order with `gh issue create`, label "phase-N". Body: the description, the spec links, "Depends on #X" with the real numbers of issues created earlier, and the acceptance criteria as a checklist. Copy the owner's wording; do not rewrite or add criteria.
5. Write each new issue number next to its title in the plan file, and change the first line to "Status: filed".
6. Commit only the plan file to main with the message "docs: record issue numbers for phase N" ("docs: record issue numbers for themes" for plans/themes.md) and push.
7. Print a table: number, title, depends on.

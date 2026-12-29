#!/usr/bin/env bash
# The only way that text of issues and pull requests reaches an agent.
# Anyone may write in a public repository, so this prints only what the owner of the repository wrote.
# Usage: scripts/read-github.sh issue <number>        title, state, text and comments
#        scripts/read-github.sh issues                number, state and title of every issue
#        scripts/read-github.sh pr <number>           title, state, branch and text
#        scripts/read-github.sh pr-comments <number>  comments, reviews and comments on lines
#        scripts/read-github.sh find-pr <start>       number of the open PR whose branch starts like this, or nothing
# An issue of anyone else, and a PR of anyone else or from a fork, is refused with exit code 1.
set -euo pipefail

usage() { sed -n 's/^# Usage: /usage: /p; s/^#  \( *scripts\)/ \1/p' "$0" >&2; exit 2; }

what="${1:-}"
case "$what" in
  issue | pr | pr-comments) { [ $# -eq 2 ] && [[ "$2" =~ ^[0-9]+$ ]]; } || usage ;;
  issues) [ $# -eq 1 ] || usage ;;
  find-pr) { [ $# -eq 2 ] && [[ "$2" =~ ^[a-z0-9-]+$ ]]; } || usage ;;
  *) usage ;;
esac

owner="$(gh repo view --json owner --jq .owner.login)"
[[ "$owner" =~ ^[A-Za-z0-9-]+$ ]] || { echo "The owner of the repository is not known." >&2; exit 1; }

# Filters for jq. A deleted account has no login, so it is never the owner.
by_owner="select(.author.login == \"$owner\")"
own_pr="$by_owner | select(.isCrossRepository == false and .headRepositoryOwner.login == \"$owner\")"
pr_fields=number,author,isCrossRepository,headRepositoryOwner,headRefName

# Print the text, or refuse when the filter left nothing.
print_or_refuse() {
  [ -n "$1" ] || { echo "Refused: $2" >&2; exit 1; }
  printf '%s\n' "$1"
}

read_pr() {
  local text
  text="$(gh pr view "$1" --json "$pr_fields,title,state,body" --jq "$own_pr |
    \"# \(.title)\n\nState: \(.state)\nBranch: \(.headRefName)\n\n\(.body)\"")"
  print_or_refuse "$text" "PR #$1 is not a PR of $owner from a branch of this repository."
}

case "$what" in
  issue)
    text="$(gh issue view "$2" --json author,title,state,body,comments --jq "$by_owner |
      \"# \(.title)\n\nState: \(.state)\n\n\(.body)\",
      (.comments[] | $by_owner | \"\n## Comment of the owner, \(.createdAt)\n\n\(.body)\")")"
    print_or_refuse "$text" "issue #$2 was not opened by $owner."
    ;;
  issues)
    gh issue list --state all --limit 1000 --json number,state,title,author \
      --jq ".[] | $by_owner | \"#\(.number) \(.state) \(.title)\""
    ;;
  pr) read_pr "$2" ;;
  pr-comments)
    read_pr "$2" > /dev/null
    gh pr view "$2" --json comments,reviews --jq "
      (.comments[] | $by_owner | \"## Comment, \(.createdAt)\n\n\(.body)\n\"),
      (.reviews[] | $by_owner | \"## Review, \(.state)\n\n\(.body)\n\")"
    gh api --paginate "repos/{owner}/{repo}/pulls/$2/comments" --jq ".[] | select(.user.login == \"$owner\") |
      \"## Comment on \(.path):\(.line // .original_line)\n\n\(.body)\n\""
    ;;
  find-pr)
    # Everything open, because the PRs of others would push this one off a short list.
    gh pr list --state open --limit 1000 --json "$pr_fields" \
      --jq "map($own_pr | select(.headRefName | startswith(\"$2\")))[0].number // empty"
    ;;
esac

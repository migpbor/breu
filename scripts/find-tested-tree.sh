#!/usr/bin/env bash
# Find a CI run that passed every gate on exactly these files.
# Prints "<link to the run> <size of its optimized APK in bytes>". Exits with 1 when there is no such run or something is
# not sure, so the caller does the full work.
# The last step of CI keeps an artifact named "tested-<tree>". Only the git tree counts, never a branch, a PR or a commit.
# Usage: scripts/find-tested-tree.sh <tree>
set -euo pipefail

{ [ $# -eq 1 ] && [[ "$1" =~ ^[0-9a-f]{40}$ ]]; } || { echo "usage: scripts/find-tested-tree.sh <tree>" >&2; exit 2; }

folder="$(mktemp -d)"
trap 'rm -rf "$folder"' EXIT

ids="$(gh api "repos/{owner}/{repo}/actions/artifacts?name=tested-$1&per_page=20" \
  --jq '.artifacts[] | select(.expired | not) | .workflow_run.id')" || exit 1

for id in $ids; do
  # A fork can change its own ci.yml and keep any tree under this name, so only runs of this repository count.
  url="$(gh api "repos/{owner}/{repo}/actions/runs/$id" --jq \
    'select(.status == "completed" and .conclusion == "success" and .path == ".github/workflows/ci.yml"
      and .repository.id != null and .head_repository.id == .repository.id) | .html_url')" || continue
  [ -n "$url" ] || continue
  gh run download "$id" --name "tested-$1" --dir "$folder/$id" >&2 || continue
  # The run wrote down the tree that it tested, so the name of the artifact is not enough.
  read -r tree size < "$folder/$id/tested.txt" || continue
  [ "$tree" = "$1" ] && [[ "$size" =~ ^[1-9][0-9]*$ ]] || continue
  echo "$url $size"
  exit 0
done
exit 1

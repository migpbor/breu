#!/usr/bin/env bash
# Report the size of an APK next to the one built from main, in the log and in the CI summary.
# Growth above 10%, or an APK of main that is missing, gives a warning and never fails. Only a missing new APK fails.
# The APK of main may also be given as its size in bytes, when an earlier run measured it.
# Usage: scripts/check-apk-size.sh <main-apk or bytes> <new-apk>
set -euo pipefail

[ $# -eq 2 ] || { echo "usage: scripts/check-apk-size.sh <main-apk or bytes> <new-apk>" >&2; exit 2; }
[ -s "$2" ] || { echo "No APK at $2" >&2; exit 2; }

limit=10
new=$(($(wc -c < "$2")))

report() {
  echo "$1"
  [ -z "${GITHUB_STEP_SUMMARY:-}" ] || printf '%s\n\n' "$1" >> "$GITHUB_STEP_SUMMARY"
}
# GitHub shows a line that starts with ::warning:: as a warning on the run.
warn() {
  echo "::warning::$1"
  [ -z "${GITHUB_STEP_SUMMARY:-}" ] || printf '**Warning:** %s\n\n' "$1" >> "$GITHUB_STEP_SUMMARY"
}

if [[ "$1" =~ ^[1-9][0-9]*$ ]]; then
  main="$1"
elif [ -s "$1" ]; then
  main=$(($(wc -c < "$1")))
else
  warn "The app size could not be compared, because there is no optimized APK of main. This one has $new bytes."
  exit 0
fi

change="$(LC_ALL=C awk -v main="$main" -v new="$new" 'BEGIN { printf "%+.2f%%", (new - main) * 100 / main }')"
sizes="$main bytes on main, $new bytes here ($change)"

if [ $((new * 100)) -gt $((main * (100 + limit))) ]; then
  warn "The optimized APK grew more than $limit%: $sizes. Explain the growth in the PR body."
else
  report "Optimized APK: $sizes."
fi

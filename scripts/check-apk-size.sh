#!/usr/bin/env bash
# Fail when an APK is more than 10% bigger than the one built from main.
# Usage: scripts/check-apk-size.sh <main-apk> <new-apk>
set -euo pipefail

[ $# -eq 2 ] || { echo "usage: scripts/check-apk-size.sh <main-apk> <new-apk>" >&2; exit 2; }
for apk in "$@"; do
  [ -s "$apk" ] || { echo "No APK at $apk" >&2; exit 2; }
done

limit=10
main=$(($(wc -c < "$1")))
new=$(($(wc -c < "$2")))
change="$(awk -v main="$main" -v new="$new" 'BEGIN { printf "%+.2f%%", (new - main) * 100 / main }')"
echo "Optimized APK: $main bytes on main, $new bytes here ($change, limit +$limit%)."

if [ $((new * 100)) -gt $((main * (100 + limit))) ]; then
  echo "The APK grew more than $limit%." >&2
  exit 1
fi

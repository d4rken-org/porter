#!/usr/bin/env bash
# TEMPORARY dependency report: runs ./gradlew with --debug, keeps the whole output on the runner for
# report.py (it is never uploaded) and shows the console what a run without --debug would show.
# Exits with gradlew's exit code.
#
# Usage: gradle.sh <gradlew arguments>
set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
dir="${RUNNER_TEMP:?}/dependency-report/gradle-logs"
mkdir -p -- "$dir"
n=1
while [[ -e "$dir/$(printf '%02d' "$n").log" ]]; do
  n=$((n + 1))
done
log="$dir/$(printf '%02d' "$n").log"
printf '%s\n' "$*" >"${log%.log}.args"

# Console without DEBUG and INFO lines but with test events, as without --debug, then gradlew's
# exit code.
./gradlew "$@" --debug 2>&1 | tee -- "$log" | awk -v hide='DEBUG INFO' -f "$here/filter.awk"
status=("${PIPESTATUS[@]}")
rc="${status[0]}"
echo "$rc" >"${log%.log}.rc"
if [[ "${status[1]}" -ne 0 || "${status[2]}" -ne 0 ]]; then
  echo "::warning::dependency report: the Gradle log $log or its console filter failed (tee ${status[1]}, awk ${status[2]})"
fi

if [[ "$rc" -ne 0 ]]; then
  echo "::group::Last 200 non-DEBUG lines and test events of the Gradle log"
  awk -v hide='DEBUG' -f "$here/filter.awk" "$log" | tail -n 200
  echo "::endgroup::"
fi
exit "$rc"

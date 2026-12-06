#!/usr/bin/env bash
# TEMPORARY dependency report: lists the dependency caches so report.py can tell which files a job
# added. "setup" also records the mirror init script and installs the test logging init script
# (Robolectric's download log, test events under --debug); "end" only lists the caches again.
# Never fails the job.
#
# Usage: snapshot.sh setup|end
set -uo pipefail

phase="${1:-}"
case "$phase" in
  setup | end) ;;
  *)
    echo "::warning::dependency report: unknown snapshot phase '$phase'"
    exit 0
    ;;
esac

if [[ -z "${RUNNER_TEMP:-}" ]]; then
  echo "::warning::dependency report: RUNNER_TEMP is not set"
  exit 0
fi
out="$RUNNER_TEMP/dependency-report"
mkdir -p -- "$out" || exit 0
gradle_home="${GRADLE_USER_HOME:-$HOME/.gradle}"
init_dir="$gradle_home/init.d"

# Sorted relative paths of the regular files below $2, into $out/$1.$phase.txt. An absent directory
# is an empty list; a failed listing leaves no file, which report.py reads as unavailable.
list_files() {
  local name="$1" dir="$2" tmp="$out/.$1.$phase.tmp"
  rm -f -- "$out/$name.$phase.txt"
  if [[ ! -e "$dir" ]]; then
    : >"$out/$name.$phase.txt"
  elif find "$dir" -type f -printf '%P\n' >"$tmp" && LC_ALL=C sort -o "$tmp" "$tmp"; then
    mv -f -- "$tmp" "$out/$name.$phase.txt"
  else
    echo "::warning::dependency report: could not list $dir"
    rm -f -- "$tmp"
    return 0
  fi
  echo "$dir: $(wc -l <"$out/$name.$phase.txt") files"
}

list_files files-2.1 "$gradle_home/caches/modules-2/files-2.1"
list_files m2-robolectric "$HOME/.m2/repository/org/robolectric"

if [[ "$phase" == setup ]]; then
  mirror_script="$init_dir/d4rken-org-android-setup-maven-mirror.gradle"
  {
    if [[ -f "$mirror_script" ]]; then
      echo "mirror_installed=yes"
      echo "mirror_url=$(sed -n "s/^def mirrorUrl = '\(.*\)'\$/\1/p" "$mirror_script" | head -n 1)"
    else
      echo "mirror_installed=no"
    fi
    if mkdir -p -- "$init_dir" &&
      cp -- "$(dirname "${BASH_SOURCE[0]}")/test-logging.init.gradle" \
        "$init_dir/porter-temporary-test-logging.gradle"; then
      echo "robolectric_logging=yes"
    else
      echo "::warning::dependency report: could not install the test logging init script" >&2
      echo "robolectric_logging=no"
    fi
  } >"$out/setup.env"
  cat -- "$out/setup.env"
fi
exit 0

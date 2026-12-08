#!/usr/bin/env bash
# Shared setup for the POC scripts: paths, pinned inputs (poc.lock), JDK selection.
# Values already present in the environment win over poc.lock.

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
while IFS= read -r _line; do
  case "$_line" in ''|'#'*) continue ;; esac
  _key="${_line%%=*}"
  [ -n "${!_key:-}" ] || eval "export $_line"
done < "$ROOT/poc.lock"
unset _line _key

WORK="${POC_WORK_DIR:-$ROOT/work}"   # clones and raw run output (git-ignored)
RAW="$WORK/raw"
RESULTS="$ROOT/results"              # reports (kept in git) and compact per-run output (git-ignored)
export ROOT WORK RAW RESULTS

die() { echo "ERROR: $*" >&2; exit "${2:-1}"; }

java_major() { "$1/bin/java" -version 2>&1 | sed -nE '1s/.*version "([0-9]+).*/\1/p'; }

# Pick a JDK of the pinned major version: POC_JAVA_HOME, then JAVA_HOME, then common install locations.
select_jdk() {
  local c
  for c in "${POC_JAVA_HOME:-}" "${JAVA_HOME:-}" \
           "/usr/lib/jvm/java-$JDK_MAJOR-openjdk-amd64" "/usr/lib/jvm/java-$JDK_MAJOR-openjdk-arm64" \
           "/usr/lib/jvm/java-$JDK_MAJOR-openjdk" "/usr/lib/jvm/temurin-$JDK_MAJOR-jdk" \
           "$(/usr/libexec/java_home -v "$JDK_MAJOR" 2>/dev/null)"; do
    if [ -n "$c" ] && [ -x "$c/bin/java" ] && [ "$(java_major "$c")" = "$JDK_MAJOR" ]; then
      export JAVA_HOME="$c" PATH="$c/bin:$PATH"; return 0
    fi
  done
  die "JDK $JDK_MAJOR not found. Set POC_JAVA_HOME to a JDK $JDK_MAJOR installation."
}

# Prints "folder ref" per configured SDR line.
sdr_lines() { local p; for p in $SDR_LINES; do echo "${p%%=*} ${p#*=}"; done; }
# Prints the patch file configured for a line (empty if the line runs from unmodified SDR sources).
sdr_patch() { local p; for p in ${SDR_PATCHES:-}; do [ "${p%%=*}" = "$1" ] && echo "${p#*=}"; done; return 0; }
# Number of tracked files modified in an SDR checkout, in total and outside src/test/.
sdr_modified() { git -C "$1" status --porcelain --untracked-files=no | wc -l | tr -d ' '; }
sdr_modified_outside_tests() { git -C "$1" status --porcelain --untracked-files=no | grep -v -E '^.. src/test/' | wc -l | tr -d ' '; }
sdr_ref() { local p; for p in $SDR_LINES; do [ "${p%%=*}" = "$1" ] && { echo "${p#*=}"; return 0; }; done; return 1; }
# A ref is a tag, a branch, or branch@commit. Branch or tag part, commit part (empty if not pinned), and
# the short form used in reports (branch@first 12 characters of the commit).
ref_name() { echo "${1%%@*}"; }
ref_commit() { case "$1" in *@*) echo "${1#*@}" ;; esac; }
ref_label() { local c; c="$(ref_commit "$1")"; [ -n "$c" ] && echo "$(ref_name "$1")@${c:0:12}" || echo "$1"; }
# Project version of an SDR checkout (first <version> element of its pom.xml).
sdr_version() { sed -nE '0,/<version>/s/.*<version>([^<]+)<\/version>.*/\1/p' "$1/pom.xml"; }

# Replace machine-specific paths before anything is written to results/.
scrub() { sed -e "s#$WORK#<work>#g" -e "s#$ROOT#<repo>#g" -e "s#$HOME#~#g"; }

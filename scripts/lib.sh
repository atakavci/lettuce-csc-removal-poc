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
RESULTS="$ROOT/results"              # compact, committed results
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
sdr_ref() { local p; for p in $SDR_LINES; do [ "${p%%=*}" = "$1" ] && { echo "${p#*=}"; return 0; }; done; return 1; }

# Replace machine-specific paths before anything is written to results/.
scrub() { sed -e "s#$WORK#<work>#g" -e "s#$ROOT#<repo>#g" -e "s#$HOME#~#g"; }

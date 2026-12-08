#!/usr/bin/env bash
# One-time preparation:
#   1. clone Lettuce at the pinned ref into work/lettuce
#   2. build + install the untrimmed jar as $BASELINE_VERSION
#   3. apply the removal set (trim.sh), build + install the jar as $TRIMMED_VERSION
#   4. clone every SDR line into work/<folder>
# Both jars go to the default local Maven repository (~/.m2) only. Nothing is committed or published.
#
# usage: setup.sh            (set SKIP_LETTUCE_BUILD=1 to only (re)clone the SDR lines)
set -euo pipefail
. "$(dirname "$0")/lib.sh"
select_jdk
mkdir -p "$WORK" "$RAW/lettuce" "$RESULTS/lettuce"
L="$WORK/lettuce"
M2="${POC_M2_REPO:-$HOME/.m2/repository}/io/lettuce/lettuce-core"

set_version() { # first <version> element of the pom is the project version
  sed -i.bak -E "0,/<version>[^<]+<\/version>/s//<version>$1<\/version>/" "$L/pom.xml" && rm -f "$L/pom.xml.bak"
}
install_jar() { # <version> <log name>
  set_version "$1"
  (cd "$L" && ./mvnw -B -ntp -DskipTests clean install) > "$RAW/lettuce/$2" 2>&1 \
    || die "Lettuce build for $1 failed, see $RAW/lettuce/$2"
  [ -f "$M2/$1/lettuce-core-$1.jar" ] || die "jar for $1 was not installed"
}
entries() { unzip -v "$1" | awk 'NR>3 && NF==8 {print $7, $8}' | sort -k2; }

if [ "${SKIP_LETTUCE_BUILD:-0}" != 1 ]; then
  # --- 1. Lettuce checkout ----------------------------------------------------
  [ -d "$L/.git" ] || git clone -q "$LETTUCE_REPO" "$L"
  git -C "$L" fetch -q origin
  sha="$(git -C "$L" rev-parse -q --verify "origin/$LETTUCE_REF^{commit}" 2>/dev/null \
        || git -C "$L" rev-parse -q --verify "$LETTUCE_REF^{commit}")" || die "cannot resolve LETTUCE_REF=$LETTUCE_REF"
  # work/lettuce is the POC's own scratch clone: discard earlier trims/version edits.
  git -C "$L" reset -q --hard
  git -C "$L" checkout -q --detach "$sha"
  base_version="$(sed -nE '0,/<version>/s/.*<version>([^<]+)<\/version>.*/\1/p' "$L/pom.xml")"
  echo "Lettuce $sha (version $base_version)"

  # --- 2. baseline ------------------------------------------------------------
  echo "building $BASELINE_VERSION ..."
  install_jar "$BASELINE_VERSION" baseline-install.log
  git -C "$L" checkout -q -- pom.xml

  # --- 3. trimmed -------------------------------------------------------------
  "$ROOT/scripts/trim.sh" "$L" | tee "$RAW/lettuce/trim.out"
  git -C "$L" diff HEAD -- . ':!pom.xml' > "$WORK/trimmed.generated.patch"
  if [ -f "$ROOT/lettuce/trimmed.patch" ] && cmp -s "$WORK/trimmed.generated.patch" "$ROOT/lettuce/trimmed.patch"; then
    patch_state="identical to lettuce/trimmed.patch"
  else
    patch_state="DIFFERS from lettuce/trimmed.patch (expected when LETTUCE_REF is not the pinned commit); see work/trimmed.generated.patch"
  fi
  echo "building $TRIMMED_VERSION ..."
  install_jar "$TRIMMED_VERSION" trimmed-install.log

  # --- record what was built ----------------------------------------------------
  B="$M2/$BASELINE_VERSION/lettuce-core-$BASELINE_VERSION.jar"; T="$M2/$TRIMMED_VERSION/lettuce-core-$TRIMMED_VERSION.jar"
  {
    echo "lettuce_repo=$LETTUCE_REPO"
    echo "lettuce_sha=$sha"
    echo "lettuce_base_version=$base_version"
    echo "jdk=$(java -version 2>&1 | head -1)"
    echo "build_command=./mvnw -B -ntp -DskipTests clean install"
    echo "baseline=$BASELINE_VERSION classes=$(unzip -l "$B" | grep -c '\.class$') caching_entries=$(unzip -l "$B" | grep -c 'support/caching/.*\.class$')"
    echo "trimmed=$TRIMMED_VERSION classes=$(unzip -l "$T" | grep -c '\.class$') caching_entries=$(unzip -l "$T" | grep -c 'support/caching/.*\.class$')"
    echo "generated_patch=$patch_state"
  } | scrub > "$RESULTS/lettuce/build-info.txt"
  {
    echo "# Entry-by-entry diff (CRC-32 + name) of the two installed jars: '<' baseline only, '>' trimmed only."
    echo "# Anything other than the removed classes and version-carrying metadata would be a surprise."
    diff <(entries "$B") <(entries "$T") || true
  } > "$RESULTS/lettuce/jar-diff.txt"
  cat "$RESULTS/lettuce/build-info.txt"
fi

# --- 4. SDR lines ---------------------------------------------------------------
sdr_lines | while read -r folder ref; do
  d="$WORK/$folder"
  if [ ! -d "$d/.git" ]; then
    commit="$(ref_commit "$ref")"
    if [ -n "$commit" ]; then
      # branch@commit: fetch exactly that commit
      git init -q "$d" && git -C "$d" remote add origin "$SDR_REPO"
      git -C "$d" fetch -q --depth 1 origin "$commit" || die "cannot fetch commit $commit for $folder"
      git -C "$d" -c advice.detachedHead=false checkout -q FETCH_HEAD
    else
      git clone -q -c advice.detachedHead=false --depth 1 --branch "$ref" "$SDR_REPO" "$d"
    fi
  fi
  patch="$(sdr_patch "$folder")"; extra=""
  if [ -n "$patch" ]; then
    # patched line: test sources only, never production sources or the build
    [ -f "$ROOT/$patch" ] || die "patch $patch for $folder not found"
    outside="$(grep -E '^(---|\+\+\+) [ab]/' "$ROOT/$patch" | grep -v -E '^(---|\+\+\+) [ab]/src/test/' || true)"
    [ -z "$outside" ] || die "$patch touches files outside src/test/: $outside"
    git -C "$d" checkout -q -- .
    git -C "$d" apply "$ROOT/$patch" || die "$patch does not apply to $folder ($ref)"
    [ "$(sdr_modified_outside_tests "$d")" = 0 ] || die "$folder has modifications outside src/test/"
    extra=" patch=$patch patched_test_files=$(sdr_modified "$d") modified_outside_src_test=0"
  else
    [ "$(sdr_modified "$d")" = 0 ] || die "$folder has local modifications; SDR source must stay untouched"
  fi
  version="$(sdr_version "$d")"
  case "$version" in *-SNAPSHOT)
    # A snapshot build: let Maven download its Spring Data snapshot dependencies now, so that a missing
    # repository shows up here and not in the middle of the runs.
    mkdir -p "$RAW/setup"
    (cd "$d" && ./mvnw -B -ntp dependency:tree -Dincludes=org.springframework.data) > "$RAW/setup/$folder.resolve.log" 2>&1 \
      || die "$folder ($version) is a snapshot build and its dependencies could not be resolved, see $RAW/setup/$folder.resolve.log.
       Snapshot builds need https://repo.spring.io/snapshot. If that host is not reachable, remove $folder from SDR_LINES in poc.lock."
    ;;
  esac
  echo "$folder ref=$(ref_label "$ref") sha=$(git -C "$d" rev-parse HEAD) version=$version pinned_lettuce=$(sed -nE 's/.*<lettuce>([^<$]+)<\/lettuce>.*/\1/p' "$d/pom.xml" | head -1)$extra"
done | tee "$RESULTS/sdr-lines.txt"
echo "setup done"

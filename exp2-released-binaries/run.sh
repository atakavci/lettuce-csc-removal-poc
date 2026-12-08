#!/usr/bin/env bash
# Experiment 2: released Spring Data Redis binaries with a swapped Lettuce jar.
#
# For every SDR release in lines.conf:
#   1. compile the application once, against the released SDR binary and the Lettuce version it pins
#   2. run the same compiled classes four times on a fresh Redis, changing only the Lettuce jar on the
#      classpath:  pinned (control) | baseline-run1 | baseline-run2 (flaky detection) | trimmed
# Then write the comparison per release and the summary (report.py).
#
# usage: run.sh [sdr-version ...]        (default: every release in lines.conf)
# needs: the two Lettuce jars in ~/.m2 (`make setup` in the repository root), Docker, JDK 17, Maven
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
. "$HERE/../scripts/lib.sh"
select_jdk
RAW="$WORK/exp2"; RES="$HERE/results"
MVN="$(command -v mvn || true)"; [ -n "$MVN" ] || MVN="$WORK/lettuce/mvnw"
[ -x "$MVN" ] || die "Maven not found (neither mvn on the PATH nor $WORK/lettuce/mvnw)"
M2="${POC_M2_REPO:-$HOME/.m2/repository}/io/lettuce/lettuce-core"
for v in "$BASELINE_VERSION" "$TRIMMED_VERSION"; do
  [ -f "$M2/$v/lettuce-core-$v.jar" ] || die "lettuce-core $v is not installed; run 'make setup' in the repository root first"
done
compose() { REDIS_IMAGE="$REDIS_IMAGE" docker compose -f "$HERE/docker/docker-compose.yml" "$@"; }
log() { echo "$(date -u +%H:%M:%SZ) $*"; }
WANTED=("$@")

grep -v '^#' "$HERE/lines.conf" | while read -r sdr pinned reactor pool; do
  [ -n "$sdr" ] || continue
  if [ ${#WANTED[@]} -gt 0 ] && ! printf '%s\n' "${WANTED[@]}" | grep -qx "$sdr"; then continue; fi
  props=(-Dsdr.version="$sdr" -Dreactor.bom.version="$reactor" -Dpool.version="$pool")
  mkdir -p "$RAW/sdr-$sdr"; rm -rf "$RES/sdr-$sdr"

  # 1. compile once, as an application built for this SDR release would be
  log "SDR $sdr: compiling the application against spring-data-redis $sdr + lettuce-core $pinned"
  "$MVN" -B -ntp -q -f "$HERE/app/pom.xml" "${props[@]}" -Dlettuce.version="$pinned" clean compile \
    > "$RAW/sdr-$sdr/compile.log" 2>&1 < /dev/null || die "the application does not compile against SDR $sdr, see $RAW/sdr-$sdr/compile.log" 90
  classes="$HERE/app/target/sdr-$sdr/classes"

  for spec in "pinned:$pinned" "baseline-run1:$BASELINE_VERSION" "baseline-run2:$BASELINE_VERSION" "trimmed:$TRIMMED_VERSION"; do
    name="${spec%%:*}"; lettuce="${spec#*:}"
    out="$RES/sdr-$sdr/$name"; raw="$RAW/sdr-$sdr/$name"
    rm -rf "$raw"; mkdir -p "$out" "$raw"

    # 2. the run-time classpath: same SDR binary, this Lettuce jar (and whatever that Lettuce pulls in)
    "$MVN" -B -ntp -q -f "$HERE/app/pom.xml" "${props[@]}" -Dlettuce.version="$lettuce" \
      dependency:build-classpath -Dmdep.outputFile="$raw/classpath.txt" > "$raw/classpath.log" 2>&1 < /dev/null \
      || die "cannot resolve the classpath for SDR $sdr with lettuce-core $lettuce, see $raw/classpath.log" 90
    cp="$(cat "$raw/classpath.txt")"
    case "$cp" in *"lettuce-core-$lettuce.jar"*) ;; *) die "lettuce-core-$lettuce.jar is not on the classpath" 90 ;; esac
    case "$cp" in *"spring-data-redis-$sdr.jar"*) ;; *) die "spring-data-redis-$sdr.jar is not on the classpath" 90 ;; esac
    [ "$(tr ':' '\n' < "$raw/classpath.txt" | grep -c '/lettuce-core-')" = 1 ] || die "more than one lettuce-core jar on the classpath" 90
    tr ':' '\n' < "$raw/classpath.txt" | sed 's#.*/##' | sort > "$out/classpath.txt"

    # 3. fresh Redis endpoints
    compose down -v --remove-orphans > "$raw/redis-env.log" 2>&1
    compose up -d --wait >> "$raw/redis-env.log" 2>&1 || { tail -5 "$raw/redis-env.log"; die "Redis did not start (are ports 6390-6392, 7390-7393, 26390 free?)" 91; }
    redis_version="$(docker exec sbe-redis redis-cli -p 6390 info server | tr -d '\r' | sed -n 's/^redis_version://p')"

    # 4. run the same compiled application
    java -cp "$classes:$cp" poc.Main "$out/results.tsv" > "$raw/app.log" 2>&1 < /dev/null
    rc=$?
    compose down -v --remove-orphans >> "$raw/redis-env.log" 2>&1
    {
      echo "sdr=$sdr variant=$name lettuce=$lettuce"
      echo "application_compiled_against=spring-data-redis-$sdr + lettuce-core-$pinned"
      echo "redis_image=$REDIS_IMAGE redis_version=$redis_version"
      echo "jdk=$(java -version 2>&1 | head -1)"
      echo "application_exit=$rc"
    } > "$out/run-info.txt"
    [ $rc -eq 0 ] && [ -s "$out/results.tsv" ] || { tail -20 "$raw/app.log"; die "the application did not complete for SDR $sdr / $name, see $raw/app.log" 92; }
    log "SDR $sdr $name ($lettuce): $(cut -f2 "$out/results.tsv" | grep -v '^info$' | sort | uniq -c | tr -s ' \n' ' ')"
  done
done || exit $?
python3 "$HERE/report.py"

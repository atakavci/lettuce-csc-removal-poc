#!/usr/bin/env bash
# For every SDR line: baseline-run1, baseline-run2 (flaky detection), trimmed-run, then the
# coverage check and the verdict. Stops the whole chain on an environmental failure.
#
# usage: run-all.sh [sdr-folder ...]     (default: every line in poc.lock)
set -uo pipefail
. "$(dirname "$0")/lib.sh"
LINES=("$@"); [ ${#LINES[@]} -gt 0 ] || mapfile -t LINES < <(sdr_lines | cut -d' ' -f1)
mkdir -p "$RAW"; P="$RAW/progress.log"
log() { echo "$(date -u +%H:%M:%SZ) $*" | tee -a "$P"; }

for line in "${LINES[@]}"; do
  sdr_ref "$line" > /dev/null || die "$line is not listed in SDR_LINES (poc.lock)"
  for spec in "baseline-run1:$BASELINE_VERSION" "baseline-run2:$BASELINE_VERSION" "trimmed-run:$TRIMMED_VERSION"; do
    run="${spec%%:*}"; ver="${spec##*:}"
    log "START $line $run $ver"
    "$ROOT/scripts/run-sdr.sh" "$line" "$run" "$ver" > "$RAW/$line.$run.runner.out" 2>&1
    rc=$?
    log "END   $line $run exit=$rc $(tail -1 "$RAW/$line.$run.runner.out" | cut -c1-200)"
    if [ $rc -ge 90 ]; then log "ABORT environmental failure (exit $rc) in $line $run, see $RAW/$line.$run.runner.out"; exit $rc; fi
  done
  python3 "$ROOT/scripts/coverage.py" "$line"
  python3 "$ROOT/scripts/compare.py" "$line"
done
python3 "$ROOT/scripts/summary.py"
log "ALL DONE"

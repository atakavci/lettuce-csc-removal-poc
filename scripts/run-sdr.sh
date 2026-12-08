#!/usr/bin/env bash
# One SDR test run against one Lettuce version, on a fresh Redis environment.
#
# usage: run-sdr.sh <sdr-folder> <run-name> <lettuce-version>
#   e.g. run-sdr.sh sdr-4.2.x baseline-run1 8.0.0-BASELINE
#
# - SDR source is never modified; only -Dlettuce=<version> is passed.
# - Redis comes from SDR's own docker-compose setup with the image pinned to $REDIS_IMAGE for every
#   line. A line without a compose file (3.5.x) uses the one from $COMPOSE_FALLBACK_LINE.
# - Redis is torn down (volumes included) before and after every run.
# - Raw output (build log, surefire reports, container logs) goes to work/raw/<line>/<run>/,
#   the compact path-free extract to results/<line>/<run>/.
#
# exit: 0 build ok | 1 compile or test failure (a result) | 90-93 environmental failure (stop)
set -uo pipefail
. "$(dirname "$0")/lib.sh"
select_jdk

LINE="${1:?sdr folder}"; RUN="${2:?run name}"; LETTUCE="${3:?lettuce version}"
SDR="$WORK/$LINE"
[ -d "$SDR/.git" ] || die "$SDR is missing; run scripts/setup.sh first" 90
OUT="$RAW/$LINE/$RUN"; RES="$RESULTS/$LINE/$RUN"

COMPOSE_SRC="$SDR"
[ -f "$SDR/src/test/resources/docker-env/docker-compose.yml" ] || COMPOSE_SRC="$WORK/$COMPOSE_FALLBACK_LINE"
COMPOSE_FILE="$COMPOSE_SRC/src/test/resources/docker-env/docker-compose.yml"
[ -f "$COMPOSE_FILE" ] || die "no docker-compose.yml for $LINE (looked in $COMPOSE_SRC)" 90
export IMAGE="$REDIS_IMAGE"       # variable names used by SDR's compose file
export WORK_DIR="$SDR/work"       # SDR tests expect the unix socket at <sdr>/work/redis-6379.sock
compose() { docker compose -f "$COMPOSE_FILE" "$@"; }

rm -rf "$OUT" "$RES"; mkdir -p "$OUT" "$RES" "$WORK_DIR"
info() { echo "$*" >> "$OUT/run-info.txt"; }
finish() { # copy the compact files to results/ and exit
  scrub < "$OUT/run-info.txt" > "$RES/run-info.txt"
  [ -f "$OUT/preflight.txt" ] && cp "$OUT/preflight.txt" "$RES/preflight.txt"
  [ -f "$OUT/dependency-tree.txt" ] && grep -E "io\.lettuce|BUILD" "$OUT/dependency-tree.txt" | scrub > "$RES/dependency-tree.txt"
  exit "$1"
}

info "line=$LINE run=$RUN lettuce=$LETTUCE redis_image=$REDIS_IMAGE"
info "sdr_ref=$(sdr_ref "$LINE") sdr_sha=$(git -C "$SDR" rev-parse HEAD) sdr_modified_files=$(git -C "$SDR" status --porcelain --untracked-files=no | wc -l | tr -d ' ')"
info "sdr_pinned_lettuce=$(sed -nE 's/.*<lettuce>([^<$]+)<\/lettuce>.*/\1/p' "$SDR/pom.xml" | head -1)"
info "compose_file=${COMPOSE_FILE#$WORK/}"
info "jdk=$(java -version 2>&1 | head -1)"
info "started=$(date -u +%Y-%m-%dT%H:%M:%SZ)"

# --- fresh Redis ---------------------------------------------------------------
compose down -v --remove-orphans > "$OUT/redis-env.log" 2>&1
rm -f "$WORK_DIR"/*.sock
if ! compose up -d --wait redis-master redis-auth redis-cluster >> "$OUT/redis-env.log" 2>&1; then
  info "ENV_FAIL=redis did not start (docker compose up failed; are the ports free?)"; tail -5 "$OUT/redis-env.log"; finish 90
fi
compose up -d sentinel-init cluster-init >> "$OUT/redis-env.log" 2>&1
sleep 8

# --- preflight: the hosts, ports and topology SDR's tests expect ---------------------
pf="$OUT/preflight.txt"; ok=1; : > "$pf"
chk() { if [ "$2" = "$3" ]; then echo "OK   $1 = $3" >> "$pf"; else echo "FAIL $1 expected '$2' got '$3'" >> "$pf"; ok=0; fi; }
rc() { docker exec "$@" 2>/dev/null | tr -d '\r'; }
for p in 6379 6380 6381; do chk "standalone $p PING" PONG "$(rc redis-master redis-cli -p $p ping)"; done
chk "replicas of 6379" 2 "$(rc redis-master redis-cli -p 6379 info replication | sed -n 's/^connected_slaves://p')"
for p in 26379 26380 26381; do
  chk "sentinel $p mymaster" "127.0.0.1:6379" "$(rc redis-master redis-cli -p $p sentinel get-master-addr-by-name mymaster | paste -sd: -)"
done
chk "auth 6382 PING" PONG "$(rc redis-auth redis-cli -p 6382 -a foobared --no-auth-warning ping)"
for p in 7379 7380 7381 7382; do chk "cluster $p PING" PONG "$(rc redis-cluster redis-cli -p $p ping)"; done
st=""; kn=""
for _ in $(seq 1 20); do
  st="$(rc redis-cluster redis-cli -p 7379 cluster info | sed -n 's/^cluster_state://p')"
  kn="$(rc redis-cluster redis-cli -p 7379 cluster info | sed -n 's/^cluster_known_nodes://p')"
  [ "$st" = ok ] && [ "$kn" = 4 ] && break; sleep 2
done
chk "cluster_state" ok "$st"; chk "cluster_known_nodes" 4 "$kn"
for p in 6379 6382 7379 26379; do
  (exec 3<>/dev/tcp/127.0.0.1/$p) 2>/dev/null && r=open || r=closed; chk "host tcp 127.0.0.1:$p" open "$r"
done
[ -S "$WORK_DIR/redis-6379.sock" ] && r=present || r=missing; chk "unix socket work/redis-6379.sock" present "$r"
echo "redis_version=$(rc redis-master redis-cli -p 6379 info server | sed -n 's/^redis_version://p')" >> "$pf"
if [ $ok -ne 1 ]; then
  info "ENV_FAIL=preflight failed"; cat "$pf"; compose down -v --remove-orphans >> "$OUT/redis-env.log" 2>&1; finish 91
fi

# --- classpath check -----------------------------------------------------------------
cd "$SDR"
./mvnw -B -ntp dependency:tree -Dlettuce="$LETTUCE" -Dincludes=io.lettuce > "$OUT/dependency-tree.txt" 2>&1
if ! grep -q "io.lettuce:lettuce-core:jar:$LETTUCE:" "$OUT/dependency-tree.txt"; then
  info "ENV_FAIL=lettuce-core $LETTUCE is not on the classpath (is it installed? run scripts/setup.sh)"
  tail -20 "$OUT/dependency-tree.txt"; compose down -v --remove-orphans >> "$OUT/redis-env.log" 2>&1; finish 92
fi
info "classpath=$(grep -o "io.lettuce:lettuce-core:[^ ]*" "$OUT/dependency-tree.txt" | head -1)"
info "override_method=-Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)"

# --- the run: SDR's own \`make test\` command plus the Lettuce override -------------------
# -Djavadoc.offline-links.skip=true: the ci profile otherwise unpacks lettuce-core's javadoc jar to
# link SDR's javadoc; the locally installed jars have none. No effect on compilation or tests.
MVN_ARGS=(-B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Dlettuce="$LETTUCE")
info "command=./mvnw ${MVN_ARGS[*]}"
./mvnw "${MVN_ARGS[@]}" > "$OUT/build.log" 2>&1
rc_mvn=$?
info "maven_exit=$rc_mvn"
[ -d target/surefire-reports ] && cp -r target/surefire-reports "$OUT/surefire-reports"
compose logs --no-color > "$OUT/redis-containers.log" 2>&1

# --- teardown + extract ----------------------------------------------------------------
compose down -v --remove-orphans >> "$OUT/redis-env.log" 2>&1
rm -f "$WORK_DIR"/*.sock
info "sdr_modified_files_after=$(git -C "$SDR" status --porcelain --untracked-files=no | wc -l | tr -d ' ')"
info "finished=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
stage="$(python3 "$ROOT/scripts/extract.py" "$OUT" "$RES" "$SDR")"
echo "$LINE $RUN: $(tr '\n' ' ' < "$RES/build-status.txt")"
if [ "$stage" = other ]; then
  info "ENV_FAIL=build failed outside compilation and tests ($(sed -n 's/^failed_goal=//p' "$RES/build-status.txt"))"; finish 93
fi
[ $rc_mvn -eq 0 ] && finish 0 || finish 1

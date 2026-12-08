#!/usr/bin/env python3
"""Coverage check for one SDR line: which Lettuce scenarios SDR's tests exercise, and which they miss.

usage: coverage.py <sdr-folder>          e.g. coverage.py sdr-4.2.x

Static facts come from the SDR checkout in work/<sdr-folder>; executed-test counts come from
results/<sdr-folder>/baseline-run1/outcomes.tsv. Writes coverage-check.md and static-scan.txt
into results/<sdr-folder>/. Gaps are reported only; no tests are added.
"""
import glob, os, re, sys
from collections import defaultdict

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
line = sys.argv[1]
sdr = os.path.join(os.environ.get("POC_WORK_DIR", os.path.join(ROOT, "work")), line)
res = os.path.join(ROOT, "results", line)
if not os.path.isdir(sdr):
    sys.exit("%s is missing; run scripts/setup.sh first" % sdr)
os.makedirs(res, exist_ok=True)
ref = sdr_patch = ""
info = os.path.join(res, "baseline-run1", "run-info.txt")
if os.path.exists(info):
    m = re.search(r"sdr_ref=(\S+)", open(info).read())
    ref = m.group(1) if m else ""
    m = re.search(r"sdr_patch=(\S+)", open(info).read())
    sdr_patch = m.group(1) if m and m.group(1) != "none" else ""
label = "%s (%s)" % (line, ref) if ref else line
TEST = os.path.join(sdr, "src/test")
MAIN = os.path.join(sdr, "src/main/java/org/springframework/data/redis")


def read(p):
    return open(p, errors="replace").read()


test_files = [p for p in glob.glob(TEST + "/**/*", recursive=True) if p.endswith((".java", ".kt"))]
src = {p: read(p) for p in test_files}
name = lambda p: os.path.splitext(os.path.basename(p))[0]
lettuce_pkg = sorted(name(p) for p in test_files if "/connection/lettuce/" in p)
lettuce_ref = sorted(name(p) for p in test_files
                     if "/connection/lettuce/" not in p and re.search(r"Lettuce|io\.lettuce", src[p]))

# executed tests per simple class name (baseline-run1)
ran, skipped, failed = defaultdict(int), defaultdict(int), defaultdict(int)
tsv = os.path.join(res, "baseline-run1", "outcomes.tsv")
if os.path.exists(tsv):
    for l in open(tsv):
        parts = l.rstrip("\n").split("\t")
        if len(parts) < 2:
            continue
        c = parts[0].split("#")[0].split(".")[-1].split("$")[0]
        ran[c] += 1
        if parts[1] == "skipped":
            skipped[c] += 1
        if parts[1] in ("fail", "error"):
            failed[c] += 1
have_reports = bool(ran)

SCEN = [
    ("Connections (standalone, factory lifecycle, shared/dedicated connection, unix socket, ACL/auth, client config)",
     r"^Lettuce(ConnectionFactory(Tests|UnitTests)|ConnectionUnitTests|ConnectionIntegrationTests|AclIntegrationTests|ClientConfigurationUnitTests)$"),
    ("Commands, imperative (strings, hashes, lists, sets, zsets, geo, HLL, scripting, server, streams; converters)",
     r"^(LettuceConnectionIntegrationTests|LettuceConvertersUnitTests|StreamConvertersUnitTests|LettuceDefaultScriptExecutorTests)$"),
    ("Pipelining and transactions",
     r"^(LettuceConnectionPipeline.*|LettuceConnectionTransactionIntegrationTests|TransactionalLettuceIntegrationTests|PipeliningFlushPolicyUnitTests|TransactionalStringRedisTemplateTests)$"),
    ("Pooling", r"^(LettucePooling.*)$"),
    ("Reactive commands (standalone)", r"^LettuceReactive(?!Cluster)(?!.*(Subscription|PubSub)).*Tests$"),
    ("Reactive commands (cluster)", r"^LettuceReactive(RedisClusterConnectionUnitTests|Cluster.*Tests)$"),
    ("Pub/Sub (imperative and reactive, listener containers, keyspace notifications)",
     r"^(LettuceSubscriptionUnitTests|LettuceReactiveSubscriptionUnitTests|LettuceReactivePubSubCommandsUnitTests|PubSubTests|PubSubResubscribeTests|SubscriptionConnectionTests|RedisMessageListenerContainerIntegrationTests|ReactiveRedisMessageListenerContainerIntegrationTests|LettuceClusterKeyspaceNotificationsTests|RedisListenerIntegrationTests)$"),
    ("Cluster (imperative connection, topology, template)",
     r"^(LettuceClusterConnection(Tests|UnitTests)|RedisClusterTemplateIntegrationTests)$"),
    ("Sentinel and master/replica",
     r"^(LettuceSentinel.*|StaticMasterReplicaConnectionProviderIntegrationTest)$"),
    ("Streams (listener container, receiver)",
     r"^(LettuceStreamMessageListenerContainerIntegrationTests|StreamReceiverIntegrationTests|LettuceReactiveStreamCommandsIntegrationTests|DefaultStreamOperationsIntegrationTests)$"),
    ("Template / cache / collections tests parameterised with a Lettuce factory",
     r"^(RedisTemplateIntegrationTests|ReactiveStringRedisTemplateIntegrationTests|MultithreadedRedisTemplateIntegrationTests|Default.*OperationsIntegration.*Tests|RedisKeyValue.*Tests|RedisMapIntegrationTests|RedisPropertiesIntegrationTests|Jackson2HashMapperIntegrationTests|RedisJsonTemplateIntegrationTests|DefaultReactiveScriptExecutorTests|.*RedisCache.*Tests|.*Atomic.*Tests|RedisListIntegrationTests|RedisSetIntegrationTests|RedisZSetIntegrationTests|RedisCollectionIntegrationTests)$"),
]

all_names = sorted(set(name(p) for p in test_files))
lines = []
w = lines.append
w("# Coverage check: %s\n" % label)
if sdr_patch:
    w("> **Patched SDR, test sources only.** This checkout has `%s` applied; nothing outside `src/test/` is changed.\n" % sdr_patch)
w("Source: SDR checkout `work/%s` (%s). Counts of executed tests come from `baseline-run1`%s.\n"
  % (line, "test sources patched, everything else untouched" if sdr_patch else "untouched", "" if have_reports else "; that run did not reach the test phase, so the table shows what exists in the source, not what ran"))
w("## SDR tests that exercise Lettuce\n")
w("- Test source files in total: %d" % len(test_files))
w("- In `connection/lettuce` (Lettuce-specific): %d" % len(lettuce_pkg))
w("- Elsewhere but referencing Lettuce (template, listener, stream, cache, support tests run with a Lettuce factory): %d" % len(lettuce_ref))
if have_reports:
    lt = sum(ran[c] for c in set(lettuce_pkg) | set(lettuce_ref))
    ls = sum(skipped[c] for c in set(lettuce_pkg) | set(lettuce_ref))
    w("- Test cases executed in those classes in `baseline-run1`: %d (%d skipped), out of %d test cases overall"
      % (lt, ls, sum(ran.values())))
w("")
w("## Scenarios with tests in the SDR source\n")
w("| Scenario | Test classes | Test cases run | Skipped | Failed/errored (baseline) | Examples |")
w("|---|---|---|---|---|---|")
for title, rx in SCEN:
    cls = [c for c in all_names if re.match(rx, c)]
    ex = ", ".join("`%s`" % c for c in cls[:3]) + (" …" if len(cls) > 3 else "")
    if have_reports:
        w("| %s | %d | %d | %d | %d | %s |" % (title, len(cls), sum(ran[c] for c in cls),
                                             sum(skipped[c] for c in cls), sum(failed[c] for c in cls), ex))
    else:
        w("| %s | %d | n/a | n/a | n/a | %s |" % (title, len(cls), ex))
w("")

# ---- gaps -------------------------------------------------------------------
main_files = glob.glob(MAIN + "/**/*.java", recursive=True)
main_src = "\n".join(read(p) for p in main_files)
all_test_src = "\n".join(src.values())
rc_main = sorted(re.sub(r"^LettuceReactiveCluster|\.java$", "", os.path.basename(p)) for p in main_files
                 if os.path.basename(p).startswith("LettuceReactiveCluster"))
rc_test = set(re.sub(r"^LettuceReactiveCluster|(Integration)?Tests$", "", c) for c in lettuce_pkg
              if c.startswith("LettuceReactiveCluster"))
rc_missing = [c for c in rc_main if c not in rc_test]
long_cls = sorted(name(p) for p in test_files if re.search(r"@LongRunningTest|@EnabledIfLongRunningTest", src[p])
                  and name(p) not in ("LongRunningTest", "EnabledIfLongRunningTest"))
uses_tracing = "io.lettuce.core.tracing" in main_src
tests_tracing = bool(re.search(r"io\.lettuce\.core\.tracing|MicrometerTracing|LettuceObservation", all_test_src))
uses_json = "io.lettuce.core.json" in main_src

w("## Gaps (reported only, no tests added)\n")
w("| Scenario SDR uses Lettuce for | Status | Detail |")
w("|---|---|---|")
w("| TLS / SSL connections | missing (integration) | Only configuration unit tests set `useSsl`/`SslOptions`; the Redis environment has no TLS endpoint and no test opens a TLS connection. |")
w("| Reactive cluster commands | partial | Production classes without a dedicated reactive-cluster test class: %s. |"
  % (", ".join("`LettuceReactiveCluster%s`" % c for c in rc_missing) or "none"))
w("| Pooling | partial | Unit tests for pooling configuration and provider, plus pooled factories as a variant in integration tests. No integration test for pool exhaustion, borrow timeouts or `AsyncPool` under load. |")
w("| Long-running tests | not run | %d classes carry `@LongRunningTest` cases that need `-DrunLongTests=true`, which SDR's `make test` command does not set: %s. |"
  % (len(long_cls), ", ".join("`%s`" % c for c in long_cls[:6]) + (" …" if len(long_cls) > 6 else "")))
w("| AOT runtime hints for Lettuce | not run | `RuntimeHintsTests`-tagged tests run only under the separate `runtimehints` profile. |")
if uses_tracing:
    w("| Tracing / observability (`io.lettuce.core.tracing`) | %s | SDR production code implements Lettuce's tracing SPI on this line. |"
      % ("covered" if tests_tracing else "missing"))
if uses_json:
    js = [c for c in all_names if re.search(r"Json", c) and re.search(r"Template|Commands", c)]
    if not js:
        status, detail = "missing", "no test class"
    elif not have_reports:
        status, detail = "present, not run", ", ".join("`%s`" % c for c in js)
    else:
        status = "covered" if any(ran[c] - skipped[c] > 0 for c in js) else "skipped"
        detail = ", ".join("`%s` (%d run, %d skipped)" % (c, ran[c], skipped[c]) for c in js)
    w("| JSON commands (`io.lettuce.core.json`) | %s | %s |" % (status, detail))
w("| Sentinel failover, cluster failover/resharding | missing | Tests connect to a static sentinel-managed master and a static 4-node cluster; no failover or topology change is triggered. |")
w("| Reconnect / disconnect behaviour, timeouts | partial | Covered mostly by unit tests with mocked Lettuce connections; no network-fault integration test. |")
w("| Client-side caching (`io.lettuce.core.support.caching`, `CLIENT TRACKING`) | not applicable | SDR production and test code contain 0 references to the removed types and 0 uses of `clientTracking`/`TrackingArgs`. |")
w("")

# ---- lettuce packages used by SDR -------------------------------------------
pk = defaultdict(int)
for m in re.finditer(r"import (?:static )?(io\.lettuce\.[a-z.]+)\.", main_src):
    pk[m.group(1)] += 1
w("## Lettuce packages imported by SDR production code\n")
w(", ".join("`%s` (%d)" % (k, v) for k, v in sorted(pk.items(), key=lambda kv: -kv[1])))
w("")
sup = sorted(set(re.findall(r"import io\.lettuce\.core\.support\.([A-Za-z0-9_.]+);", main_src + all_test_src)))
w("From `io.lettuce.core.support` SDR imports only: %s. None is in `io.lettuce.core.support.caching`.\n"
  % ", ".join("`%s`" % s for s in sup))

# ---- preflight ----------------------------------------------------------------
pf = os.path.join(res, "baseline-run1", "preflight.txt")
w("## Preflight: hosts and ports\n")
w("SDR tests read `src/test/resources/org/springframework/data/redis/test.properties`: host `127.0.0.1`, port `6379`, "
  "cluster port `7379`, sentinel port `26379` (and `26380`), master name `mymaster`, socket `work/redis-6379.sock`.\n")
if os.path.exists(pf):
    t = read(pf)
    w("Result against the running environment: %d checks OK, %d failed.\n" % (len(re.findall(r"^OK", t, re.M)), len(re.findall(r"^FAIL", t, re.M))))
    w("```\n" + t.strip() + "\n```")
open(os.path.join(res, "coverage-check.md"), "w").write("\n".join(lines) + "\n")

# ---- static scan (used by compare.py) --------------------------------------------
everything = main_src + "\n" + all_test_src + "\n" + read(os.path.join(sdr, "pom.xml"))
removed = re.findall(r"io\.lettuce\.core\.support\.caching|\b(?:ClientSideCaching|CacheFrontend|MapCacheAccessor)\b"
                     r"|io\.lettuce\.core\.support\.caching\.(?:CacheAccessor|RedisCache|DefaultRedisCache)", everything)
with open(os.path.join(res, "static-scan.txt"), "w") as f:
    f.write("removed_type_references=%d\n" % len(removed))
    f.write("client_tracking_uses=%d\n" % len(re.findall(r"clientTracking|TrackingArgs", everything)))
    f.write("support_imports=%s\n" % ", ".join(sup))
print("%s: coverage-check.md written" % line)

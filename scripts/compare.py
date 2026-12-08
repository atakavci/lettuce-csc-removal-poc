#!/usr/bin/env python3
"""Compare baseline-run1, baseline-run2 and trimmed-run of one SDR line and write its verdict.

usage: compare.py <sdr-folder>          e.g. compare.py sdr-4.2.x

Reads only the compact per-run files in results/<sdr-folder>/<run>/, which a local run writes (they are
not kept in git). Writes results/<sdr-folder>/verdict.md and verdict.json.

Verdict rules
  API break            trimmed has a compile error that baseline does not have
  pre-existing break   baseline and trimmed fail to compile with the same errors (the removal adds none);
                       no test ran, so behaviour could not be compared by test run
  behavior break       both compile; a test that is stable across both baseline runs has a different
                       outcome with the trimmed jar, and the failure points at the removed types
  difference to review both compile; stable tests differ, but nothing points at the removed types
  no impact            both compile and every stable test has the same outcome
"""
import json, os, re, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
line = sys.argv[1]
base = os.path.join(ROOT, "results", line)
RUNS = ["baseline-run1", "baseline-run2", "trimmed-run"]
REMOVED = re.compile(r"support[./]caching|ClientSideCaching|CacheFrontend|CacheAccessor|MapCacheAccessor|DefaultRedisCache|\bRedisCache\b")
LINKAGE = re.compile(r"NoClassDefFoundError|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError|IncompatibleClassChangeError|AbstractMethodError")


def kv(path):
    d = {}
    if os.path.exists(path):
        for l in open(path):
            if "=" in l:
                k, v = l.rstrip("\n").split("=", 1)
                d.setdefault(k, v)
    return d


def run_info(run):
    d = {}
    p = os.path.join(base, run, "run-info.txt")
    if os.path.exists(p):
        for l in open(p):
            for tok in re.findall(r"(\w+)=(\S+)", l.split("command=")[0]):
                d.setdefault(tok[0], tok[1])
            m = re.match(r"(command|classpath|jdk|override_method|ENV_FAIL)=(.*)", l.rstrip("\n"))
            if m:
                d[m.group(1)] = m.group(2)
    return d


def compile_errors(run, version):
    p = os.path.join(base, run, "compile-errors.txt")
    out = []
    if os.path.exists(p):
        for l in open(p):
            if l.strip():
                ref, _, msg = l.rstrip("\n").partition("\t")
                # the jar path carries the version name; neutralise it so runs compare
                out.append((ref.replace(version, "<lettuce-version>"), msg.replace(version, "<lettuce-version>")))
    return out


def outcomes(run):
    p = os.path.join(base, run, "outcomes.tsv")
    d = {}
    if os.path.exists(p):
        for l in open(p):
            parts = l.rstrip("\n").split("\t")
            if len(parts) >= 2:
                d[parts[0]] = (parts[1], parts[2] if len(parts) > 2 else "")
    return d


present = [r for r in RUNS if os.path.exists(os.path.join(base, r, "build-status.txt"))]
if len(present) < 3:
    sys.exit("incomplete: %s has only %s" % (line, present or "no runs"))

info = {r: run_info(r) for r in RUNS}
stat = {r: kv(os.path.join(base, r, "build-status.txt")) for r in RUNS}
cerr = {r: compile_errors(r, info[r].get("lettuce", "?")) for r in RUNS}
res = {r: outcomes(r) for r in RUNS}
scan = kv(os.path.join(base, "static-scan.txt"))

b1, b2, t = (set(cerr[r]) for r in RUNS)
base_err = b1 | b2
new_in_trimmed = sorted(t - base_err)
gone_in_trimmed = sorted(base_err - t)
compiles = {r: stat[r].get("stage") not in ("main-compile", "test-compile") for r in RUNS}

o1, o2, ot = (res[r] for r in RUNS)
ids = sorted(set(o1) | set(o2) | set(ot))
st = lambda d, i: d.get(i, ("absent", ""))[0]
flaky = [i for i in ids if st(o1, i) != st(o2, i)]
stable = [i for i in ids if st(o1, i) == st(o2, i)]
diffs = [i for i in stable if st(ot, i) != st(o1, i)]
pre = [i for i in stable if st(o1, i) in ("fail", "error") and st(ot, i) == st(o1, i)]
pointing = [i for i in diffs if REMOVED.search(ot.get(i, ("", ""))[1]) or
            (LINKAGE.search(ot.get(i, ("", ""))[1]) and REMOVED.search(ot.get(i, ("", ""))[1]))]

# ---- verdict ---------------------------------------------------------------------
if new_in_trimmed:
    verdict = "API break"
    what = "%s — %s" % new_in_trimmed[0]
elif not compiles["trimmed-run"] and not (compiles["baseline-run1"] and compiles["baseline-run2"]):
    verdict = "pre-existing break"
    e = sorted(t)[0] if t else ("", stat["trimmed-run"].get("failed_goal", ""))
    where = {"main-compile": "production sources do not compile", "test-compile": "test sources do not compile"}.get(
        stat["trimmed-run"].get("stage"), "does not compile")
    what = "%s: %d error(s), same set with baseline and trimmed; first: `%s` %s" % (where, len(t), e[0], e[1][:110])
elif not compiles["trimmed-run"]:
    verdict = "API break"
    what = "trimmed fails to compile at %s, baseline compiles" % stat["trimmed-run"].get("failed_goal", "?")
elif pointing:
    verdict = "behavior break"
    what = "`%s` — %s" % (pointing[0], ot[pointing[0]][1][:120])
elif diffs:
    verdict = "difference to review"
    what = "%d stable test(s) differ, none points at the removed types; first: `%s`" % (len(diffs), diffs[0])
else:
    verdict = "no impact"
    what = "—" if not pre else "%d test(s) fail the same way with baseline and trimmed; first: `%s`" % (
        len(pre), re.sub(r"^org\.springframework\.data\.redis\.", "", pre[0]))

bstate = "pass" if all(stat[r].get("build") == "SUCCESS" for r in RUNS[:2]) else "fail"
tstate = "pass" if stat["trimmed-run"].get("build") == "SUCCESS" else "fail"
stage_txt = {"main-compile": "production sources do not compile", "test-compile": "production sources compile, test sources do not",
             "test": "compiles, tests fail", "none": "compiles, tests pass", "other": "build failed outside compile/test"}

# ---- verdict.md ---------------------------------------------------------------------
L = []
w = L.append
i1 = info["baseline-run1"]
patch = i1.get("sdr_patch", "none")
patched = patch not in ("none", "")
# A snapshot build (a branch such as main) is not a release, so its reports cannot say "as released".
snapshot = i1.get("sdr_version", "").endswith("-SNAPSHOT")
w("# Verdict: %s\n" % line)
if patched:
    w("> **Patched SDR, test sources only.** These runs use SDR `%s` with `%s` applied: %s file(s) under"
      % (i1.get("sdr_ref", "?"), patch, i1.get("sdr_modified_files", "?")))
    w("> `src/test/` are changed, %s outside it. SDR production sources and the build are %s."
      % (i1.get("sdr_modified_outside_src_test", "?"), "unchanged" if snapshot else "exactly as released"))
    w("> The verdict is about %s SDR production code exercised by adapted tests, not about an unmodified"
      % ("unchanged" if snapshot else "released"))
    w("> SDR checkout (for that, see the line without the `-patched` suffix).\n")
w("**%s**\n" % verdict)
w("- What fails: %s" % what)
if patched:
    w("- SDR: `%s` at `%s` (pins Lettuce `%s`) **plus `%s`**: %s test file(s) modified, %s file(s) modified outside `src/test/` (before and after each run: %s / %s)"
      % (i1.get("sdr_ref", "?"), i1.get("sdr_sha", "?")[:12], i1.get("sdr_pinned_lettuce", "?"), patch,
         i1.get("sdr_modified_files", "?"), i1.get("sdr_modified_outside_src_test", "?"),
         i1.get("sdr_modified_outside_src_test", "?"), info["trimmed-run"].get("sdr_modified_outside_src_test_after", "?")))
else:
    w("- SDR: `%s` at `%s` (pins Lettuce `%s`), source untouched (%s modified files before, %s after each run)"
      % (i1.get("sdr_ref", "?"), i1.get("sdr_sha", "?")[:12], i1.get("sdr_pinned_lettuce", "?"),
         i1.get("sdr_modified_files", "?"), info["trimmed-run"].get("sdr_modified_files_after", "?")))
w("- Redis: `%s`; JDK: %s" % (i1.get("redis_image", "?"), i1.get("jdk", "?")))
w("- Command (identical for all three runs apart from the version): `%s`" % i1.get("command", "?").replace(i1.get("lettuce", ""), "<version>"))
w("- Version override: %s\n" % i1.get("override_method", "?"))

w("## Runs\n")
w("| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |")
w("|---|---|---|---|---|---|---|---|---|---|")
for r in RUNS:
    s = stat[r]
    w("| %s | `%s` | %s | %s | %s | %s | %s | %s | %s | %s |" % (
        r, info[r].get("classpath", info[r].get("lettuce", "?")), s.get("build", "?"),
        stage_txt.get(s.get("stage"), s.get("stage", "?")) + (" (`%s`)" % s["failed_goal"] if s.get("failed_goal") else ""),
        s.get("compile_errors", "?"), s.get("tests", "?"), s.get("pass", "?"), s.get("fail", "?"), s.get("error", "?"), s.get("skipped", "?")))
w("")

w("## Compile errors\n")
if not (b1 or b2 or t):
    w("None in any run.\n")
else:
    w("- baseline-run1: %d, baseline-run2: %d, trimmed-run: %d" % (len(b1), len(b2), len(t)))
    w("- Only with the trimmed jar (would be an API break): %d" % len(new_in_trimmed))
    w("- Only with the baseline jar: %d" % len(gone_in_trimmed))
    w("- Errors that mention a removed type: %d\n" % sum(1 for e in t | base_err if REMOVED.search(e[0] + e[1])))
    if new_in_trimmed:
        w("Only with the trimmed jar:\n")
        for ref, msg in new_in_trimmed:
            w("- `%s` — %s" % (ref, msg))
        w("")
    w("Errors with the baseline jar%s:\n" % (" (the trimmed run reports exactly the same set)" if t == base_err else ""))
    for ref, msg in sorted(base_err):
        w("- `%s` — %s" % (ref, msg))
    w("")

w("## Static scan of the SDR source\n")
if scan:
    w("- References to the removed types or their package in `src/` and `pom.xml`: %s" % scan.get("removed_type_references", "?"))
    w("- Uses of `clientTracking` / `TrackingArgs`: %s" % scan.get("client_tracking_uses", "?"))
    w("- Imports from `io.lettuce.core.support`: %s\n" % scan.get("support_imports", "?"))
else:
    w("Not available (written by `coverage.py` during a run).\n")

w("## Test outcomes\n")
if not ids:
    w("No test ran in any of the three runs, so there is nothing to compare test by test.\n")
else:
    w("- Flaky in baseline (run1 != run2, excluded): %d" % len(flaky))
    w("- Pre-existing failures (same in both baselines and trimmed): %d" % len(pre))
    w("- Differences between baseline and trimmed on stable tests: %d\n" % len(diffs))
    for title, items, fmt in (
        ("Differences (baseline vs trimmed)", diffs, lambda i: "`%s`: baseline=%s, trimmed=%s — %s" % (i, st(o1, i), st(ot, i), ot.get(i, o1.get(i, ("", "")))[1])),
        ("Flaky in baseline", flaky, lambda i: "`%s`: run1=%s, run2=%s, trimmed=%s" % (i, st(o1, i), st(o2, i), st(ot, i))),
        ("Pre-existing failures", pre, lambda i: "`%s`: %s — %s" % (i, st(o1, i), o1[i][1])),
    ):
        if items:
            w("### %s\n" % title)
            for i in items[:200]:
                w("- " + fmt(i))
            if len(items) > 200:
                w("- … %d more, see `outcomes.tsv` of each run" % (len(items) - 200))
            w("")

notes = os.path.join(base, "notes.md")
if os.path.exists(notes):
    w("## Analysis notes\n")
    w(open(notes).read().strip() + "\n")

open(os.path.join(base, "verdict.md"), "w").write("\n".join(L) + "\n")
json.dump({"line": line, "patched": patched, "patch": patch if patched else "", "sdr_ref": i1.get("sdr_ref", "?"), "pinned_lettuce": i1.get("sdr_pinned_lettuce", "?"),
           "baseline": bstate, "trimmed": tstate, "verdict": verdict, "what": what,
           "baseline_stage": stat["baseline-run1"].get("stage"), "trimmed_stage": stat["trimmed-run"].get("stage"),
           "compile_errors_baseline": len(base_err), "compile_errors_trimmed": len(t),
           "compile_errors_only_trimmed": len(new_in_trimmed), "tests_compared": len(stable), "test_differences": len(diffs),
           **({"snapshot": True} if snapshot else {})},
          open(os.path.join(base, "verdict.json"), "w"), indent=1)
print("%s: %s" % (line, verdict))

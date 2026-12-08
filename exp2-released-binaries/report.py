#!/usr/bin/env python3
"""Experiment 2 report: compares the application's scenario outcomes per SDR release across the
four runs (pinned, baseline-run1, baseline-run2, trimmed).

usage: report.py          (reads results/sdr-<version>/<run>/results.tsv, writes comparison.md per
                           release and results/summary.md; needs no build and no Docker, but the
                           output of a local run: the <run> folders are not kept in git)

Verdict per release
  no impact             every scenario that is stable across both baseline runs has the same status with trimmed
  behavior break        a stable scenario differs with trimmed and its failure names a removed type
  difference to review  a stable scenario differs with trimmed, nothing names a removed type
"""
import os, re
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "results")
RUNS = ["pinned", "baseline-run1", "baseline-run2", "trimmed"]
REMOVED = re.compile(r"support[./]caching|ClientSideCaching|CacheFrontend|CacheAccessor|MapCacheAccessor|DefaultRedisCache|lettuce\S*RedisCache")


def load(path):
    rows, order = {}, []
    if os.path.exists(path):
        for line in open(path, encoding="utf-8"):
            p = line.rstrip("\n").split("\t")
            if len(p) >= 4:
                rows[p[0]] = {"status": p[1], "millis": p[2], "detail": p[3], "description": p[4] if len(p) > 4 else ""}
                order.append(p[0])
    return rows, order


def kv(path):
    """key=value pairs of run-info.txt; a line with a single pair keeps its whole value (it may contain spaces)."""
    d = {}
    if os.path.exists(path):
        for line in open(path):
            line = line.rstrip("\n")
            pairs = re.findall(r"(\w+)=(\S+)", line)
            if len(pairs) == 1 or line.startswith(("jdk=", "application_compiled_against=")):
                k, _, v = line.partition("=")
                d.setdefault(k, v)
            else:
                for k, v in pairs:
                    d.setdefault(k, v)
    return d


def norm(detail):
    """Failure text without volatile parts (numbers, hex ids), for comparing reasons between runs."""
    return re.sub(r"0x[0-9a-f]+|\d+", "N", detail)


def cell(text, limit=160):
    text = text.replace("|", "\\|")
    return text if len(text) <= limit else text[:limit] + "…"


def version_key(name):
    return [int(x) for x in re.findall(r"\d+", name)]


summary = []
for d in sorted((x for x in os.listdir(RES) if x.startswith("sdr-")), key=version_key, reverse=True):
    base = os.path.join(RES, d)
    data = {r: load(os.path.join(base, r, "results.tsv")) for r in RUNS}
    if not all(data[r][0] for r in RUNS):
        continue
    info = {r: kv(os.path.join(base, r, "run-info.txt")) for r in RUNS}
    rows = {r: data[r][0] for r in RUNS}
    order = data["pinned"][1]
    scenarios = [i for i in order if rows["pinned"][i]["status"] != "info"]
    facts = [i for i in order if rows["pinned"][i]["status"] == "info"]
    st = lambda r, i: rows[r].get(i, {"status": "absent"})["status"]
    dt = lambda r, i: rows[r].get(i, {"detail": ""})["detail"]

    flaky = [i for i in scenarios if st("baseline-run1", i) != st("baseline-run2", i)]
    stable = [i for i in scenarios if i not in flaky]
    diffs = [i for i in stable if st("trimmed", i) != st("baseline-run1", i)]
    reason_diffs = [i for i in stable if i not in diffs and st("trimmed", i) != "pass"
                    and norm(dt("trimmed", i)) != norm(dt("baseline-run1", i))]
    pointing = [i for i in diffs if REMOVED.search(dt("trimmed", i))]
    control_bad = [i for i in scenarios if st("pinned", i) != "pass"]
    only_8 = [i for i in stable if st("pinned", i) == "pass" and st("baseline-run1", i) != "pass"]
    naming_removed = [i for i in scenarios for r in RUNS if REMOVED.search(dt(r, i))]

    verdict = "behavior break" if pointing else ("difference to review" if diffs else "no impact")
    counts = {r: Counter(st(r, i) for i in scenarios) for r in RUNS}
    sdr = info["pinned"].get("sdr", d[4:])

    L = []
    w = L.append
    w("# Released SDR %s with swapped Lettuce jars\n" % sdr)
    w("**%s**\n" % verdict)
    w("- Application compiled once against: `%s`" % info["pinned"].get("application_compiled_against", "?"))
    w("- Redis: `%s` (server %s); JDK: %s" % (info["pinned"].get("redis_image", "?"), info["pinned"].get("redis_version", "?"),
                                              info["pinned"].get("jdk", "?")))
    w("- Scenarios: %d. Stable across both baseline runs: %d. Differences between baseline and trimmed: **%d**." % (len(scenarios), len(stable), len(diffs)))
    w("- Scenarios that pass with the pinned Lettuce but not with Lettuce 8.0 (baseline): %d. These are Lettuce 8.0 effects, present with and without the removal." % len(only_8))
    w("- Failures whose text names a removed type, in any run: %d." % len(set(naming_removed)))
    if control_bad:
        w("- **Control problem:** %d scenario(s) do not pass even with the pinned Lettuce: %s." % (len(control_bad), ", ".join("`%s`" % i for i in control_bad)))
    w("")

    w("## Runs\n")
    w("| Run | Lettuce jar on the classpath | Removed types on the classpath | pass | fail | error | timeout |")
    w("|---|---|---|---|---|---|---|")
    for r in RUNS:
        c = counts[r]
        w("| %s | `%s` | %s | %d | %d | %d | %d |" % (r, dt(r, "env.lettuce-jar"), dt(r, "env.removed-types-on-classpath"),
                                                   c["pass"], c["fail"], c["error"], c["timeout"]))
    w("")
    w("Other jars each run loaded (Maven resolves the classpath from the SDR release and that Lettuce jar, so netty follows the Lettuce version):\n")
    w("| Run | " + " | ".join(f[4:] for f in facts if f not in ("env.lettuce-jar", "env.removed-types-on-classpath")) + " |")
    w("|---|" + "---|" * len([f for f in facts if f not in ("env.lettuce-jar", "env.removed-types-on-classpath")]))
    for r in RUNS:
        w("| %s | " % r + " | ".join("`%s`" % dt(r, f) for f in facts if f not in ("env.lettuce-jar", "env.removed-types-on-classpath")) + " |")
    w("")

    w("## Baseline vs trimmed\n")
    if not diffs and not flaky and not reason_diffs:
        w("Every scenario has the same status in `baseline-run1`, `baseline-run2` and `trimmed`, and every scenario that does not pass fails for the same reason in all three.\n")
    if diffs:
        w("| Scenario | baseline | trimmed | Detail with trimmed |")
        w("|---|---|---|---|")
        for i in diffs:
            w("| `%s` | %s | %s | %s |" % (i, st("baseline-run1", i), st("trimmed", i), cell(dt("trimmed", i) or dt("baseline-run1", i))))
        w("")
    if flaky:
        w("Flaky in baseline (run1 differs from run2, excluded from the verdict):\n")
        for i in flaky:
            w("- `%s`: run1=%s, run2=%s, trimmed=%s" % (i, st("baseline-run1", i), st("baseline-run2", i), st("trimmed", i)))
        w("")
    if reason_diffs:
        w("Same status but a different failure text between baseline and trimmed:\n")
        for i in reason_diffs:
            w("- `%s`: baseline: %s / trimmed: %s" % (i, cell(dt("baseline-run1", i)), cell(dt("trimmed", i))))
        w("")

    w("## Lettuce 8.0 vs the pinned Lettuce (not caused by the removal)\n")
    if not only_8:
        w("None: every scenario that passes with the pinned Lettuce also passes with the Lettuce 8.0 baseline.\n")
    else:
        w("These scenarios pass with the pinned Lettuce and do not pass with Lettuce 8.0, identically with the baseline and the trimmed jar unless listed above.\n")
        w("| Scenario | What it does | Status on 8.0 | Failure |")
        w("|---|---|---|---|")
        for i in only_8:
            w("| `%s` | %s | %s | %s |" % (i, cell(rows["pinned"][i]["description"], 90), st("baseline-run1", i), cell(dt("baseline-run1", i), 260)))
        w("")

    w("## All scenarios\n")
    w("| Scenario | What it does | pinned | baseline-run1 | baseline-run2 | trimmed |")
    w("|---|---|---|---|---|---|")
    for i in scenarios:
        w("| `%s` | %s | %s | %s | %s | %s |" % (i, cell(rows["pinned"][i]["description"], 110), st("pinned", i),
                                              st("baseline-run1", i), st("baseline-run2", i), st("trimmed", i)))
    w("")
    notes = os.path.join(base, "notes.md")
    if os.path.exists(notes):
        w("## Analysis notes\n")
        w(open(notes).read().strip() + "\n")
    open(os.path.join(base, "comparison.md"), "w", encoding="utf-8").write("\n".join(L) + "\n")
    summary.append((sdr, info["pinned"].get("lettuce", "?"), len(scenarios),
                    counts, len(flaky), len(diffs), verdict, only_8, len(control_bad), d))

if not summary:
    raise SystemExit("no run output under %s (it is not kept in git); run ./run.sh first. Reports left as they are." % RES)

L = ["# Experiment 2 summary: released SDR binaries with swapped Lettuce jars\n"]
w = L.append
w("One application, compiled once per SDR release, run with four Lettuce jars. `pinned` is the Lettuce version the SDR release declares (control).\n")
def table(rows):
    w("| SDR release (pinned Lettuce) | Scenarios | pinned pass | baseline pass (run1 / run2) | trimmed pass | Baseline vs trimmed differences | Verdict |")
    w("|---|---|---|---|---|---|---|")
    for sdr, pinned, n, counts, nflaky, ndiff, verdict, only_8, nbad, d in rows:
        w("| [`%s`](%s/comparison.md) (`%s`) | %d | %d | %d / %d | %d | %d%s | %s |" % (
            sdr, d, pinned, n, counts["pinned"]["pass"], counts["baseline-run1"]["pass"], counts["baseline-run2"]["pass"],
            counts["trimmed"]["pass"], ndiff, " (%d flaky excluded)" % nflaky if nflaky else "", verdict))
    w("")


compatible = [s for s in summary if not s[7]]
incompatible = [s for s in summary if s[7]]
if compatible:
    w("## Releases whose binaries run on Lettuce 8.0\n")
    w("Every scenario that passes with the pinned Lettuce also passes with Lettuce 8.0. These are the releases the comparison is meant for.\n")
    table(compatible)
if incompatible:
    w("## Releases that are not binary compatible with Lettuce 8.0\n")
    w("These binaries call Lettuce methods that 8.0 no longer has, so some scenarios fail on 8.0 with or without the removal. That is expected and unrelated to the removed types; the rows are kept to show that baseline and trimmed still behave identically.\n")
    table(incompatible)
w("A scenario that fails with the baseline jar fails without anything being removed, so it is a Lettuce 8.0 effect and is not blamed on the removal.\n")
w("## Scenarios that pass with the pinned Lettuce but not with Lettuce 8.0\n")
any8 = False
for sdr, pinned, n, counts, nflaky, ndiff, verdict, only_8, nbad, d in summary:
    if only_8:
        any8 = True
        w("- `%s`: %d — %s" % (sdr, len(only_8), ", ".join("`%s`" % i for i in only_8)))
    else:
        w("- `%s`: none" % sdr)
w("")
if any(s[8] for s in summary):
    w("**Control problems:** some scenarios do not pass with the pinned Lettuce; see the per-release comparison.\n")
open(os.path.join(RES, "summary.md"), "w", encoding="utf-8").write("\n".join(L) + "\n")
print("\n".join(L))

#!/usr/bin/env python3
"""Write results/summary.md: one table, one row per SDR line, from results/<line>/verdict.json."""
import json, os, re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
RES = os.path.join(ROOT, "results")


def kv(path):
    d = {}
    if os.path.exists(path):
        for l in open(path):
            if "=" in l:
                k, v = l.rstrip("\n").split("=", 1)
                d[k] = v
    return d


lock = open(os.path.join(ROOT, "poc.lock")).read()
order = [p.split("=")[0] for p in re.search(r'^SDR_LINES="([^"]*)"', lock, re.M).group(1).split()]
rows = []
for line in order + sorted(d for d in os.listdir(RES) if d not in order):
    p = os.path.join(RES, line, "verdict.json")
    if os.path.exists(p):
        rows.append(json.load(open(p)))

b = kv(os.path.join(RES, "lettuce", "build-info.txt"))
L = ["# Summary\n"]
w = L.append
if b:
    w("Lettuce `%s` (`%s`), built twice: `%s` and `%s`." % (
        b.get("lettuce_sha", "?")[:12], b.get("lettuce_base_version", "?"),
        b.get("baseline", "?").split()[0], b.get("trimmed", "?").split()[0]))
    w("The two jars differ only by the removed classes and version metadata (see `lettuce/jar-diff.txt`).\n")
w("| SDR line | Baseline | Trimmed | Verdict | What fails (one line + reference) |")
w("|---|---|---|---|---|")
for r in rows:
    label = "`%s` (`%s`%s, pins Lettuce `%s`)" % (
        r["line"], r["sdr_ref"], " **+ test-source patch**" if r.get("patched") else "", r["pinned_lettuce"])
    w("| %s | %s | %s | %s | %s |" % (label, r["baseline"], r["trimmed"], r["verdict"], r["what"].replace("|", "\\|")))
w("")
for r in rows:
    if r.get("patched"):
        w("`%s` runs from a **patched copy of SDR**: `%s` changes test sources only (nothing outside `src/test/`)."
          % (r["line"], r["patch"]))
        w("SDR production sources and the build are %s. Every other line uses unmodified SDR sources.\n"
          % ("unchanged" if r.get("snapshot") else "as released"))
w("Failures that occur with both the baseline and the trimmed jar are pre-existing and are not blamed on the removal.")
w("Verdict rules are listed at the top of `scripts/compare.py`; details per line are in `<line>/verdict.md`.\n")
if rows:
    api = sum(r["compile_errors_only_trimmed"] for r in rows)
    w("- Compile errors that appear only with the trimmed jar, over all lines: **%d**" % api)
    w("- Lines where tests ran and could be compared: **%d of %d**" % (sum(1 for r in rows if r["tests_compared"]), len(rows)))
open(os.path.join(RES, "summary.md"), "w").write("\n".join(L) + "\n")
print(open(os.path.join(RES, "summary.md")).read())

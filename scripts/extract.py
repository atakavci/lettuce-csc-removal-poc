#!/usr/bin/env python3
"""Turn the raw output of one SDR run into the compact, path-free files kept in results/.

usage: extract.py <raw-run-dir> <results-run-dir> <sdr-checkout-dir>

Writes into <results-run-dir>:
  build-status.txt     build result, failing goal, stage, counts
  compile-errors.txt   one line per compiler error: file:[line,col] <TAB> message (empty file if none)
  outcomes.tsv         one line per test case: class#method <TAB> status <TAB> message
Prints the stage: none | main-compile | test-compile | test | other
"""
import glob, os, re, sys
import xml.etree.ElementTree as ET
from collections import Counter

raw, out, sdr = (os.path.abspath(p) for p in sys.argv[1:4])
os.makedirs(out, exist_ok=True)
home = os.path.expanduser("~")


def scrub(s):
    return s.replace(sdr + "/", "").replace(home, "~")


log = ""
p = os.path.join(raw, "build.log")
if os.path.exists(p):
    log = open(p, errors="replace").read()

# ---- build status ---------------------------------------------------------------
build = "SUCCESS" if "BUILD SUCCESS" in log else ("FAILURE" if "BUILD FAILURE" in log else "UNKNOWN")
goal, stage = "", "none"
m = re.search(r"Failed to execute goal (\S+?):(\S+?):[^:\s]+:(\S+) \(([^)]*)\)", log)
if m:
    plugin, g = m.group(2), m.group(3)
    goal = "%s:%s" % (plugin, g)
    if g == "compile":
        stage = "main-compile"
    elif g in ("testCompile", "test-compile"):
        stage = "test-compile"
    elif plugin == "maven-surefire-plugin":
        stage = "test"
    else:
        stage = "other"
elif build != "SUCCESS":
    stage = "other"

# ---- compiler errors (javac and kotlinc), first report only ------------------------
errors, seen = [], set()
head = log.split("BUILD FAILURE")[0]
lines = head.split("\n")
ERR = re.compile(r"^\[ERROR\] (/\S+?)(?::\[(\d+),(\d+)\]|: \((-?\d+), (-?\d+)\)) (.*)$")
i = 0
while i < len(lines):
    m = ERR.match(lines[i])
    if m:
        path = scrub(m.group(1))
        ln, col = (m.group(2), m.group(3)) if m.group(2) else (m.group(4), m.group(5))
        msg = [m.group(6).strip()]
        j = i + 1
        while j < len(lines) and lines[j].startswith(" ") and lines[j].strip():
            msg.append(lines[j].strip())
            j += 1
        key = ("%s:[%s,%s]" % (path, ln, col), scrub(" | ".join(msg)))
        if key not in seen:
            seen.add(key)
            errors.append(key)
        i = j
    else:
        i += 1
with open(os.path.join(out, "compile-errors.txt"), "w") as f:
    for ref, msg in errors:
        f.write("%s\t%s\n" % (ref, msg))

# ---- test outcomes ------------------------------------------------------------------
rows, dup = [], Counter()
for x in sorted(glob.glob(os.path.join(raw, "surefire-reports", "TEST-*.xml"))):
    try:
        root = ET.parse(x).getroot()
    except ET.ParseError as e:
        rows.append(("<unparseable report> " + os.path.basename(x), "error", str(e)))
        continue
    for tc in root.iter("testcase"):
        tid = "%s#%s" % (tc.get("classname"), tc.get("name"))
        dup[tid] += 1
        if dup[tid] > 1:
            tid = "%s (#%d)" % (tid, dup[tid])
        status, msg = "pass", ""
        for kind in ("failure", "error", "skipped"):
            el = tc.find(kind)
            if el is not None:
                status = "fail" if kind == "failure" else kind
                first = (el.get("message") or (el.text or "").strip().split("\n")[0])
                msg = ((el.get("type") or "") + ": " + first).strip(": ")
                break
        rows.append((tid, status, scrub(re.sub(r"\s+", " ", msg))[:300]))
with open(os.path.join(out, "outcomes.tsv"), "w") as f:
    for r in sorted(rows):
        f.write("\t".join(r) + "\n")

c = Counter(r[1] for r in rows)
with open(os.path.join(out, "build-status.txt"), "w") as f:
    f.write("build=%s\nfailed_goal=%s\nstage=%s\ncompile_errors=%d\n" % (build, goal, stage, len(errors)))
    f.write("tests=%d\npass=%d\nfail=%d\nerror=%d\nskipped=%d\n" % (len(rows), c["pass"], c["fail"], c["error"], c["skipped"]))
print(stage)

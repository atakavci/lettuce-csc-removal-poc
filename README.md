# POC: removing Lettuce's legacy client-side caching types vs. Spring Data Redis

Lettuce 7.8 deprecated the six types in `io.lettuce.core.support.caching` (`ClientSideCaching`,
`CacheFrontend`, `CacheAccessor`, `MapCacheAccessor`, `RedisCache`, `DefaultRedisCache`). This repository
checks whether Spring Data Redis (SDR) still compiles and runs when Lettuce 8.0 removes them.

It builds Lettuce `main` twice, once untouched (`8.0.0-BASELINE`) and once with the types removed
(`8.0.0-TRIMMED`), and runs the test suite of each maintained SDR release against both. Only the Lettuce
version changes between runs; SDR source is never modified.

## Result (run of 2026-12-08, Lettuce `main` at `62da7d23283d`)

**The removal breaks nothing in SDR, but no SDR release compiles against Lettuce 8.0 at all, so no test
could run.** The compile failures are identical with the baseline and the trimmed jar and come from other
Lettuce 8.0 changes.

| SDR line | Baseline | Trimmed | Verdict | What fails |
|---|---|---|---|---|
| 4.2.x (`4.2.0`, pins Lettuce 7.8.0) | fail | fail | pre-existing break | Test sources: `EpollProvider`/`KqueueProvider` moved to `io.lettuce.core.resource`; `EventBus` no longer declares `get()` |
| 4.1.x (`4.1.3`, pins Lettuce 7.5.2) | fail | fail | pre-existing break | Same as 4.2.x |
| 4.0.x (`4.0.9`, pins Lettuce 6.8.2) | fail | fail | pre-existing break | Production sources: `RedisURI.getPassword()`/`getUsername()` and `keys(K pattern)` are gone |
| 3.5.x (`3.5.13`, pins Lettuce 6.6.0) | fail | fail | pre-existing break | Kotlin 1.9 compiler cannot read Lettuce 8.0's Kotlin 2.2 metadata |

What supports "the removal breaks nothing":

- No SDR line references any of the six types or their package, in production or test code.
- The compile errors of the trimmed run are exactly those of the baseline runs, on every line.
- The two jars are byte-identical except for the seven removed class files and three files that carry the
  version ([`results/lettuce/jar-diff.txt`](results/lettuce/jar-diff.txt)).

What is not shown: runtime behaviour by test run. Until SDR compiles against Lettuce 8.0, the test-by-test
comparison in the guideline cannot produce data. `main` was not run (it needs `repo.spring.io`).

Generated detail: [`results/summary.md`](results/summary.md), then `verdict.md` and `coverage-check.md`
under `results/<line>/`.

### What would unblock a real test comparison

On 4.2.x the six test-compile errors are the whole problem. A what-if check on a scratch copy showed that
changing five lines in two SDR test files (`LettuceConnectionFactoryTests`, `LettuceTestClientResources`)
makes the full test tree compile against both jars; see
[`results/sdr-4.2.x/notes.md`](results/sdr-4.2.x/notes.md). Running the suite from such a patched copy, or
re-running this POC once SDR itself has adapted to Lettuce 8.0, would produce the test-by-test comparison.
The first option relaxes the guideline's rule that SDR source is never changed and was not done here.

## Run it again

Prerequisites: Linux, Docker with Compose v2, JDK 17, git, Python 3, GNU make and sed, access to GitHub,
Maven Central and Docker Hub. Ports 6379–6382, 7379–7382 and 26379–26382 must be free. JDK 17 is picked up
from `JAVA_HOME` or common install paths; set `POC_JAVA_HOME` otherwise.

```
make setup                 # clone Lettuce + SDR, build and install both jars (about 5 minutes)
make run                   # baseline x2 + trimmed for every SDR line, verdicts, summary
make run LINE=sdr-4.2.x    # one line only
make report                # rebuild verdicts and summary from results/ (no builds, no Docker)
```

Side effects outside this folder: `make setup` installs `io.lettuce:lettuce-core:8.0.0-BASELINE` and
`8.0.0-TRIMMED` into `~/.m2/repository`, and `make run` starts and removes the containers `redis-master`,
`redis-auth`, `redis-cluster`, `sentinel-init` and `cluster-init`. Nothing is published anywhere.

A run that only fails to compile takes about a minute. A run that reaches the tests takes as long as SDR's
test suite.

## Change what is tested

Everything pinned is in [`poc.lock`](poc.lock); a value set in the environment wins.

- **Newer Lettuce:** `LETTUCE_REF=main make setup`. The removal is applied by rule
  ([`scripts/trim.sh`](scripts/trim.sh)), so it keeps working when the patch no longer applies, and it stops
  if it meets a reference it does not know.
- **Other SDR versions:** edit `SDR_LINES` (`folder=tag-or-branch`). Release tags resolve from Maven Central.
  Branch heads and `main` are snapshots and need `https://repo.spring.io`; add `sdr-main=main` where that is
  reachable.
- **Redis version:** `REDIS_IMAGE`.

## Layout

```
poc.lock                 pinned inputs: Lettuce commit, SDR tags, Redis image, JDK, jar version names
Makefile                 entry points
docs/guideline.md        the POC guideline as provided
docs/decisions.md        where the execution deviates from the guideline, and who decided
lettuce/trimmed.patch    the removal against the pinned Lettuce commit
lettuce/removal-log.md   every file deleted or edited, and the decisions
scripts/                 setup, trim, run, extract, compare, coverage, summary
results/summary.md       one table, one row per SDR line
results/lettuce/         what was built, and the diff of the two jars
results/<line>/          verdict.md, coverage-check.md, notes.md, and per run: run-info, preflight,
                         dependency tree, compile errors, per-test outcomes
work/                    git-ignored: clones and raw output (build logs, surefire reports)
```

How verdicts are derived is documented at the top of [`scripts/compare.py`](scripts/compare.py).
`results/<line>/notes.md` is hand-written analysis for the pinned run; everything else under `results/` is
generated.

## Licensing note

`lettuce/trimmed.patch` contains source lines from [Lettuce](https://github.com/redis/lettuce) (MIT License,
Copyright Redis Ltd.). Spring Data Redis sources are not part of this repository.

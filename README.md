# POC: removing Lettuce's legacy client-side caching types vs. Spring Data Redis

Lettuce 7.8 deprecated the six types in `io.lettuce.core.support.caching` (`ClientSideCaching`,
`CacheFrontend`, `CacheAccessor`, `MapCacheAccessor`, `RedisCache`, `DefaultRedisCache`). This repository
checks whether Spring Data Redis (SDR) still compiles and runs when Lettuce 8.0 removes them.

It builds Lettuce `main` twice, once untouched (`8.0.0-BASELINE`) and once with the types removed
(`8.0.0-TRIMMED`), and compares SDR's behaviour with the two jars in two independent experiments.

## The experiments

### Experiment 1: SDR from source, SDR's own tests

SDR is built from source, at `main` and at its release tags (`4.2.0`, `4.1.3`, `4.0.9`, `3.5.13`), and runs
its own test suite three times per revision: twice with the baseline jar, once with the trimmed jar. Only
the Lettuce version changes between runs. Three more lines run `main`, `4.2.0` and `4.1.3` with patched test
sources, because unmodified SDR does not compile its tests against Lettuce 8.0.

Description: [`docs/experiment1.md`](docs/experiment1.md). Its files are at the repository root.

### Experiment 2: released SDR binaries, Lettuce jar swapped

An application with 60 SDR usage scenarios is compiled once per release against the released SDR binary
from Maven Central (the four releases above). It then runs four times against live standalone, sentinel and
cluster endpoints: with the Lettuce version the release pins, twice with the baseline jar, and once with the
trimmed jar. Only the Lettuce jar on the classpath changes between runs.

Description: [`exp2-released-binaries/README.md`](exp2-released-binaries/README.md). Its files are in
[`exp2-released-binaries/`](exp2-released-binaries).

## Result (Lettuce `main` at `62da7d23283d`; runs of 2026-12-08, SDR `main` on 2026-12-10)

**Removing the six types has no effect on SDR in any check.** Everything that fails, fails identically with
the baseline jar, where nothing is removed. Separately, and unrelated to the removal: neither SDR `main` nor
any SDR release is ready for Lettuce 8.0 itself.

The figures and the cause of every failure are in the result files:

| | Experiment 1 | Experiment 2 |
|---|---|---|
| Summary, one row per SDR version | [`results/summary.md`](results/summary.md) | [`exp2-released-binaries/results/summary.md`](exp2-released-binaries/results/summary.md) |
| Per SDR version | `results/<line>/verdict.md`: runs, failures and their cause<br>`results/<line>/coverage-check.md`: what SDR's tests cover | `exp2-released-binaries/results/sdr-<version>/comparison.md`: runs, classpath, status of every scenario |
| The two Lettuce jars | [`results/lettuce/`](results/lettuce): what was built, and their diff | the same jars |

The output of the individual runs is not kept in git. A run writes it next to these reports, in one folder
per run.

## Run it again

Prerequisites: Linux, Docker with Compose v2, JDK 17, git, Python 3, GNU make and sed, access to GitHub,
Maven Central and Docker Hub. The `main` lines of experiment 1 also need `https://repo.spring.io`, from
which Maven downloads the Spring Data snapshots by itself
([without that host](docs/experiment1.md#run-it)). Experiment 2 also needs Maven on the `PATH`. Ports 6379–6382, 7379–7382 and
26379–26382 must be free. JDK 17 is picked up from `JAVA_HOME` or common install paths; set `POC_JAVA_HOME`
otherwise.

```
make setup                 # clone Lettuce + SDR, build and install both jars (about 5 minutes)
make run                   # experiment 1: baseline x2 + trimmed for every SDR line, verdicts, summary
make run LINE=sdr-4.2.x    # experiment 1, one line only
make report                # rebuild the experiment 1 verdicts and summary from a local run (no builds, no Docker)
make exp2                  # experiment 2: 4 runs per release, reports (needs make setup)
make exp2-report           # rebuild the experiment 2 reports from a local run
```

Side effects outside this folder: `make setup` installs `io.lettuce:lettuce-core:8.0.0-BASELINE` and
`8.0.0-TRIMMED` into `~/.m2/repository`, and `make run` starts and removes the containers `redis-master`,
`redis-auth`, `redis-cluster`, `sentinel-init` and `cluster-init` (`make exp2`: `sbe-redis`, on ports
6390–6392, 7390–7393 and 26390). Nothing is published anywhere.

## Change what is tested

Everything pinned is in [`poc.lock`](poc.lock); a value set in the environment wins.

- **Newer Lettuce:** `LETTUCE_REF=main make setup`. The removal is applied by rule
  ([`scripts/trim.sh`](scripts/trim.sh)), so it keeps working when the patch no longer applies, and it stops
  if it meets a reference it does not know.
- **Redis version:** `REDIS_IMAGE`.
- **Other SDR versions:** `SDR_LINES` and `SDR_PATCHES` in `poc.lock` for experiment 1
  ([how](docs/experiment1.md#run-it)), [`exp2-released-binaries/lines.conf`](exp2-released-binaries/lines.conf)
  for experiment 2.

## Layout

```
poc.lock                 pinned inputs: Lettuce commit, SDR revisions, Redis image, JDK, jar version names
Makefile                 entry points for both experiments
docs/experiment1.md      experiment 1: method, patched lines, Redis environment, results, limits
docs/guideline.md        the POC guideline as provided
lettuce/trimmed.patch    the removal against the pinned Lettuce commit
lettuce/removal-log.md   every file deleted or edited in Lettuce
sdr-patches/             experiment 1: test-source-only patches for the patched lines
scripts/                 experiment 1: setup, trim, run, extract, compare, coverage, summary
results/                 experiment 1: summary.md, lettuce/, and one folder of reports per SDR line
exp2-released-binaries/  experiment 2: README, application, Redis setup, run script, results/
work/                    git-ignored: clones and raw output (build logs, surefire reports)
```

## Licensing note

`lettuce/trimmed.patch` contains source lines from [Lettuce](https://github.com/redis/lettuce) (MIT License,
Copyright Redis Ltd.). `sdr-patches/` contains a few lines of
[Spring Data Redis](https://github.com/spring-projects/spring-data-redis) test sources (Apache License 2.0).

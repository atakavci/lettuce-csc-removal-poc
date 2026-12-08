# Experiment 1: SDR built from source, SDR's own test suite

Does Spring Data Redis (SDR) keep working when Lettuce 8.0 removes the six types in
`io.lettuce.core.support.caching`? This experiment answers the question with SDR's own build and tests: SDR
`main` and each maintained SDR release are checked out from source, and their test suite runs against two
locally built Lettuce 8.0 jars, one untouched and one with the types removed. Only the Lettuce version
changes between runs.

[Experiment 2](../exp2-released-binaries/README.md) asks the same question with released SDR binaries and a
separate application.

The files of this experiment are at the repository root: [`scripts/`](../scripts), [`results/`](../results),
[`lettuce/`](../lettuce), [`sdr-patches/`](../sdr-patches) and [`poc.lock`](../poc.lock).

## Method

### The two Lettuce jars

`make setup` clones Lettuce at the commit pinned in `poc.lock` (`62da7d23283d` of `main`, version
`8.0.0-SNAPSHOT`) and installs it twice into the local Maven repository, with
`./mvnw -B -ntp -DskipTests clean install`:

| Jar | Content |
|---|---|
| `8.0.0-BASELINE` | the commit as it is |
| `8.0.0-TRIMMED` | the six types, their test class and one docs list item removed |

The removal is applied by rule ([`scripts/trim.sh`](../scripts/trim.sh)), and the script stops if it meets a
type or a reference it does not know. Every change is listed in
[`lettuce/removal-log.md`](../lettuce/removal-log.md); the full diff is
[`lettuce/trimmed.patch`](../lettuce/trimmed.patch). The two jars differ only by the seven removed class
files and three files that carry the version
([`results/lettuce/jar-diff.txt`](../results/lettuce/jar-diff.txt)).

Experiment 2 uses the same two jars.

### The SDR lines

Each line is an SDR revision, cloned into `work/<line>/`: the four maintained release tags, and `main`.

| Line | SDR revision | Lettuce it pins | SDR sources |
|---|---|---|---|
| `sdr-main` | `main` at `799a4dbeeba5` (`4.3.0-SNAPSHOT`) | `7.8.0.RELEASE` | unchanged |
| `sdr-main-patched` | `main` at `799a4dbeeba5` | `7.8.0.RELEASE` | test sources patched, see [below](#the-patched-lines) |
| `sdr-4.2.x` | `4.2.0` | `7.8.0.RELEASE` | as released |
| `sdr-4.2.x-patched` | `4.2.0` | `7.8.0.RELEASE` | test sources patched |
| `sdr-4.1.x` | `4.1.3` | `7.5.2.RELEASE` | as released |
| `sdr-4.1.x-patched` | `4.1.3` | `7.5.2.RELEASE` | test sources patched |
| `sdr-4.0.x` | `4.0.9` | `6.8.2.RELEASE` | as released |
| `sdr-3.5.x` | `3.5.13` | `6.6.0.RELEASE` | as released |

The release tags resolve from Maven Central alone. `main` is a snapshot build: its parent POM
(`spring-data-parent`) and its `spring-data-commons` and `spring-data-keyvalue` dependencies exist only as
snapshots on `https://repo.spring.io/snapshot`. SDR's own `pom.xml` declares that repository, so Maven
downloads them without any extra step, as long as the host is reachable. `make setup` resolves them once
and stops with a message if it cannot.

`main` is pinned to one commit in `poc.lock`, so the sources of the recorded runs can be checked out again.
The snapshot dependencies cannot be pinned the same way: Spring publishes new builds under the same version,
and Maven picks up the newest one once a day.

### Three runs per line

| Run | Lettuce version | Purpose |
|---|---|---|
| `baseline-run1` | `8.0.0-BASELINE` | Lettuce 8.0 without the removal |
| `baseline-run2` | `8.0.0-BASELINE` again | detects tests that are flaky on their own |
| `trimmed-run` | `8.0.0-TRIMMED` | the removal |

Every run ([`scripts/run-sdr.sh`](../scripts/run-sdr.sh)) does the following:

1. Checks that the SDR checkout is unmodified (on a patched line: modified under `src/test/` only).
2. Starts a fresh Redis environment and checks that every endpoint SDR's tests expect is there.
3. Verifies with `dependency:tree` that the intended Lettuce jar is on the classpath.
4. Runs SDR's own `make test` command plus the version override:

   ```
   ./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true \
     -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false \
     -Dlettuce=<version>
   ```

5. Tears Redis down, checks the SDR checkout again, and writes a compact extract of the run to
   `results/<line>/<run>/`. The reports are generated from these extracts.

The three properties in the command:

- `-Dlettuce=<version>` sets the Lettuce version. Every tested line defines it as the `<lettuce>` property
  of its `pom.xml`; no BOM or parent pins it.
- `-Djavadoc.offline-links.skip=true` skips a step of the `ci` profile that unpacks the javadoc jar of
  `lettuce-core`. The locally installed jars have none. It has no effect on compilation or tests.
- `-Ddevelocity.cache.*.enabled=false` switches off SDR's build cache. With identical inputs the cache
  replays the `test` goal instead of executing it, which would turn `baseline-run2` into a copy of
  `baseline-run1`. A run whose log shows a cache hit is rejected.

A compile or test failure is a result. An environmental failure (Redis does not start, an endpoint is
missing, the wrong jar is on the classpath, a cache hit, a timeout) stops the whole chain instead.

After the three runs, [`scripts/coverage.py`](../scripts/coverage.py) writes the coverage check,
[`scripts/compare.py`](../scripts/compare.py) the verdict, and [`scripts/summary.py`](../scripts/summary.py)
the summary table.

### Verdicts

| Verdict | Condition |
|---|---|
| API break | the trimmed run has a compile error that the baseline runs do not have |
| pre-existing break | baseline and trimmed fail to compile with the same errors, so the removal adds none; no test ran |
| behavior break | both compile; a test that is stable across both baseline runs has a different outcome with the trimmed jar, and the failure points at the removed types |
| difference to review | both compile; stable tests differ, but nothing points at the removed types |
| no impact | both compile, and every stable test has the same outcome |

A failure that also occurs with the baseline jar is pre-existing and is not blamed on the removal.

## The patched lines

Unmodified SDR `main`, 4.2.0 and 4.1.3 do not compile their tests against Lettuce 8.0, with either jar,
because of two Lettuce 8.0 API changes that have nothing to do with the removed types. No test can run
there. The three `-patched` lines therefore run from a copy of SDR with a patch from
[`sdr-patches/`](../sdr-patches) applied. The patch changes the same two test files on every line:

| File (under `src/test/java/org/springframework/data/redis/`) | Change | Reason |
|---|---|---|
| `connection/lettuce/LettuceConnectionFactoryTests.java` | Imports `EpollProvider` and `KqueueProvider` from `io.lettuce.core.resource` instead of `io.lettuce.core`. | Lettuce 8.0 removed the deprecated copies in `io.lettuce.core`. The test uses the classes the same way as before. |
| `test/extension/LettuceTestClientResources.java` | The anonymous no-op `EventBus` implements `subscribe(Consumer<Event>)` instead of `Flux<Event> get()`. | Lettuce 8.0 removed `EventBus.get()` and made `subscribe` abstract. The bus still delivers no events. |

SDR production sources and the build stay unchanged:

- `make setup` refuses a patch that touches a file outside `src/test/`.
- Every run checks the checkout for changes outside `src/test/`, before and after.
- Every report of such a line says that it is patched. The unpatched lines stay in the results.

There is no patched line for 4.0.x and 3.5.x. Their production sources do not compile against Lettuce 8.0,
so no test-only patch can make the tests run.

## Redis environment

Redis comes from SDR's own docker-compose setup
(`src/test/resources/docker-env/docker-compose.yml` in the SDR checkout), with the image pinned to
`REDIS_IMAGE` in `poc.lock` (`redis:8.6.2`) for every line. `sdr-3.5.x` ships no compose file and uses the
one from `sdr-4.0.x`. The environment is started fresh for every run and removed afterwards, volumes
included.

| Port | Endpoint |
|---|---|
| 6379 | standalone master, also reachable through the unix socket `work/redis-6379.sock` |
| 6380, 6381 | replicas of 6379 |
| 26379–26381 | sentinels watching 6379 as `mymaster` |
| 6382 | server with a password |
| 7379–7382 | cluster of four nodes |

SDR's tests hard-code these hosts and ports. The containers are `redis-master`, `redis-auth`,
`redis-cluster`, `sentinel-init` and `cluster-init`.

## Run it

Prerequisites are listed in the [root README](../README.md#run-it-again). From the repository root:

```
make setup                 # clone Lettuce + SDR, build and install both jars (about 5 minutes)
make run                   # baseline x2 + trimmed for every SDR line, verdicts, summary
make run LINE=sdr-4.2.x    # one line only
make report                # rebuild verdicts and summary from the output of a local run (no builds, no Docker)
```

A run that only fails to compile takes about a minute; a run that reaches SDR's tests takes about four.

To change the SDR versions, edit `poc.lock`:

- `SDR_LINES` holds `folder=ref` pairs. A ref is a tag, a branch, or `branch@commit` for a branch pinned to
  one commit. Set `sdr-main=main` to test the current head of `main`.
- `SDR_PATCHES` holds `folder=patch` pairs for lines that run with patched test sources.

Where `https://repo.spring.io` is not reachable, remove `sdr-main` and `sdr-main-patched` from `SDR_LINES`
(or set `SDR_LINES` in the environment). The release lines need Maven Central only.

## Results

- [`results/summary.md`](../results/summary.md): one row per SDR line.
- `results/<line>/verdict.md`: verdict, the three runs, compile errors, static scan of the SDR source, test
  outcomes, and the analysis notes for the line.
- `results/<line>/coverage-check.md`: which Lettuce scenarios SDR's tests exercise, and which they miss.
- [`results/lettuce/`](../results/lettuce): what was built, and the diff of the two jars.

`results/<line>/notes.md` is hand-written analysis for the pinned run and is copied into `verdict.md`.
Everything else under `results/` is generated.

The output of the individual runs is not kept in git. A run writes its compact extract to
`results/<line>/<run>/` (run info, preflight, the Lettuce entry of the dependency tree, build status,
compile errors, and the outcome of every test) and its raw build logs and surefire reports to `work/raw/`.
`make report` rebuilds the verdicts from the extracts of a local run; on a fresh clone it only rebuilds the
summary table.

## Limits

- On unmodified SDR sources no test ran on any line. The test-by-test comparison has data only for the three
  patched lines.
- For 4.0.x and 3.5.x only the compile errors can be compared. Experiment 2 covers those releases with
  their released binaries.
- The `main` lines are a snapshot of one day: commit `799a4dbeeba5` with the Spring Data snapshots published
  on 2026-12-09. A later run resolves newer snapshots, and once Spring removes the `4.3.0-SNAPSHOT` builds
  from its repository the pinned commit no longer builds.
- Long-running tests (`-DrunLongTests=true`) and the `runtimehints` profile are not part of SDR's
  `make test` command and do not run.
- SDR's tests open no TLS connection and trigger no failover or resharding; see `coverage-check.md`.

The experiment is based on [`guideline.md`](guideline.md), the brief as provided.

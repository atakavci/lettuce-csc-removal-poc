# Verdict: sdr-3.5.x

**pre-existing break**

- What fails: production sources do not compile: 1 error(s), same set with baseline and trimmed; first: `~/.m2/repository/io/lettuce/lettuce-core/<lettuce-version>/lettuce-core-<lettuce-version>.jar!/META-INF/lettuce-core.kotlin_module:[-1,-1]` Module was compiled with an incompatible version of Kotlin. The binary version of its metadata is 2.2.0, expec
- SDR: `3.5.13` at `42619b203148` (pins Lettuce `6.6.0.RELEASE`), source untouched (0 modified files before, 0 after each run)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources do not compile (`kotlin-maven-plugin:compile`) | 1 | 0 | 0 | 0 | 0 | 0 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources do not compile (`kotlin-maven-plugin:compile`) | 1 | 0 | 0 | 0 | 0 | 0 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | FAILURE | production sources do not compile (`kotlin-maven-plugin:compile`) | 1 | 0 | 0 | 0 | 0 | 0 |

## Compile errors

- baseline-run1: 1, baseline-run2: 1, trimmed-run: 1
- Only with the trimmed jar (would be an API break): 0
- Only with the baseline jar: 0
- Errors that mention a removed type: 0

Errors with the baseline jar (the trimmed run reports exactly the same set):

- `~/.m2/repository/io/lettuce/lettuce-core/<lettuce-version>/lettuce-core-<lettuce-version>.jar!/META-INF/lettuce-core.kotlin_module:[-1,-1]` — Module was compiled with an incompatible version of Kotlin. The binary version of its metadata is 2.2.0, expected version is 1.9.0.

## Static scan of the SDR source

- References to the removed types or their package in `src/` and `pom.xml`: 0
- Uses of `clientTracking` / `TrackingArgs`: 0
- Imports from `io.lettuce.core.support`: AsyncConnectionPoolSupport, AsyncPool, BoundedPoolConfig, CommonsPool2ConfigConverter, ConnectionPoolSupport

## Test outcomes

No test ran in any of the three runs, so there is nothing to compare test by test.

## Analysis notes

Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-3.5.x`.

**Cause of the failure: Kotlin toolchain mismatch, before any Java source is compiled.** SDR 3.5.13 compiles
its Kotlin extensions with Kotlin 1.9.25. Lettuce 8.0 is built with Kotlin 2.4.21 and ships
`META-INF/lettuce-core.kotlin_module` with metadata version 2.2.0, which the 1.9 compiler refuses to read.
The build stops in `kotlin-maven-plugin:compile` with both jars, so javac never runs on this line and
further Java-level incompatibilities (such as those seen on 4.0.x) stay hidden behind it.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown on this line.** No test ran with either jar, and a test-source patch cannot change
that here: SDR production code itself does not build against Lettuce 8.0. The released binary of this SDR
version is exercised with both jars in experiment 2 (`exp2-released-binaries/`), with identical outcomes.


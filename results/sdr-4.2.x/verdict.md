# Verdict: sdr-4.2.x

**pre-existing break**

- What fails: test sources do not compile: 6 error(s), same set with baseline and trimmed; first: `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[22,23]` cannot find symbol | symbol:   class EpollProvider | location: package io.lettuce.core
- SDR: `4.2.0` at `5c390dbd32aa` (pins Lettuce `7.8.0.RELEASE`), source untouched (0 modified files before, 0 after each run)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources compile, test sources do not (`maven-compiler-plugin:testCompile`) | 6 | 0 | 0 | 0 | 0 | 0 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources compile, test sources do not (`maven-compiler-plugin:testCompile`) | 6 | 0 | 0 | 0 | 0 | 0 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | FAILURE | production sources compile, test sources do not (`maven-compiler-plugin:testCompile`) | 6 | 0 | 0 | 0 | 0 | 0 |

## Compile errors

- baseline-run1: 6, baseline-run2: 6, trimmed-run: 6
- Only with the trimmed jar (would be an API break): 0
- Only with the baseline jar: 0
- Errors that mention a removed type: 0

Errors with the baseline jar (the trimmed run reports exactly the same set):

- `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[22,23]` — cannot find symbol | symbol:   class EpollProvider | location: package io.lettuce.core
- `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[23,23]` — cannot find symbol | symbol:   class KqueueProvider | location: package io.lettuce.core
- `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[387,28]` — cannot find symbol | symbol:   variable EpollProvider | location: class org.springframework.data.redis.connection.lettuce.LettuceConnectionFactoryTests
- `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[387,59]` — cannot find symbol | symbol:   variable KqueueProvider | location: class org.springframework.data.redis.connection.lettuce.LettuceConnectionFactoryTests
- `src/test/java/org/springframework/data/redis/test/extension/LettuceTestClientResources.java:[49,130]` — <anonymous org.springframework.data.redis.test.extension.LettuceTestClientResources$1> is not abstract and does not override abstract method subscribe(java.util.function.Consumer<io.lettuce.core.event.Event>) in io.lettuce.core.event.EventBus
- `src/test/java/org/springframework/data/redis/test/extension/LettuceTestClientResources.java:[50,25]` — method does not override or implement a method from a supertype

## Static scan of the SDR source

- References to the removed types or their package in `src/` and `pom.xml`: 0
- Uses of `clientTracking` / `TrackingArgs`: 0
- Imports from `io.lettuce.core.support`: AsyncConnectionPoolSupport, AsyncPool, BoundedPoolConfig, CommonsPool2ConfigConverter, ConnectionPoolSupport

## Test outcomes

No test ran in any of the three runs, so there is nothing to compare test by test.

## Analysis notes

Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-4.2.x`.

**Cause of the failure: other Lettuce 8.0 API changes, in SDR test sources only.** SDR production sources
compile against Lettuce 8.0 with both jars. Test compilation stops on two things:

- `LettuceConnectionFactoryTests` imports `io.lettuce.core.EpollProvider` and `io.lettuce.core.KqueueProvider`.
  In Lettuce 8.0 these exist only as `io.lettuce.core.resource.EpollProvider` / `KqueueProvider`.
- `LettuceTestClientResources` creates an anonymous `EventBus` that overrides `Flux<Event> get()`.
  In Lettuce 8.0 `EventBus` requires `subscribe(Consumer<Event>)` (added in 7.8) and no longer declares `get()`.
  This class provides the shared client resources for most Lettuce integration tests.

**Where the two changes come from in Lettuce.**

- `io.lettuce.core.EpollProvider` / `KqueueProvider` have been deprecated since 6.0 in favour of the classes in
  `io.lettuce.core.resource` and were deleted on `main` by "Remove deprecated io.lettuce.core.EpollProvider and
  KqueueProvider (#4040)" (`4815b25d0`, 2026-11-27).
- `EventBus.get()` was deprecated in 7.8 ("scheduled for removal in Lettuce 8.0") and deleted by "Make 'Project
  Reactor' not required (#3731)" (`f50e956f5`, 2026-10-14). The same commit turned `subscribe(Consumer<Event>)`
  from a default method into an abstract one, so every custom `EventBus` must now implement it.

**These six errors are the whole compile problem on this line.** With the two test files adapted (5 lines,
`sdr-patches/sdr-4.2.0-test-sources.patch`), the full test tree compiles and runs against both jars; that is
the line `sdr-4.2.x-patched`. SDR `main` still contains the old code and fails the same way
(`../sdr-main/verdict.md`).

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown on this line.** No test ran with either jar, because unmodified SDR test sources
do not compile. The same release is tested with patched test sources (and nothing else changed) on the line
`sdr-4.2.x-patched`: see `../sdr-4.2.x-patched/verdict.md`, where SDR's full suite ran with both jars.


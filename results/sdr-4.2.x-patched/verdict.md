# Verdict: sdr-4.2.x-patched

> **Patched SDR, test sources only.** These runs use SDR `4.2.0` with `sdr-patches/sdr-4.2.0-test-sources.patch` applied: 2 file(s) under
> `src/test/` are changed, 0 outside it. SDR production sources and the build are exactly as released.
> The verdict is about released SDR production code exercised by adapted tests, not about an unmodified
> SDR checkout (for that, see the line without the `-patched` suffix).

**no impact**

- What fails: —
- SDR: `4.2.0` at `5c390dbd32aa` (pins Lettuce `7.8.0.RELEASE`) **plus `sdr-patches/sdr-4.2.0-test-sources.patch`**: 2 test file(s) modified, 0 file(s) modified outside `src/test/` (before and after each run: 0 / 0)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | SUCCESS | compiles, tests pass | 0 | 27067 | 24695 | 0 | 0 | 2372 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | SUCCESS | compiles, tests pass | 0 | 27067 | 24695 | 0 | 0 | 2372 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | SUCCESS | compiles, tests pass | 0 | 27067 | 24695 | 0 | 0 | 2372 |

## Compile errors

None in any run.

## Static scan of the SDR source

- References to the removed types or their package in `src/` and `pom.xml`: 0
- Uses of `clientTracking` / `TrackingArgs`: 0
- Imports from `io.lettuce.core.support`: AsyncConnectionPoolSupport, AsyncPool, BoundedPoolConfig, CommonsPool2ConfigConverter, ConnectionPoolSupport

## Test outcomes

- Flaky in baseline (run1 != run2, excluded): 0
- Pre-existing failures (same in both baselines and trimmed): 0
- Differences between baseline and trimmed on stable tests: 0

## Analysis notes

Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-4.2.x-patched`.

**What this line is.** SDR `4.2.0` does not compile its tests against Lettuce 8.0 (see `../sdr-4.2.x/verdict.md`).
This line applies `sdr-patches/sdr-4.2.0-test-sources.patch`, which adapts two test files to two unrelated
Lettuce 8.0 API changes, and then runs SDR's own suite. Nothing outside `src/test/` is changed: the SDR
production code under test is exactly the 4.2.0 release, compiled against each Lettuce jar. The scripts
check this before and after every run and refuse a patch that touches anything else.

**What the patch changes** (5 lines of code, both equivalent in behaviour to the original):

- `LettuceConnectionFactoryTests`: `EpollProvider` and `KqueueProvider` are imported from
  `io.lettuce.core.resource` instead of `io.lettuce.core`. The test still uses them only for
  `assumeTrue(EpollProvider.isAvailable() || KqueueProvider.isAvailable())`.
- `LettuceTestClientResources`: the anonymous no-op `EventBus` implements `subscribe(Consumer<Event>)` and
  returns a no-op `Subscription`, instead of `Flux<Event> get()` returning `Flux.empty()`. Either way the
  bus delivers no events and ignores `publish`.

**Result.** All three runs executed the full suite for real (3:39, 3:52 and 3:57 minutes, build cache
disabled): 27,067 test cases, 24,695 passed, 0 failed, 0 errored, 2,372 skipped, with the same outcome for
every single test case in `baseline-run1`, `baseline-run2` and `trimmed-run`. No test was flaky. About
10,600 of the test cases are in classes that are Lettuce-specific or run with a Lettuce connection factory.

**The skipped tests are skipped identically in all three runs** and for reasons unrelated to the Lettuce jar:
JUnit assumptions and driver conditions (tests written for Jedis only, 78 + 30), long-running tests that need
`-DrunLongTests=true` (338), features the test marks as unsupported in a mode (for example pipelining in
cluster mode), and tests disabled with a reference to an upstream issue.

**An earlier pass of this line was discarded.** SDR's build ships a build cache; with identical inputs it
replayed the test goal, so the first `baseline-run2` finished in 9 seconds with the reports of
`baseline-run1`. The cache is now disabled for every run and a run with a cache hit is rejected
(`docs/experiment1.md`).


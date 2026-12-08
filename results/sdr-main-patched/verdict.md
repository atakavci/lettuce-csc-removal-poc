# Verdict: sdr-main-patched

> **Patched SDR, test sources only.** These runs use SDR `main@799a4dbeeba5` with `sdr-patches/sdr-main-test-sources.patch` applied: 2 file(s) under
> `src/test/` are changed, 0 outside it. SDR production sources and the build are unchanged.
> The verdict is about unchanged SDR production code exercised by adapted tests, not about an unmodified
> SDR checkout (for that, see the line without the `-patched` suffix).

**no impact**

- What fails: —
- SDR: `main@799a4dbeeba5` at `799a4dbeeba5` (pins Lettuce `7.8.0.RELEASE`) **plus `sdr-patches/sdr-main-test-sources.patch`**: 2 test file(s) modified, 0 file(s) modified outside `src/test/` (before and after each run: 0 / 0)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | SUCCESS | compiles, tests pass | 0 | 27068 | 24752 | 0 | 0 | 2316 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | SUCCESS | compiles, tests pass | 0 | 27068 | 24752 | 0 | 0 | 2316 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | SUCCESS | compiles, tests pass | 0 | 27068 | 24752 | 0 | 0 | 2316 |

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

Hand-written for the pinned run (Lettuce `62da7d23283d`, SDR `main` at `799a4dbeeba5`, run on 2026-12-10); regenerate the facts above with `make run LINE=sdr-main-patched`.

**What this line is.** SDR `main` at commit `799a4dbeeba5` does not compile its tests against Lettuce 8.0
(see `../sdr-main/verdict.md`). This line applies `sdr-patches/sdr-main-test-sources.patch` and then runs
SDR's own suite. The patch makes the same change to the same two test files as on 4.2.0 (imports of
`EpollProvider`/`KqueueProvider`, and the no-op `EventBus` in `LettuceTestClientResources`); the 4.2.0 patch
applies to this commit unchanged. Nothing outside `src/test/` is touched: the SDR production code under test
is exactly that of the commit.

**A snapshot build.** `main` is version `4.3.0-SNAPSHOT`, and Maven downloaded its Spring Data snapshot
dependencies from `https://repo.spring.io/snapshot`. All three runs used the same builds:
`spring-data-parent` `4.3.0-20261209.093614-7`, `spring-data-commons` `4.3.0-20261209.093613-6` and
`spring-data-keyvalue` `4.3.0-20261209.093619-4`. A later run resolves whatever Spring has published by then.

**Result.** All three runs executed the full suite for real (2:07, 2:18 and 2:26 minutes, build cache
disabled): 27,068 test cases, 24,752 passed, 0 failed, 0 errored, 2,316 skipped, with the same outcome for
every single test case in `baseline-run1`, `baseline-run2` and `trimmed-run`. No test was flaky. About
10,600 of the test cases are in classes that are Lettuce-specific or run with a Lettuce connection factory.

**The skipped tests are skipped identically in all three runs**, for the same reasons as on 4.2.0: JUnit
assumptions and driver conditions, long-running tests, and features a test marks as unsupported in a mode.


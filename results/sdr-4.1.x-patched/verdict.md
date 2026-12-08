# Verdict: sdr-4.1.x-patched

> **Patched SDR, test sources only.** These runs use SDR `4.1.3` with `sdr-patches/sdr-4.1.3-test-sources.patch` applied: 2 file(s) under
> `src/test/` are changed, 0 outside it. SDR production sources and the build are exactly as released.
> The verdict is about released SDR production code exercised by adapted tests, not about an unmodified
> SDR checkout (for that, see the line without the `-patched` suffix).

**no impact**

- What fails: 4 test(s) fail the same way with baseline and trimmed; first: `connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelShouldAcknowledgeAndDeleteEntries()[1]`
- SDR: `4.1.3` at `bfcb38807724` (pins Lettuce `7.5.2.RELEASE`) **plus `sdr-patches/sdr-4.1.3-test-sources.patch`**: 2 test file(s) modified, 0 file(s) modified outside `src/test/` (before and after each run: 0 / 0)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | compiles, tests fail (`maven-surefire-plugin:test`) | 0 | 26374 | 24000 | 4 | 0 | 2370 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | compiles, tests fail (`maven-surefire-plugin:test`) | 0 | 26374 | 24000 | 4 | 0 | 2370 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | FAILURE | compiles, tests fail (`maven-surefire-plugin:test`) | 0 | 26374 | 24000 | 4 | 0 | 2370 |

## Compile errors

None in any run.

## Static scan of the SDR source

- References to the removed types or their package in `src/` and `pom.xml`: 0
- Uses of `clientTracking` / `TrackingArgs`: 0
- Imports from `io.lettuce.core.support`: AsyncConnectionPoolSupport, AsyncPool, BoundedPoolConfig, CommonsPool2ConfigConverter, ConnectionPoolSupport

## Test outcomes

- Flaky in baseline (run1 != run2, excluded): 0
- Pre-existing failures (same in both baselines and trimmed): 4
- Differences between baseline and trimmed on stable tests: 0

### Pre-existing failures

- `org.springframework.data.redis.connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelShouldAcknowledgeAndDeleteEntries()[1]`: fail — java.lang.AssertionError: expectation "expectComplete" failed (expected: onComplete(); actual: onNext(MapBackedRecord{recordId=1796722044115-1, kvMap={java.nio.HeapByteBuffer[pos=0 lim=5 cap=5]=java.nio.HeapByteBuffer[pos=0 lim=7 cap=7]}}))
- `org.springframework.data.redis.connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelShouldAcknowledgeAndDeleteEntries()[2]`: fail — java.lang.AssertionError: expectation "expectComplete" failed (expected: onComplete(); actual: onNext(MapBackedRecord{recordId=1796722045812-1, kvMap={java.nio.HeapByteBuffer[pos=0 lim=5 cap=5]=java.nio.HeapByteBuffer[pos=0 lim=7 cap=7]}}))
- `org.springframework.data.redis.connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelWithStringIdsShouldWork()[1]`: fail — java.lang.AssertionError: expectation "expectComplete" failed (expected: onComplete(); actual: onNext(MapBackedRecord{recordId=1796722042890-0, kvMap={java.nio.HeapByteBuffer[pos=0 lim=5 cap=5]=java.nio.HeapByteBuffer[pos=0 lim=7 cap=7]}}))
- `org.springframework.data.redis.connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelWithStringIdsShouldWork()[2]`: fail — java.lang.AssertionError: expectation "expectComplete" failed (expected: onComplete(); actual: onNext(MapBackedRecord{recordId=1796722044582-1, kvMap={java.nio.HeapByteBuffer[pos=0 lim=5 cap=5]=java.nio.HeapByteBuffer[pos=0 lim=7 cap=7]}}))

## Analysis notes

Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-4.1.x-patched`.

**What this line is.** SDR `4.1.3` does not compile its tests against Lettuce 8.0 (see `../sdr-4.1.x/verdict.md`).
This line applies `sdr-patches/sdr-4.1.3-test-sources.patch` and then runs SDR's own suite. The patch makes the
same change to the same two test files as on 4.2.0 (imports of `EpollProvider`/`KqueueProvider`, and the no-op
`EventBus` in `LettuceTestClientResources`); the 4.2.0 patch applies to 4.1.3 unchanged. Nothing outside
`src/test/` is touched: the SDR production code under test is exactly the 4.1.3 release.

**Result.** All three runs executed the full suite for real (3:21, 3:30 and 3:16 minutes, build cache
disabled): 26,374 test cases, 24,000 passed, 4 failed, 2,370 skipped, with the same outcome for every single
test case in `baseline-run1`, `baseline-run2` and `trimmed-run`. No test was flaky.

**The four failures are a Lettuce 8.0 effect, not an effect of the removal.** They are the two parameterised
variants of `LettuceReactiveStreamCommandsIntegrationTests#xAckDelShouldAcknowledgeAndDeleteEntries` and
`#xAckDelWithStringIdsShouldWork`, and they fail with the baseline jar exactly as with the trimmed jar.

- Each test adds two stream entries, reads them with `XREADGROUP` and asserts `expectNextCount(1)`. With Lettuce
  8.0 the read returns both entries, so the assertion fails on the second one.
- A control run of unmodified SDR 4.1.3 with its pinned Lettuce `7.5.2.RELEASE` passes all 26,374 tests
  (24,004 passed, 0 failed; see `../sdr-4.1.x/verdict.md`), so the difference comes from the Lettuce version.
- SDR 4.2.0 has the same tests with `expectNextCount(2)` and an identical `read()` implementation, and they
  pass on Lettuce 8.0. Lettuce changed between 7.5.2 and 7.8.0; the likely commit is "Fix streams response
  parsing (#3801)" (`369401cc1`). The 4.1.3 tests encode the older count.

**The skipped tests are skipped identically in all three runs**, for the same reasons as on 4.2.0: JUnit
assumptions and driver conditions, long-running tests, and features a test marks as unsupported in a mode.


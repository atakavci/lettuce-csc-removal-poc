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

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

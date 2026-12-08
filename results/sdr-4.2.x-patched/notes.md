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

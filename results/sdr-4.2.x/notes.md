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

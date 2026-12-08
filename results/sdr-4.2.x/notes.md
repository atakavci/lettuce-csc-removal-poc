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

**These six errors are the whole compile problem on this line (what-if check, 2026-12-08).** On a scratch copy
of the 4.2.0 sources, outside this repository and never used for a verdict, two test files were changed
(5 lines): the two imports in `LettuceConnectionFactoryTests` now point to `io.lettuce.core.resource`, and the
anonymous `EventBus` in `LettuceTestClientResources` implements `subscribe(Consumer<Event>)` (returning a no-op
`Subscription`) instead of `get()`. With that, `./mvnw clean test-compile -Pci` succeeds against both
`8.0.0-BASELINE` and `8.0.0-TRIMMED` (989 test classes each). SDR `main` and the `4.2.x` branch head still
contained the old code on 2026-12-01, so they are expected to fail the same way.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown.** No test ran with either jar, so "runs" was not exercised by a test run on
this line. The jar diff makes a behaviour change from the removal implausible (no remaining Lettuce class
changed, and SDR never names the removed classes), but that is an argument, not a test result.

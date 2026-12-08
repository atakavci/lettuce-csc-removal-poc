Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-4.1.x`.

**Cause of the failure: other Lettuce 8.0 API changes, in SDR test sources only.** SDR production sources
compile against Lettuce 8.0 with both jars. Test compilation stops on two things:

- `LettuceConnectionFactoryTests` imports `io.lettuce.core.EpollProvider` and `io.lettuce.core.KqueueProvider`.
  In Lettuce 8.0 these exist only as `io.lettuce.core.resource.EpollProvider` / `KqueueProvider`.
- `LettuceTestClientResources` creates an anonymous `EventBus` that overrides `Flux<Event> get()`.
  In Lettuce 8.0 `EventBus` requires `subscribe(Consumer<Event>)` (added in 7.8) and no longer declares `get()`.
  This class provides the shared client resources for most Lettuce integration tests.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown on this line.** No test ran with either jar, because unmodified SDR test sources
do not compile. The same release is tested with patched test sources (and nothing else changed) on the line
`sdr-4.1.x-patched`: see `../sdr-4.1.x-patched/verdict.md`, where SDR's full suite ran with both jars.

**Control run with the pinned Lettuce.** One extra run of this unmodified checkout was made with
the Lettuce version SDR 4.1.3 pins (`7.5.2.RELEASE`): 26,374 tests, 24,004 passed, 0 failed. It is not part of
the verdict; it is the reference that shows which failures on `sdr-4.1.x-patched` come from Lettuce 8.0.

Hand-written for the pinned run (Lettuce `62da7d23283d`, SDR `main` at `799a4dbeeba5`, run on 2026-12-10); regenerate the facts above with `make run LINE=sdr-main`.

**What this line is.** SDR `main` at commit `799a4dbeeba5` (2026-12-09), version `4.3.0-SNAPSHOT`, sources
untouched. Unlike the release lines it is a snapshot build: Maven downloaded its Spring Data snapshot
dependencies from `https://repo.spring.io/snapshot`. The builds used were `spring-data-parent`
`4.3.0-20261209.093614-7`, `spring-data-commons` `4.3.0-20261209.093613-6` and `spring-data-keyvalue`
`4.3.0-20261209.093619-4`. `main` pins the same Lettuce as 4.2.0 (`7.8.0.RELEASE`).

**Cause of the failure: the same two Lettuce 8.0 API changes as on 4.2.0, in SDR test sources only.** SDR
production sources compile against Lettuce 8.0 with both jars. Test compilation stops on the same six
errors as on `sdr-4.2.x`: `LettuceConnectionFactoryTests` imports `EpollProvider` and `KqueueProvider` from
`io.lettuce.core`, and `LettuceTestClientResources` overrides `EventBus.get()`. Both are explained in
`../sdr-4.2.x/verdict.md`.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown on this line.** No test ran with either jar, because unmodified SDR test sources
do not compile. The same commit is tested with patched test sources (and nothing else changed) on the line
`sdr-main-patched`: see `../sdr-main-patched/verdict.md`, where SDR's full suite ran with both jars.

Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-3.5.x`.

**Cause of the failure: Kotlin toolchain mismatch, before any Java source is compiled.** SDR 3.5.13 compiles
its Kotlin extensions with Kotlin 1.9.25. Lettuce 8.0 is built with Kotlin 2.4.21 and ships
`META-INF/lettuce-core.kotlin_module` with metadata version 2.2.0, which the 1.9 compiler refuses to read.
The build stops in `kotlin-maven-plugin:compile` with both jars, so javac never runs on this line and
further Java-level incompatibilities (such as those seen on 4.0.x) stay hidden behind it.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown.** No test ran with either jar, so "runs" was not exercised by a test run on
this line. The jar diff makes a behaviour change from the removal implausible (no remaining Lettuce class
changed, and SDR never names the removed classes), but that is an argument, not a test result.

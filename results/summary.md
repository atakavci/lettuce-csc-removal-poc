# Summary

Lettuce `62da7d23283d` (`8.0.0-SNAPSHOT`), built twice: `8.0.0-BASELINE` and `8.0.0-TRIMMED`.
The two jars differ only by the removed classes and version metadata (see `lettuce/jar-diff.txt`).

| SDR line | Baseline | Trimmed | Verdict | What fails (one line + reference) |
|---|---|---|---|---|
| `sdr-main` (`main@799a4dbeeba5`, pins Lettuce `7.8.0.RELEASE`) | fail | fail | pre-existing break | test sources do not compile: 6 error(s), same set with baseline and trimmed; first: `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[22,23]` cannot find symbol \| symbol:   class EpollProvider \| location: package io.lettuce.core |
| `sdr-main-patched` (`main@799a4dbeeba5` **+ test-source patch**, pins Lettuce `7.8.0.RELEASE`) | pass | pass | no impact | — |
| `sdr-4.2.x` (`4.2.0`, pins Lettuce `7.8.0.RELEASE`) | fail | fail | pre-existing break | test sources do not compile: 6 error(s), same set with baseline and trimmed; first: `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[22,23]` cannot find symbol \| symbol:   class EpollProvider \| location: package io.lettuce.core |
| `sdr-4.2.x-patched` (`4.2.0` **+ test-source patch**, pins Lettuce `7.8.0.RELEASE`) | pass | pass | no impact | — |
| `sdr-4.1.x` (`4.1.3`, pins Lettuce `7.5.2.RELEASE`) | fail | fail | pre-existing break | test sources do not compile: 6 error(s), same set with baseline and trimmed; first: `src/test/java/org/springframework/data/redis/connection/lettuce/LettuceConnectionFactoryTests.java:[22,23]` cannot find symbol \| symbol:   class EpollProvider \| location: package io.lettuce.core |
| `sdr-4.1.x-patched` (`4.1.3` **+ test-source patch**, pins Lettuce `7.5.2.RELEASE`) | fail | fail | no impact | 4 test(s) fail the same way with baseline and trimmed; first: `connection.lettuce.LettuceReactiveStreamCommandsIntegrationTests#xAckDelShouldAcknowledgeAndDeleteEntries()[1]` |
| `sdr-4.0.x` (`4.0.9`, pins Lettuce `6.8.2.RELEASE`) | fail | fail | pre-existing break | production sources do not compile: 11 error(s), same set with baseline and trimmed; first: `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceClusterKeyCommands.java:[111,129]` incompatible types: byte @org.jspecify.annotations.NonNull [] cannot be converted to java.lang.String |
| `sdr-3.5.x` (`3.5.13`, pins Lettuce `6.6.0.RELEASE`) | fail | fail | pre-existing break | production sources do not compile: 1 error(s), same set with baseline and trimmed; first: `~/.m2/repository/io/lettuce/lettuce-core/<lettuce-version>/lettuce-core-<lettuce-version>.jar!/META-INF/lettuce-core.kotlin_module:[-1,-1]` Module was compiled with an incompatible version of Kotlin. The binary version of its metadata is 2.2.0, expec |

`sdr-main-patched` runs from a **patched copy of SDR**: `sdr-patches/sdr-main-test-sources.patch` changes test sources only (nothing outside `src/test/`).
SDR production sources and the build are unchanged. Every other line uses unmodified SDR sources.

`sdr-4.2.x-patched` runs from a **patched copy of SDR**: `sdr-patches/sdr-4.2.0-test-sources.patch` changes test sources only (nothing outside `src/test/`).
SDR production sources and the build are as released. Every other line uses unmodified SDR sources.

`sdr-4.1.x-patched` runs from a **patched copy of SDR**: `sdr-patches/sdr-4.1.3-test-sources.patch` changes test sources only (nothing outside `src/test/`).
SDR production sources and the build are as released. Every other line uses unmodified SDR sources.

Failures that occur with both the baseline and the trimmed jar are pre-existing and are not blamed on the removal.
Verdict rules are listed at the top of `scripts/compare.py`; details per line are in `<line>/verdict.md`.

- Compile errors that appear only with the trimmed jar, over all lines: **0**
- Lines where tests ran and could be compared: **3 of 8**

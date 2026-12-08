Hand-written for the pinned run (Lettuce `62da7d23283d`); regenerate the facts above with `make run LINE=sdr-4.0.x`.

**Cause of the failure: other Lettuce 8.0 API changes, in SDR production sources.** SDR 4.0.9 is built for
Lettuce 6.8 and does not compile against Lettuce 8.0 with either jar:

- `LettuceConverters` calls `RedisURI.getPassword()` and `RedisURI.getUsername()`, which Lettuce 8.0 no longer has
  (credentials are reached through the credentials provider).
- `LettuceKeyCommands`, `LettuceClusterKeyCommands`, `LettuceReactiveKeyCommands` and
  `LettuceReactiveClusterKeyCommands` call `keys(pattern)` with a `byte[]` / `ByteBuffer` pattern.
  Lettuce 8.0 only keeps `keys(String pattern)`.

**Why this is not blamed on the removal.** The baseline jar (nothing removed) fails in exactly the same
way, the SDR source has no reference to any of the six removed types, and the baseline and trimmed jars
are byte-identical except for the removed classes and version metadata (`results/lettuce/jar-diff.txt`).

**What could not be shown on this line.** No test ran with either jar, and a test-source patch cannot change
that here: SDR production code itself does not build against Lettuce 8.0. The released binary of this SDR
version is exercised with both jars in experiment 2 (`exp2-released-binaries/`), with identical outcomes.

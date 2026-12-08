# Verdict: sdr-4.0.x

**pre-existing break**

- What fails: production sources do not compile: 11 error(s), same set with baseline and trimmed; first: `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceClusterKeyCommands.java:[111,129]` incompatible types: byte @org.jspecify.annotations.NonNull [] cannot be converted to java.lang.String
- SDR: `4.0.9` at `3fba0a3ba939` (pins Lettuce `6.8.2.RELEASE`), source untouched (0 modified files before, 0 after each run)
- Redis: `redis:8.6.2`; JDK: openjdk version "17.0.21.1" 2026-11-17
- Command (identical for all three runs apart from the version): `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Ddevelocity.cache.local.enabled=false -Ddevelocity.cache.remote.enabled=false -Dlettuce=<version>`
- Version override: -Dlettuce=<version> (the <lettuce> property of SDR's pom.xml)

## Runs

| Run | Lettuce on classpath | Build | Stage reached | Compile errors | Tests | Pass | Fail | Error | Skipped |
|---|---|---|---|---|---|---|---|---|---|
| baseline-run1 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources do not compile (`maven-compiler-plugin:compile`) | 11 | 0 | 0 | 0 | 0 | 0 |
| baseline-run2 | `io.lettuce:lettuce-core:jar:8.0.0-BASELINE:compile` | FAILURE | production sources do not compile (`maven-compiler-plugin:compile`) | 11 | 0 | 0 | 0 | 0 | 0 |
| trimmed-run | `io.lettuce:lettuce-core:jar:8.0.0-TRIMMED:compile` | FAILURE | production sources do not compile (`maven-compiler-plugin:compile`) | 11 | 0 | 0 | 0 | 0 | 0 |

## Compile errors

- baseline-run1: 11, baseline-run2: 11, trimmed-run: 11
- Only with the trimmed jar (would be an API break): 0
- Only with the baseline jar: 0
- Errors that mention a removed type: 0

Errors with the baseline jar (the trimmed run reports exactly the same set):

- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceClusterKeyCommands.java:[111,129]` — incompatible types: byte @org.jspecify.annotations.NonNull [] cannot be converted to java.lang.String
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[476,49]` — cannot find symbol | symbol:   method getPassword() | location: variable sentinelNodeRedisUri of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[477,95]` — cannot find symbol | symbol:   method getPassword() | location: variable sentinelNodeRedisUri of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[490,49]` — cannot find symbol | symbol:   method getUsername() | location: variable redisURI of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[491,64]` — cannot find symbol | symbol:   method getUsername() | location: variable redisURI of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[494,29]` — cannot find symbol | symbol:   method getPassword() | location: variable redisURI of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceConverters.java:[495,64]` — cannot find symbol | symbol:   method getPassword() | location: variable redisURI of type io.lettuce.core.RedisURI
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceKeyCommands.java:[129,52]` — incompatible types: cannot infer type-variable(s) R,E,T1 | (argument mismatch; invalid method reference | incompatible types: io.lettuce.core.cluster.api.async.RedisClusterAsyncCommands<byte[],byte[]> cannot be converted to io.lettuce.core.output.KeyStreamingChannel)
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceReactiveClusterKeyCommands.java:[65,41]` — incompatible types: java.nio.ByteBuffer cannot be converted to java.lang.String
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceReactiveClusterKeyCommands.java:[66,24]` — incompatible types: reactor.core.publisher.Mono<java.lang.Object> cannot be converted to reactor.core.publisher.Mono<java.util.List<java.nio.ByteBuffer>>
- `src/main/java/org/springframework/data/redis/connection/lettuce/LettuceReactiveKeyCommands.java:[128,41]` — incompatible types: java.nio.ByteBuffer cannot be converted to java.lang.String

## Static scan of the SDR source

- References to the removed types or their package in `src/` and `pom.xml`: 0
- Uses of `clientTracking` / `TrackingArgs`: 0
- Imports from `io.lettuce.core.support`: AsyncConnectionPoolSupport, AsyncPool, BoundedPoolConfig, CommonsPool2ConfigConverter, ConnectionPoolSupport

## Test outcomes

No test ran in any of the three runs, so there is nothing to compare test by test.

## Analysis notes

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


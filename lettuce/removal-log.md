# Lettuce removal log

## Base

- Repository: `https://github.com/redis/lettuce.git`, branch `main`
- Base commit: `62da7d23283d8f1c26ae0f636f03820f1c4451d6` (2026-12-08), version `8.0.0-SNAPSHOT`
- JDK 17, Maven wrapper 3.9.16
- Nothing was committed or pushed in the Lettuce checkout. The removals are staged or working-tree changes only.

## Package check

`src/main/java/io/lettuce/core/support/caching/` contained exactly the six expected types, all `@Deprecated` since 7.8:
`ClientSideCaching`, `CacheFrontend`, `CacheAccessor`, `MapCacheAccessor`, `RedisCache`, `DefaultRedisCache`.

## Changes

| # | File | Action | Class | Decided by |
|---|---|---|---|---|
| 1 | `src/main/java/io/lettuce/core/support/caching/CacheAccessor.java` | deleted | removal set | guideline |
| 2 | `src/main/java/io/lettuce/core/support/caching/CacheFrontend.java` | deleted | removal set | guideline |
| 3 | `src/main/java/io/lettuce/core/support/caching/ClientSideCaching.java` | deleted | removal set | guideline |
| 4 | `src/main/java/io/lettuce/core/support/caching/DefaultRedisCache.java` | deleted | removal set | guideline |
| 5 | `src/main/java/io/lettuce/core/support/caching/MapCacheAccessor.java` | deleted | removal set | guideline |
| 6 | `src/main/java/io/lettuce/core/support/caching/RedisCache.java` | deleted | removal set | guideline |
| 7 | `src/test/java/io/lettuce/core/support/caching/ClientsideCachingIntegrationTests.java` | deleted (whole class) | needs a decision | user (Decision 1) |
| 8 | `docs/new-features.md` line 84 | deleted the "Deprecated the server-assisted client-side caching support …" list item | mechanical (docs about the types) | agent, per guideline |

No other reference exists in the checkout: no production class outside the package, no public signature,
no Kotlin source, no `module-info` or resource file, no other docs page or example mentions the six types.
A repository-wide search after the change returns zero hits.

## Decisions

**Decision 1: `ClientsideCachingIntegrationTests` (mixed test class).**
The class holds three tests that use the removed types (`serverAssistedCachingShouldFetchValueFromRedis`,
`serverAssistedCachingShouldExpireValueFromRedis`, `serverAssistedCachingShouldUseValueLoader`) and two that
only exercise raw `CLIENT TRACKING` / `CLIENT CACHING` (`clientCachingResp2`, `clientCachingResp3`).
Options offered: keep the two tracking tests in place; delete the whole class; keep the two and move the class.
**The user chose: delete the whole class.** Consequence: the two raw `CLIENT TRACKING` tests are gone with it.
This does not change the jar or any SDR result.

## Version handling (not part of `trimmed.patch`)

The only other edit is the project `<version>` in `pom.xml`, set before each install and not kept:

- `8.0.0-BASELINE`: base commit, no removals.
- `8.0.0-TRIMMED`: base commit plus the changes above.

## Builds

Command for both: `./mvnw -B -ntp -DskipTests clean install`
(`-DskipTests` compiles production and test sources but does not run Lettuce's own tests).

| Jar | Result | Classes in jar | `io/lettuce/core/support/caching/*.class` |
|---|---|---|---|
| `io.lettuce:lettuce-core:8.0.0-BASELINE` | BUILD SUCCESS | 2014 | 7 |
| `io.lettuce:lettuce-core:8.0.0-TRIMMED` | BUILD SUCCESS | 2007 | 0 |

Both are installed in the default `~/.m2/repository` only. The entry-by-entry diff of the two jars is in
[`../results/lettuce/jar-diff.txt`](../results/lettuce/jar-diff.txt): apart from the seven class files, only
`MANIFEST.MF`, `pom.properties` and `pom.xml` differ (they carry the version).

## Rebuilding the trimmed state

`make setup` does all of this without asking again:

1. clones Lettuce at the commit pinned in `poc.lock`,
2. installs the baseline jar,
3. runs [`../scripts/trim.sh`](../scripts/trim.sh), which applies the changes above by rule and stops if it
   meets anything outside them (other types in the package, other test classes, surviving references),
4. installs the trimmed jar and reports whether the resulting diff is identical to `trimmed.patch`.

By hand, on the pinned commit: `git apply lettuce/trimmed.patch`, set the version, run the build command.

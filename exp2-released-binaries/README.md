# Experiment 2: released SDR binaries with swapped Lettuce jars

A second, independent check of the same question as the repository root: does Spring Data Redis (SDR)
keep working when Lettuce 8.0 removes the six types in `io.lettuce.core.support.caching`?

[Experiment 1](../docs/experiment1.md) builds SDR from source and runs SDR's own test suite. This experiment does
not build SDR at all. It takes the **released SDR binaries from Maven Central** and runs an application
that uses SDR with Lettuce against live Redis endpoints, changing nothing but the Lettuce jar on the
classpath.

## Method

For each SDR release in [`lines.conf`](lines.conf):

1. The application in [`app/`](app) is compiled **once**, against the released `spring-data-redis` jar and
   the Lettuce version that release pins, as an application built for that release would be.
2. The same compiled classes run four times, each time on freshly started Redis endpoints:

| Run | Lettuce jar on the classpath | Purpose |
|---|---|---|
| `pinned` | the version the SDR release declares (6.6.0 to 7.8.0) | control: the scenarios work as expected |
| `baseline-run1` | `8.0.0-BASELINE` (Lettuce `main`, nothing removed) | Lettuce 8.0 without the removal |
| `baseline-run2` | `8.0.0-BASELINE` again | detects scenarios that are unstable on their own |
| `trimmed` | `8.0.0-TRIMMED` (the six types removed) | the removal |

The classpath for each run is resolved by Maven from the SDR release and that Lettuce jar, so Lettuce's own
dependencies (netty, and reactor-core where Lettuce still requires it) follow the Lettuce version. Each run
records which jars it actually loaded and how many of the six removed types are on its classpath.

**Reading the result.** `trimmed` is compared with the two baseline runs: any difference would come from the
removal. `pinned` compared with the baseline shows what Lettuce 8.0 itself changes for a released SDR
binary; that is not caused by the removal and is reported separately.

## The application

A plain Java program (no Spring Boot) with 60 scenarios, each a small use of SDR followed by checks on the
result. One scenario failing never stops the others; linkage errors such as `NoSuchMethodError` are caught
and reported per scenario.

| Group | What it covers |
|---|---|
| `standalone.*` | `LettuceConnectionFactory` lifecycle, shared and dedicated connections, database selection, client name, `ClientOptions` (RESP2/RESP3, socket and timeout options, auto-reconnect), custom `ClientResources`, command timeout and exception translation, connect failure, pooling with commons-pool2, pipelining flush policy |
| `ops.*` | `RedisTemplate` on strings, hashes, lists, sets, sorted sets, geo, HyperLogLog, streams, keyspace commands (`KEYS`, `SCAN`), JDK-serialized objects, pipelining, `MULTI`/`EXEC`, Lua scripts, raw commands |
| `pubsub.*`, `stream.*` | `RedisMessageListenerContainer` (channel and pattern), `StreamMessageListenerContainer` |
| `reactive.*` | `ReactiveStringRedisTemplate`: values, collections, `KEYS`/`SCAN`, scripts, reactive Pub/Sub |
| `auth.*`, `config.*` | password, ACL user, wrong password, configuration from `redis://` and `redis-sentinel://` URIs |
| `sentinel.*`, `masterreplica.*` | `RedisSentinelConfiguration`, `RedisSentinelConnection`, `ReadFrom` replica reads with static and discovered master/replica topologies |
| `cluster.*` | topology, cross-slot `MSET`/`MGET`/`DEL`, collections, `KEYS`/`SCAN` over all nodes, per-node operations, pipelining, scripts, streams, Pub/Sub, reactive, topology refresh options, replica reads, pooling |
| `spring.*` | `RedisCacheManager` (put, evict, invalidate, clear), repositories (`@RedisHash`, derived query on an `@Indexed` field), `RedisAtomicLong`, `RedisList`, `RedisMap` |

The Lettuce API the application touches directly is what SDR's configuration hands through:
`ClientOptions`, `ClusterClientOptions`, `ClusterTopologyRefreshOptions`, `SocketOptions`, `TimeoutOptions`,
`ProtocolVersion`, `ClientResources`, `ReadFrom`. It never uses the removed types, because SDR does not
expose them.

## Redis endpoints

[`docker/`](docker) starts one container (`sbe-redis`, image from `REDIS_IMAGE` in `../poc.lock`) with:

| Port | Endpoint |
|---|---|
| 6390 | standalone master |
| 6391 | replica of 6390 |
| 26390 | sentinel watching 6390 as `mymaster` |
| 6392 | server with a default password and an ACL user |
| 7390–7392 | cluster masters |
| 7393 | cluster replica of 7390 |

The ports differ from SDR's own test setup, so both experiments can run on one machine. To point the
application at other endpoints, pass the system properties listed in
[`app/src/main/java/poc/Env.java`](app/src/main/java/poc/Env.java).

## Run it

Prerequisites: everything experiment 1 needs, plus Maven on the `PATH`. The two Lettuce jars must be
installed first (`make setup` in the repository root).

```
./run.sh              # every SDR release in lines.conf: compile, 4 runs each, report
./run.sh 4.2.0        # one release
python3 report.py     # rebuild the reports from the output of a local run (no build, no Docker)
```

From the repository root: `make exp2` and `make exp2-report`.

## Results (run of 2026-12-08)

No scenario behaves differently with the trimmed jar than with the baseline jar, on any release.

- [`results/summary.md`](results/summary.md): one row per SDR release, and the scenarios that Lettuce 8.0
  itself breaks.
- `results/sdr-<version>/comparison.md`: verdict, what was on the classpath, baseline vs trimmed, Lettuce 8.0
  vs pinned, and the status of every scenario in all four runs.

The output of the individual runs is not kept in git. A run writes `results/sdr-<version>/<run>/results.tsv`
(scenario id, status, milliseconds, failure detail, description) and `classpath.txt` (the jar names on the
classpath of that run), and its raw application logs to `../work/exp2/`.

`4.0.9` and `3.5.13` are not binary compatible with Lettuce 8.0. They are kept only to show that the baseline
and the trimmed jar still behave identically there; remove their lines from `lines.conf` to skip them.

## Limits

- The scenarios are a broad sample of how SDR is used with Lettuce, not SDR's full API. Experiment 1's
  patched line runs SDR's own 27,000 tests for depth; this experiment adds unmodified released binaries.
- TLS, unix domain sockets, failover and resharding are not exercised.
- Running a binary built for Lettuce 6.6 to 7.8 on Lettuce 8.0 is not a supported combination; where it
  fails, it fails with the baseline jar too.
- One scenario needed a correction after the first full run: SDR 4.x writes to the cache asynchronously by
  default, and the cache scenario assumed each write was visible immediately. It failed at random, also with
  the pinned jar. It now waits for each effect; the results here are from the run after that fix.

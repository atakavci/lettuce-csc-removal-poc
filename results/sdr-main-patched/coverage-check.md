# Coverage check: sdr-main-patched (main@799a4dbeeba5)

> **Patched SDR, test sources only.** This checkout has `sdr-patches/sdr-main-test-sources.patch` applied; nothing outside `src/test/` is changed.

Source: SDR checkout `work/sdr-main-patched` (test sources patched, everything else untouched). Counts of executed tests come from `baseline-run1`.

## SDR tests that exercise Lettuce

- Test source files in total: 373
- In `connection/lettuce` (Lettuce-specific): 52
- Elsewhere but referencing Lettuce (template, listener, stream, cache, support tests run with a Lettuce factory): 49
- Test cases executed in those classes in `baseline-run1`: 10611 (997 skipped), out of 27068 test cases overall

## Scenarios with tests in the SDR source

| Scenario | Test classes | Test cases run | Skipped | Failed/errored (baseline) | Examples |
|---|---|---|---|---|---|
| Connections (standalone, factory lifecycle, shared/dedicated connection, unix socket, ACL/auth, client config) | 6 | 551 | 29 | 0 | `LettuceAclIntegrationTests`, `LettuceClientConfigurationUnitTests`, `LettuceConnectionFactoryTests` … |
| Commands, imperative (strings, hashes, lists, sets, zsets, geo, HLL, scripting, server, streams; converters) | 4 | 483 | 20 | 0 | `LettuceConnectionIntegrationTests`, `LettuceConvertersUnitTests`, `LettuceDefaultScriptExecutorTests` … |
| Pipelining and transactions | 8 | 1953 | 163 | 0 | `LettuceConnectionPipelineFlushOnEndIntegrationTests`, `LettuceConnectionPipelineIntegrationTests`, `LettuceConnectionPipelineTxFlushOnEndIntegrationTests` … |
| Pooling | 2 | 7 | 0 | 0 | `LettucePoolingClientConfigurationUnitTests`, `LettucePoolingConnectionProviderUnitTests` |
| Reactive commands (standalone) | 14 | 683 | 49 | 0 | `LettuceReactiveGeoCommandsIntegrationTests`, `LettuceReactiveHashCommandsIntegrationTests`, `LettuceReactiveHyperLogLogCommandsTests` … |
| Reactive commands (cluster) | 8 | 52 | 0 | 0 | `LettuceReactiveClusterCommandsIntegrationTests`, `LettuceReactiveClusterHyperLogLogCommandsIntegrationTests`, `LettuceReactiveClusterKeyCommandsIntegrationTests` … |
| Pub/Sub (imperative and reactive, listener containers, keyspace notifications) | 10 | 122 | 8 | 0 | `LettuceClusterKeyspaceNotificationsTests`, `LettuceReactivePubSubCommandsUnitTests`, `LettuceReactiveSubscriptionUnitTests` … |
| Cluster (imperative connection, topology, template) | 3 | 1043 | 266 | 0 | `LettuceClusterConnectionTests`, `LettuceClusterConnectionUnitTests`, `RedisClusterTemplateIntegrationTests` |
| Sentinel and master/replica | 3 | 415 | 22 | 0 | `LettuceSentinelConnectionUnitTests`, `LettuceSentinelIntegrationTests`, `StaticMasterReplicaConnectionProviderIntegrationTest` |
| Streams (listener container, receiver) | 4 | 1574 | 40 | 0 | `DefaultStreamOperationsIntegrationTests`, `LettuceReactiveStreamCommandsIntegrationTests`, `LettuceStreamMessageListenerContainerIntegrationTests` … |
| Template / cache / collections tests parameterised with a Lettuce factory | 43 | 14205 | 1477 | 0 | `DefaultGeoOperationsIntegrationTests`, `DefaultHashOperationsIntegrationTests`, `DefaultHyperLogLogOperationsIntegrationTests` … |

## Gaps (reported only, no tests added)

| Scenario SDR uses Lettuce for | Status | Detail |
|---|---|---|
| TLS / SSL connections | missing (integration) | Only configuration unit tests set `useSsl`/`SslOptions`; the Redis environment has no TLS endpoint and no test opens a TLS connection. |
| Reactive cluster commands | partial | Production classes without a dedicated reactive-cluster test class: `LettuceReactiveClusterGeoCommands`, `LettuceReactiveClusterHashCommands`, `LettuceReactiveClusterNumberCommands`, `LettuceReactiveClusterScriptingCommands`, `LettuceReactiveClusterSetCommands`, `LettuceReactiveClusterStreamCommands`. |
| Pooling | partial | Unit tests for pooling configuration and provider, plus pooled factories as a variant in integration tests. No integration test for pool exhaustion, borrow timeouts or `AsyncPool` under load. |
| Long-running tests | not run | 9 classes carry `@LongRunningTest` cases that need `-DrunLongTests=true`, which SDR's `make test` command does not set: `AbstractConnectionIntegrationTests`, `DefaultListOperationsIntegrationIntegrationTests`, `DefaultReactiveListOperationsIntegrationTests`, `DefaultValueOperationsIntegrationTests`, `LettuceConnectionIntegrationTests`, `PubSubResubscribeTests` …. |
| AOT runtime hints for Lettuce | not run | `RuntimeHintsTests`-tagged tests run only under the separate `runtimehints` profile. |
| JSON commands (`io.lettuce.core.json`) | covered | `RedisJsonTemplateIntegrationTests` (264 run, 2 skipped), `RedisJsonTemplateUnitTests` (17 run, 0 skipped) |
| Sentinel failover, cluster failover/resharding | missing | Tests connect to a static sentinel-managed master and a static 4-node cluster; no failover or topology change is triggered. |
| Reconnect / disconnect behaviour, timeouts | partial | Covered mostly by unit tests with mocked Lettuce connections; no network-fault integration test. |
| Client-side caching (`io.lettuce.core.support.caching`, `CLIENT TRACKING`) | not applicable | SDR production and test code contain 0 references to the removed types and 0 uses of `clientTracking`/`TrackingArgs`. |

## Lettuce packages imported by SDR production code

`io.lettuce.core` (130), `io.lettuce.core.api` (18), `io.lettuce.core.api.async` (14), `io.lettuce.core.codec` (10), `io.lettuce.core.pubsub` (9), `io.lettuce.core.protocol` (9), `io.lettuce.core.api.reactive` (8), `io.lettuce.core.cluster` (8), `io.lettuce.core.cluster.api` (6), `io.lettuce.core.resource` (6), `io.lettuce.core.support` (5), `io.lettuce.core.cluster.api.sync` (5), `io.lettuce.core.models.stream` (4), `io.lettuce.core.masterreplica` (4), `io.lettuce.core.api.sync` (4), `io.lettuce.core.cluster.api.async` (3), `io.lettuce.core.cluster.api.reactive` (3), `io.lettuce.core.json` (3), `io.lettuce.core.sentinel.api` (3), `io.lettuce.core.json.arguments` (2), `io.lettuce.core.cluster.models.partitions` (2), `io.lettuce.core.pubsub.api.reactive` (2), `io.lettuce.core.pubsub.api.async` (1), `io.lettuce.core.pubsub.api.sync` (1), `io.lettuce.core.sentinel.api.sync` (1), `io.lettuce.core.cluster.pubsub` (1), `io.lettuce.core.output` (1)

From `io.lettuce.core.support` SDR imports only: `AsyncConnectionPoolSupport`, `AsyncPool`, `BoundedPoolConfig`, `CommonsPool2ConfigConverter`, `ConnectionPoolSupport`. None is in `io.lettuce.core.support.caching`.

## Preflight: hosts and ports

SDR tests read `src/test/resources/org/springframework/data/redis/test.properties`: host `127.0.0.1`, port `6379`, cluster port `7379`, sentinel port `26379` (and `26380`), master name `mymaster`, socket `work/redis-6379.sock`.

Result against the running environment: 19 checks OK, 0 failed.

```
OK   standalone 6379 PING = PONG
OK   standalone 6380 PING = PONG
OK   standalone 6381 PING = PONG
OK   replicas of 6379 = 2
OK   sentinel 26379 mymaster = 127.0.0.1:6379
OK   sentinel 26380 mymaster = 127.0.0.1:6379
OK   sentinel 26381 mymaster = 127.0.0.1:6379
OK   auth 6382 PING = PONG
OK   cluster 7379 PING = PONG
OK   cluster 7380 PING = PONG
OK   cluster 7381 PING = PONG
OK   cluster 7382 PING = PONG
OK   cluster_state = ok
OK   cluster_known_nodes = 4
OK   host tcp 127.0.0.1:6379 = open
OK   host tcp 127.0.0.1:6382 = open
OK   host tcp 127.0.0.1:7379 = open
OK   host tcp 127.0.0.1:26379 = open
OK   unix socket work/redis-6379.sock = present
redis_version=8.6.2
```

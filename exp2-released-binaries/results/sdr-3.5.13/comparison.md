# Released SDR 3.5.13 with swapped Lettuce jars

**no impact**

- Application compiled once against: `spring-data-redis-3.5.13 + lettuce-core-6.6.0.RELEASE`
- Redis: `redis:8.6.2` (server 8.6.2); JDK: openjdk version "17.0.21.1" 2026-11-17
- Scenarios: 60. Stable across both baseline runs: 60. Differences between baseline and trimmed: **0**.
- Scenarios that pass with the pinned Lettuce but not with Lettuce 8.0 (baseline): 6. These are Lettuce 8.0 effects, present with and without the removal.
- Failures whose text names a removed type, in any run: 0.

## Runs

| Run | Lettuce jar on the classpath | Removed types on the classpath | pass | fail | error | timeout |
|---|---|---|---|---|---|---|
| pinned | `lettuce-core-6.6.0.RELEASE.jar` | 6 of 6 (ClientSideCaching, CacheFrontend, CacheAccessor, MapCacheAccessor, RedisCache, DefaultRedisCache) | 60 | 0 | 0 | 0 |
| baseline-run1 | `lettuce-core-8.0.0-BASELINE.jar` | 6 of 6 (ClientSideCaching, CacheFrontend, CacheAccessor, MapCacheAccessor, RedisCache, DefaultRedisCache) | 54 | 0 | 6 | 0 |
| baseline-run2 | `lettuce-core-8.0.0-BASELINE.jar` | 6 of 6 (ClientSideCaching, CacheFrontend, CacheAccessor, MapCacheAccessor, RedisCache, DefaultRedisCache) | 54 | 0 | 6 | 0 |
| trimmed | `lettuce-core-8.0.0-TRIMMED.jar` | 0 of 6 | 54 | 0 | 6 | 0 |

Other jars each run loaded (Maven resolves the classpath from the SDR release and that Lettuce jar, so netty follows the Lettuce version):

| Run | java | spring-data-redis-jar | reactor-core-jar | netty-jar | spring-core-jar |
|---|---|---|---|---|---|
| pinned | `17.0.21.1` | `spring-data-redis-3.5.13.jar` | `reactor-core-3.7.19.jar` | `netty-transport-4.1.118.Final.jar` | `spring-core-6.2.19.jar` |
| baseline-run1 | `17.0.21.1` | `spring-data-redis-3.5.13.jar` | `reactor-core-3.7.19.jar` | `netty-transport-4.2.17.Final.jar` | `spring-core-6.2.19.jar` |
| baseline-run2 | `17.0.21.1` | `spring-data-redis-3.5.13.jar` | `reactor-core-3.7.19.jar` | `netty-transport-4.2.17.Final.jar` | `spring-core-6.2.19.jar` |
| trimmed | `17.0.21.1` | `spring-data-redis-3.5.13.jar` | `reactor-core-3.7.19.jar` | `netty-transport-4.2.17.Final.jar` | `spring-core-6.2.19.jar` |

## Baseline vs trimmed

Every scenario has the same status in `baseline-run1`, `baseline-run2` and `trimmed`, and every scenario that does not pass fails for the same reason in all three.

## Lettuce 8.0 vs the pinned Lettuce (not caused by the removal)

These scenarios pass with the pinned Lettuce and do not pass with Lettuce 8.0, identically with the baseline and the trimmed jar unless listed above.

| Scenario | What it does | Status on 8.0 | Failure |
|---|---|---|---|
| `ops.keys` | keyspace: KEYS, SCAN, EXISTS, TYPE, RENAME, EXPIRE, DEL, UNLINK | error | java.lang.NoSuchMethodError: 'io.lettuce.core.RedisFuture io.lettuce.core.api.async.RedisKeyAsyncCommands.keys(java.lang.Object)' |
| `reactive.keys-scan` | reactive KEYS and SCAN | error | java.lang.NoSuchMethodError: 'reactor.core.publisher.Flux io.lettuce.core.cluster.api.reactive.RedisClusterReactiveCommands.keys(java.lang.Object)' |
| `config.from-redis-uri` | LettuceConnectionFactory.createRedisConfiguration("redis://user:password@host:port/db") | error | java.lang.NoSuchMethodError: 'java.lang.String io.lettuce.core.RedisURI.getUsername()' |
| `config.from-sentinel-uri` | LettuceConnectionFactory.createRedisConfiguration("redis-sentinel://...") | error | java.lang.NoSuchMethodError: 'char[] io.lettuce.core.RedisURI.getPassword()' |
| `cluster.keys-scan` | KEYS and SCAN over all nodes, ClusterOperations per node | error | java.lang.NoSuchMethodError: 'io.lettuce.core.RedisFuture io.lettuce.core.api.async.RedisKeyAsyncCommands.keys(java.lang.Object)' |
| `spring.cache-manager` | RedisCacheManager: put/get/evict/evictIfPresent/invalidate/clear with a TTL | error | java.lang.NoSuchMethodError: 'io.lettuce.core.RedisFuture io.lettuce.core.api.async.RedisKeyAsyncCommands.keys(java.lang.Object)' |

## All scenarios

| Scenario | What it does | pinned | baseline-run1 | baseline-run2 | trimmed |
|---|---|---|---|---|---|
| `standalone.connect-ping` | LettuceConnectionFactory with defaults: connect, PING, INFO | pass | pass | pass | pass |
| `standalone.dedicated-connections` | shareNativeConnection=false: every getConnection() is its own connection | pass | pass | pass | pass |
| `standalone.eager-validated-connection` | eagerInitialization=true and validateConnection=true | pass | pass | pass | pass |
| `standalone.database-select` | RedisStandaloneConfiguration.setDatabase(2) is isolated from database 0 | pass | pass | pass | pass |
| `standalone.client-name` | LettuceClientConfiguration.clientName is visible to the server | pass | pass | pass | pass |
| `standalone.client-options-resp2` | ClientOptions with ProtocolVersion.RESP2 | pass | pass | pass | pass |
| `standalone.client-options-resp3` | ClientOptions with ProtocolVersion.RESP3 | pass | pass | pass | pass |
| `standalone.socket-and-timeout-options` | SocketOptions, TimeoutOptions, autoReconnect and commandTimeout | pass | pass | pass | pass |
| `standalone.custom-client-resources` | application-provided ClientResources (thread pool sizes) | pass | pass | pass | pass |
| `standalone.command-timeout` | a command exceeding commandTimeout surfaces as QueryTimeoutException | pass | pass | pass | pass |
| `standalone.exception-translation` | a Redis error surfaces as Spring DataAccessException | pass | pass | pass | pass |
| `standalone.connect-failure` | an unreachable endpoint surfaces as RedisConnectionFailureException | pass | pass | pass | pass |
| `standalone.pooling` | LettucePoolingClientConfiguration (commons-pool2), 8 threads on a pool of 4 | pass | pass | pass | pass |
| `standalone.pipelining-flush-policy` | LettuceConnectionFactory.setPipeliningFlushPolicy(flushOnClose) | pass | pass | pass | pass |
| `ops.value` | strings: SET/GET, SET with TTL, SETNX, INCR, MSET/MGET, APPEND, GETSET | pass | pass | pass | pass |
| `ops.hash` | hashes: HSET/HGET/HGETALL/HINCRBY/HDEL/HMGET | pass | pass | pass | pass |
| `ops.list` | lists: RPUSH/LRANGE/LPOP/LINDEX/LTRIM and blocking pop | pass | pass | pass | pass |
| `ops.set` | sets: SADD/SMEMBERS/SISMEMBER/SINTER/SUNION/SREM | pass | pass | pass | pass |
| `ops.zset` | sorted sets: ZADD/ZRANGE/ZRANGE WITHSCORES/ZRANK/ZINCRBY/ZRANGEBYSCORE | pass | pass | pass | pass |
| `ops.geo` | geo: GEOADD/GEODIST/GEOPOS/GEORADIUSBYMEMBER | pass | pass | pass | pass |
| `ops.hyperloglog` | HyperLogLog: PFADD/PFCOUNT/PFMERGE | pass | pass | pass | pass |
| `ops.stream` | streams: XADD/XLEN/XRANGE/XGROUP CREATE/XREADGROUP/XACK/XPENDING | pass | pass | pass | pass |
| `ops.keys` | keyspace: KEYS, SCAN, EXISTS, TYPE, RENAME, EXPIRE, DEL, UNLINK | pass | error | error | error |
| `ops.object-serialization` | RedisTemplate<String, Object> with JDK serialization of an application type | pass | pass | pass | pass |
| `ops.pipeline` | executePipelined: 200 commands in one pipeline | pass | pass | pass | pass |
| `ops.transaction` | SessionCallback with MULTI/EXEC, and WATCH/MULTI/DISCARD | pass | pass | pass | pass |
| `ops.scripting` | Lua through DefaultRedisScript (EVALSHA with EVAL fallback) | pass | pass | pass | pass |
| `ops.raw-commands` | RedisConnection.execute for commands without a typed API | pass | pass | pass | pass |
| `pubsub.listener-container` | RedisMessageListenerContainer with a channel and a pattern subscription | pass | pass | pass | pass |
| `stream.listener-container` | StreamMessageListenerContainer polling a stream | pass | pass | pass | pass |
| `reactive.value` | ReactiveStringRedisTemplate: SET/GET/INCR/MGET/EXPIRE/DEL | pass | pass | pass | pass |
| `reactive.collections` | reactive hashes, lists and sorted sets | pass | pass | pass | pass |
| `reactive.keys-scan` | reactive KEYS and SCAN | pass | error | error | error |
| `reactive.scripting` | reactive Lua execution | pass | pass | pass | pass |
| `reactive.pubsub` | reactive Pub/Sub: listenToChannel and convertAndSend | pass | pass | pass | pass |
| `auth.password` | RedisStandaloneConfiguration.setPassword against a requirepass server | pass | pass | pass | pass |
| `auth.acl-user` | username + password (ACL user) | pass | pass | pass | pass |
| `auth.wrong-password` | a wrong password is rejected with an exception | pass | pass | pass | pass |
| `config.from-redis-uri` | LettuceConnectionFactory.createRedisConfiguration("redis://user:password@host:port/db") | pass | error | error | error |
| `config.from-sentinel-uri` | LettuceConnectionFactory.createRedisConfiguration("redis-sentinel://...") | pass | error | error | error |
| `sentinel.connect` | RedisSentinelConfiguration: data access through the sentinel-managed master | pass | pass | pass | pass |
| `sentinel.connection` | RedisSentinelConnection lists the monitored master | pass | pass | pass | pass |
| `sentinel.read-from-replica` | RedisSentinelConfiguration with ReadFrom.REPLICA_PREFERRED | pass | pass | pass | pass |
| `masterreplica.static` | RedisStaticMasterReplicaConfiguration with ReadFrom.REPLICA_PREFERRED | pass | pass | pass | pass |
| `masterreplica.discovered` | standalone configuration with ReadFrom.REPLICA_PREFERRED (topology discovery) | pass | pass | pass | pass |
| `cluster.topology` | RedisClusterConnection: CLUSTER NODES, CLUSTER INFO, slot and node of a key | pass | pass | pass | pass |
| `cluster.value-cross-slot` | strings across slots: SET/GET, MSET/MGET and DEL of keys in different slots | pass | pass | pass | pass |
| `cluster.collections` | hashes, lists, sets and sorted sets on a cluster (hash tags for multi-key commands) | pass | pass | pass | pass |
| `cluster.keys-scan` | KEYS and SCAN over all nodes, ClusterOperations per node | pass | error | error | error |
| `cluster.pipeline` | executePipelined with keys in different slots | pass | pass | pass | pass |
| `cluster.scripting` | Lua on a cluster, routed by key | pass | pass | pass | pass |
| `cluster.stream` | streams on a cluster: XADD/XLEN/XRANGE | pass | pass | pass | pass |
| `cluster.pubsub` | RedisMessageListenerContainer on a cluster connection | pass | pass | pass | pass |
| `cluster.reactive` | ReactiveStringRedisTemplate on a cluster: SET/GET, MGET across slots, Pub/Sub | pass | pass | pass | pass |
| `cluster.topology-refresh-options` | ClusterClientOptions with periodic and adaptive topology refresh | pass | pass | pass | pass |
| `cluster.read-from-replica` | cluster with ReadFrom.REPLICA_PREFERRED | pass | pass | pass | pass |
| `cluster.pooling` | LettucePoolingClientConfiguration on a cluster, 8 threads | pass | pass | pass | pass |
| `spring.cache-manager` | RedisCacheManager: put/get/evict/evictIfPresent/invalidate/clear with a TTL | pass | error | error | error |
| `spring.repository` | @RedisHash entity with a CrudRepository and a derived query on an @Indexed field | pass | pass | pass | pass |
| `spring.atomic-and-collections` | RedisAtomicLong, DefaultRedisList and DefaultRedisMap | pass | pass | pass | pass |


package poc;

import static poc.Scenarios.add;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.data.redis.connection.ClusterInfo;
import org.springframework.data.redis.connection.RedisClusterConnection;
import org.springframework.data.redis.connection.RedisClusterNode;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import io.lettuce.core.ReadFrom;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions;

/** Redis Cluster through Spring Data Redis: topology, cross-slot handling, pipelining, Pub/Sub, reactive. */
final class ClusterScenarios {

    private static final Duration T = Duration.ofSeconds(5);

    static void register() {

        add("cluster.topology", "RedisClusterConnection: CLUSTER NODES, CLUSTER INFO, slot and node of a key",
                () -> Env.cluster(f -> {
                    RedisClusterConnection connection = f.getClusterConnection();
                    try {
                        List<RedisClusterNode> nodes = new ArrayList<>();
                        connection.clusterGetNodes().forEach(nodes::add);
                        Check.eq(4, nodes.size(), "known nodes");
                        Check.eq(3L, nodes.stream().filter(RedisClusterNode::isMaster).count(), "masters");
                        ClusterInfo info = connection.clusterGetClusterInfo();
                        Check.eq("ok", info.getState(), "cluster_state");
                        Check.eq(16384L, info.getSlotsAssigned(), "cluster_slots_assigned");
                        Check.eq(12182, connection.clusterGetSlotForKey("foo".getBytes()), "slot of key 'foo'");
                        Check.that(connection.clusterGetNodeForKey("foo".getBytes()).isMaster(), "key 'foo' is served by a master");
                    } finally {
                        connection.close();
                    }
                }));

        add("cluster.value-cross-slot", "strings across slots: SET/GET, MSET/MGET and DEL of keys in different slots",
                () -> Env.cluster(f -> {
                    StringRedisTemplate t = new StringRedisTemplate(f);
                    String prefix = Env.key("cluster-value", "");
                    Map<String, String> values = new HashMap<>();
                    List<String> keys = new ArrayList<>();
                    for (int i = 0; i < 60; i++) {
                        keys.add(prefix + i);
                        values.put(prefix + i, "v" + i);
                    }
                    t.opsForValue().multiSet(values);
                    List<String> read = t.opsForValue().multiGet(keys);
                    for (int i = 0; i < keys.size(); i++) {
                        Check.eq("v" + i, read.get(i), "MGET value " + i);
                    }
                    Check.eq("v7", t.opsForValue().get(prefix + 7), "GET");
                    Check.eq(2L, t.opsForValue().increment(prefix + "n", 2), "INCRBY");
                    Check.eq(60L, t.delete(keys), "DEL across slots");
                }));

        add("cluster.collections", "hashes, lists, sets and sorted sets on a cluster (hash tags for multi-key commands)",
                () -> Env.cluster(f -> {
                    StringRedisTemplate t = new StringRedisTemplate(f);
                    String k = Env.key("cluster-collections", "{tag}");
                    t.opsForHash().putAll(k + ":h", Map.of("a", "1", "b", "2"));
                    Check.eq(Map.of("a", "1", "b", "2"), t.opsForHash().entries(k + ":h"), "HGETALL");
                    t.opsForList().rightPushAll(k + ":l", "a", "b");
                    Check.eq(List.of("a", "b"), t.opsForList().range(k + ":l", 0, -1), "LRANGE");
                    t.opsForSet().add(k + ":s1", "1", "2", "3");
                    t.opsForSet().add(k + ":s2", "2", "3", "4");
                    Check.eq(Set.of("2", "3"), t.opsForSet().intersect(k + ":s1", k + ":s2"), "SINTER in one slot");
                    t.opsForZSet().add(k + ":z", "m", 2.5);
                    Check.eq(2.5, t.opsForZSet().score(k + ":z", "m"), "ZSCORE");
                }));

        add("cluster.keys-scan", "KEYS and SCAN over all nodes, ClusterOperations per node", () -> Env.cluster(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String prefix = Env.key("cluster-keys", "");
            for (int i = 0; i < 40; i++) {
                t.opsForValue().set(prefix + i, "v");
            }
            Check.eq(40, t.keys(prefix + "*").size(), "KEYS over all nodes");
            Set<String> scanned = new HashSet<>();
            try (Cursor<String> cursor = t.scan(ScanOptions.scanOptions().match(prefix + "*").count(10).build())) {
                cursor.forEachRemaining(scanned::add);
            }
            Check.eq(40, scanned.size(), "SCAN over all nodes");
            RedisClusterConnection connection = f.getClusterConnection();
            try {
                int perNode = 0;
                for (RedisClusterNode node : connection.clusterGetNodes()) {
                    if (node.isMaster()) {
                        Check.eq("PONG", t.opsForCluster().ping(node), "PING of node " + node.getPort());
                        perNode += t.opsForCluster().keys(node, prefix + "*").size();
                    }
                }
                Check.eq(40, perNode, "KEYS summed over the masters");
            } finally {
                connection.close();
            }
        }));

        add("cluster.pipeline", "executePipelined with keys in different slots", () -> Env.cluster(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String prefix = Env.key("cluster-pipeline", "");
            List<Object> results = t.executePipelined((RedisCallback<Object>) connection -> {
                for (int i = 0; i < 50; i++) {
                    connection.stringCommands().incr((prefix + i).getBytes());
                }
                return null;
            });
            Check.eq(50, results.size(), "pipelined results");
            Check.eq("1", t.opsForValue().get(prefix + 31), "value written in the pipeline");
        }));

        add("cluster.scripting", "Lua on a cluster, routed by key", () -> Env.cluster(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            DefaultRedisScript<Long> script = new DefaultRedisScript<>("return redis.call('incrby', KEYS[1], ARGV[1])",
                    Long.class);
            Check.eq(4L, t.execute(script, List.of(Env.key("cluster-script", "counter")), "4"), "script result");
        }));

        add("cluster.stream", "streams on a cluster: XADD/XLEN/XRANGE", () -> Env.cluster(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("cluster-stream", "events");
            t.opsForStream().add(k, Map.of("n", "1"));
            t.opsForStream().add(k, Map.of("n", "2"));
            Check.eq(2L, t.opsForStream().size(k), "XLEN");
            Check.eq(2, t.opsForStream().range(k, org.springframework.data.domain.Range.unbounded()).size(), "XRANGE");
        }));

        add("cluster.pubsub", "RedisMessageListenerContainer on a cluster connection",
                () -> Env.cluster(f -> MessagingScenarios.pubSub(f, "poc.cluster")));

        add("cluster.reactive", "ReactiveStringRedisTemplate on a cluster: SET/GET, MGET across slots, Pub/Sub",
                () -> Env.cluster(f -> {
                    ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
                    String prefix = Env.key("cluster-reactive", "");
                    List<String> keys = new ArrayList<>();
                    for (int i = 0; i < 20; i++) {
                        keys.add(prefix + i);
                        Check.eq(Boolean.TRUE, t.opsForValue().set(prefix + i, "v" + i).block(T), "SET");
                    }
                    Check.eq("v3", t.opsForValue().get(prefix + 3).block(T), "GET");
                    List<String> read = t.opsForValue().multiGet(keys).block(T);
                    Check.eq(20, read.size(), "MGET size");
                    Check.eq("v19", read.get(19), "MGET last value");
                    ReactiveScenarios.reactivePubSub(f, "poc.reactive.cluster");
                }));

        add("cluster.topology-refresh-options", "ClusterClientOptions with periodic and adaptive topology refresh", () -> {
            ClusterClientOptions options = ClusterClientOptions.builder()
                    .topologyRefreshOptions(ClusterTopologyRefreshOptions.builder().enablePeriodicRefresh(Duration.ofSeconds(1))
                            .enableAllAdaptiveRefreshTriggers().build())
                    .build();
            Env.cluster(LettuceClientConfiguration.builder().clientOptions(options).commandTimeout(T).build(), f -> {
                StringRedisTemplate t = new StringRedisTemplate(f);
                String k = Env.key("cluster-refresh", "k");
                t.opsForValue().set(k, "v");
                Thread.sleep(1500); // let at least one periodic refresh happen
                Check.eq("v", t.opsForValue().get(k), "GET after a topology refresh");
            });
        });

        add("cluster.read-from-replica", "cluster with ReadFrom.REPLICA_PREFERRED", () -> Env.cluster(
                LettuceClientConfiguration.builder().readFrom(ReadFrom.REPLICA_PREFERRED).commandTimeout(T).build(),
                f -> TopologyScenarios.replicatedRoundTrip(f, "cluster-read-from")));

        add("cluster.pooling", "LettucePoolingClientConfiguration on a cluster, 8 threads", () -> {
            GenericObjectPoolConfig<StatefulConnection<?, ?>> pool = new GenericObjectPoolConfig<>();
            pool.setMaxTotal(4);
            LettuceConnectionFactory f = new LettuceConnectionFactory(Env.clusterConfig(),
                    LettucePoolingClientConfiguration.builder().poolConfig(pool).commandTimeout(T).build());
            f.setShareNativeConnection(false);
            Env.with(f, factory -> ConnectionScenarios.concurrentIncrements(new StringRedisTemplate(factory),
                    Env.key("cluster-pooling", "counter")));
        });
    }

    private ClusterScenarios() {
    }

}

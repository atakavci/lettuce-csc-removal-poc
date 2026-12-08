package poc;

import static poc.Scenarios.add;

import java.io.Serializable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Range;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/** Data access through RedisTemplate on a standalone server: every data type, pipelining, transactions, scripting. */
final class OperationScenarios {

    /** Value stored with the default JDK serialization of RedisTemplate. */
    record Order(String id, int quantity, List<String> tags) implements Serializable {
    }

    static void register() {

        add("ops.value", "strings: SET/GET, SET with TTL, SETNX, INCR, MSET/MGET, APPEND, GETSET", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("value", "k");
            t.opsForValue().set(k, "v");
            Check.eq("v", t.opsForValue().get(k), "GET");
            t.opsForValue().set(k + ":ttl", "v", Duration.ofSeconds(60));
            Long ttl = t.getExpire(k + ":ttl");
            Check.that(ttl != null && ttl > 0 && ttl <= 60, "TTL between 1 and 60 but was " + ttl);
            Check.eq(Boolean.FALSE, t.opsForValue().setIfAbsent(k, "other"), "SETNX on an existing key");
            Check.eq(Boolean.TRUE, t.opsForValue().setIfAbsent(k + ":new", "x"), "SETNX on a new key");
            Check.eq(1L, t.opsForValue().increment(k + ":n"), "INCR");
            Check.eq(11L, t.opsForValue().increment(k + ":n", 10), "INCRBY");
            t.opsForValue().multiSet(Map.of(k + ":a", "1", k + ":b", "2"));
            Check.eq(List.of("1", "2"), t.opsForValue().multiGet(List.of(k + ":a", k + ":b")), "MGET");
            Check.eq(3, t.opsForValue().append(k, "!!"), "APPEND length");
            Check.eq("v!!", t.opsForValue().getAndSet(k, "z"), "GETSET");
        }));

        add("ops.hash", "hashes: HSET/HGET/HGETALL/HINCRBY/HDEL/HMGET", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("hash", "h");
            t.opsForHash().putAll(k, Map.of("name", "lettuce", "count", "1"));
            Check.eq("lettuce", t.opsForHash().get(k, "name"), "HGET");
            Check.eq(5L, t.opsForHash().increment(k, "count", 4), "HINCRBY");
            Check.eq(Map.of("name", "lettuce", "count", "5"), t.opsForHash().entries(k), "HGETALL");
            Check.eq(List.of("lettuce", "5"), t.opsForHash().multiGet(k, List.of("name", "count")), "HMGET");
            Check.eq(1L, t.opsForHash().delete(k, "name"), "HDEL");
            Check.eq(1L, t.opsForHash().size(k), "HLEN");
        }));

        add("ops.list", "lists: RPUSH/LRANGE/LPOP/LINDEX/LTRIM and blocking pop", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("list", "l");
            Check.eq(3L, t.opsForList().rightPushAll(k, "a", "b", "c"), "RPUSH");
            Check.eq(List.of("a", "b", "c"), t.opsForList().range(k, 0, -1), "LRANGE");
            Check.eq("a", t.opsForList().leftPop(k), "LPOP");
            Check.eq("c", t.opsForList().index(k, -1), "LINDEX");
            Check.eq("b", t.opsForList().leftPop(k, Duration.ofSeconds(1)), "BLPOP with data");
            t.opsForList().trim(k, 1, 0);
            Check.eq(0L, t.opsForList().size(k), "LLEN after LTRIM");
        }));

        add("ops.set", "sets: SADD/SMEMBERS/SISMEMBER/SINTER/SUNION/SREM", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String a = Env.key("set", "a"), b = Env.key("set", "b");
            t.opsForSet().add(a, "1", "2", "3");
            t.opsForSet().add(b, "2", "3", "4");
            Check.eq(Set.of("1", "2", "3"), t.opsForSet().members(a), "SMEMBERS");
            Check.eq(Boolean.TRUE, t.opsForSet().isMember(a, "2"), "SISMEMBER");
            Check.eq(Set.of("2", "3"), t.opsForSet().intersect(a, b), "SINTER");
            Check.eq(Set.of("1", "2", "3", "4"), t.opsForSet().union(a, b), "SUNION");
            Check.eq(1L, t.opsForSet().remove(a, "1"), "SREM");
        }));

        add("ops.zset", "sorted sets: ZADD/ZRANGE/ZRANGE WITHSCORES/ZRANK/ZINCRBY/ZRANGEBYSCORE", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("zset", "z");
            t.opsForZSet().add(k, "a", 1);
            t.opsForZSet().add(k, "b", 2);
            t.opsForZSet().add(k, "c", 3);
            Check.eq(List.of("a", "b", "c"), new ArrayList<>(t.opsForZSet().range(k, 0, -1)), "ZRANGE");
            Set<ZSetOperations.TypedTuple<String>> withScores = t.opsForZSet().rangeWithScores(k, 0, 0);
            Check.eq(1.0, withScores.iterator().next().getScore(), "ZRANGE WITHSCORES");
            Check.eq(2L, t.opsForZSet().rank(k, "c"), "ZRANK");
            Check.eq(5.0, t.opsForZSet().incrementScore(k, "a", 4), "ZINCRBY");
            Check.eq(List.of("b", "c"), new ArrayList<>(t.opsForZSet().rangeByScore(k, 2, 3)), "ZRANGEBYSCORE");
            Check.eq(List.of("a", "c", "b"), new ArrayList<>(t.opsForZSet().reverseRange(k, 0, -1)), "ZREVRANGE");
        }));

        add("ops.geo", "geo: GEOADD/GEODIST/GEOPOS/GEORADIUSBYMEMBER", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("geo", "cities");
            t.opsForGeo().add(k, new Point(13.361389, 38.115556), "Palermo");
            t.opsForGeo().add(k, new Point(15.087269, 37.502669), "Catania");
            Distance distance = t.opsForGeo().distance(k, "Palermo", "Catania", Metrics.KILOMETERS);
            Check.that(distance != null && Math.abs(distance.getValue() - 166.27) < 1, "about 166 km but was " + distance);
            Check.eq(1, t.opsForGeo().position(k, "Palermo").size(), "GEOPOS");
            Check.eq(2, t.opsForGeo().radius(k, "Palermo", new Distance(200, Metrics.KILOMETERS)).getContent().size(),
                    "GEORADIUSBYMEMBER");
        }));

        add("ops.hyperloglog", "HyperLogLog: PFADD/PFCOUNT/PFMERGE", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String a = Env.key("hll", "a"), b = Env.key("hll", "b");
            t.opsForHyperLogLog().add(a, "1", "2", "3");
            t.opsForHyperLogLog().add(b, "3", "4");
            Check.eq(3L, t.opsForHyperLogLog().size(a), "PFCOUNT");
            Check.eq(4L, t.opsForHyperLogLog().union(Env.key("hll", "merged"), a, b), "PFMERGE");
        }));

        add("ops.stream", "streams: XADD/XLEN/XRANGE/XGROUP CREATE/XREADGROUP/XACK/XPENDING", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("stream", "events");
            RecordId first = t.opsForStream().add(k, Map.of("type", "created"));
            t.opsForStream().add(k, Map.of("type", "updated"));
            Check.that(first != null, "XADD returns a record id");
            Check.eq(2L, t.opsForStream().size(k), "XLEN");
            List<MapRecord<String, Object, Object>> all = t.opsForStream().range(k, Range.unbounded());
            Check.eq("created", all.get(0).getValue().get("type"), "XRANGE first entry");
            t.opsForStream().createGroup(k, ReadOffset.from("0"), "workers");
            List<MapRecord<String, Object, Object>> read = t.opsForStream().read(Consumer.from("workers", "w1"),
                    StreamReadOptions.empty().count(10), StreamOffset.create(k, ReadOffset.lastConsumed()));
            Check.eq(2, read.size(), "XREADGROUP");
            Check.eq(2L, t.opsForStream().pending(k, "workers").getTotalPendingMessages(), "XPENDING");
            Check.eq(1L, t.opsForStream().acknowledge(k, "workers", read.get(0).getId()), "XACK");
        }));

        add("ops.keys", "keyspace: KEYS, SCAN, EXISTS, TYPE, RENAME, EXPIRE, DEL, UNLINK", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String prefix = Env.key("keys", "");
            for (int i = 0; i < 25; i++) {
                t.opsForValue().set(prefix + i, "v");
            }
            Check.eq(25, t.keys(prefix + "*").size(), "KEYS pattern");
            Set<String> scanned = new HashSet<>();
            try (Cursor<String> cursor = t.scan(ScanOptions.scanOptions().match(prefix + "*").count(10).build())) {
                cursor.forEachRemaining(scanned::add);
            }
            Check.eq(25, scanned.size(), "SCAN");
            Check.eq(Boolean.TRUE, t.hasKey(prefix + "0"), "EXISTS");
            Check.eq(DataType.STRING, t.type(prefix + "0"), "TYPE");
            t.rename(prefix + "0", prefix + "renamed");
            Check.eq(Boolean.TRUE, t.expire(prefix + "renamed", Duration.ofSeconds(30)), "EXPIRE");
            Check.eq(Boolean.TRUE, t.delete(prefix + "1"), "DEL");
            Check.eq(2L, t.delete(List.of(prefix + "2", prefix + "3")), "DEL of several keys");
            Check.eq(Boolean.TRUE, t.unlink(prefix + "4"), "UNLINK");
        }));

        add("ops.object-serialization", "RedisTemplate<String, Object> with JDK serialization of an application type",
                () -> Env.standalone(f -> {
                    RedisTemplate<String, Object> t = new RedisTemplate<>();
                    t.setConnectionFactory(f);
                    t.setKeySerializer(new StringRedisSerializer());
                    t.afterPropertiesSet();
                    Order order = new Order("o-1", 3, List.of("a", "b"));
                    String k = Env.key("object", "order");
                    t.opsForValue().set(k, order);
                    Check.eq(order, t.opsForValue().get(k), "deserialized value");
                    t.opsForList().rightPush(k + ":list", order);
                    Check.eq(order, t.opsForList().index(k + ":list", 0), "deserialized list element");
                }));

        add("ops.pipeline", "executePipelined: 200 commands in one pipeline", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String prefix = Env.key("pipeline", "");
            List<Object> results = t.executePipelined((RedisCallback<Object>) connection -> {
                for (int i = 0; i < 100; i++) {
                    byte[] key = (prefix + i).getBytes();
                    connection.stringCommands().set(key, Integer.toString(i).getBytes());
                    connection.stringCommands().incr(key);
                }
                return null;
            });
            Check.eq(200, results.size(), "pipelined results");
            Check.eq(100L, results.get(199), "last INCR result");
            Check.eq("43", t.opsForValue().get(prefix + 42), "value written in the pipeline");
        }));

        add("ops.transaction", "SessionCallback with MULTI/EXEC, and WATCH/MULTI/DISCARD", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("tx", "counter");
            List<Object> results = t.execute(new SessionCallback<List<Object>>() {

                @Override
                @SuppressWarnings("unchecked")
                public <K, V> List<Object> execute(RedisOperations<K, V> operations) {
                    RedisOperations<String, String> ops = (RedisOperations<String, String>) operations;
                    ops.multi();
                    ops.opsForValue().set(k, "1");
                    ops.opsForValue().increment(k);
                    ops.opsForValue().get(k);
                    return ops.exec();
                }

            });
            Check.eq(3, results.size(), "EXEC results");
            Check.eq("2", results.get(2), "GET inside the transaction");
            t.execute(new SessionCallback<Object>() {

                @Override
                @SuppressWarnings("unchecked")
                public <K, V> Object execute(RedisOperations<K, V> operations) {
                    RedisOperations<String, String> ops = (RedisOperations<String, String>) operations;
                    ops.watch(k);
                    ops.multi();
                    ops.opsForValue().set(k, "discarded");
                    ops.discard();
                    return null;
                }

            });
            Check.eq("2", t.opsForValue().get(k), "value after DISCARD");
        }));

        add("ops.scripting", "Lua through DefaultRedisScript (EVALSHA with EVAL fallback)", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("script", "counter");
            DefaultRedisScript<Long> script = new DefaultRedisScript<>("return redis.call('incrby', KEYS[1], ARGV[1])",
                    Long.class);
            Check.eq(5L, t.execute(script, List.of(k), "5"), "first execution");
            Check.eq(12L, t.execute(script, List.of(k), "7"), "second execution");
            DefaultRedisScript<List> listScript = new DefaultRedisScript<>("return {KEYS[1], ARGV[1]}", List.class);
            Check.eq(List.of(k, "x"), t.execute(listScript, List.of(k), "x"), "script returning a list");
        }));

        add("ops.raw-commands", "RedisConnection.execute for commands without a typed API", () -> Env.standalone(f -> {
            RedisConnection connection = f.getConnection();
            try {
                Object echo = connection.execute("ECHO", "hello".getBytes());
                Check.eq("hello", new String((byte[]) echo), "ECHO");
                Object dbsize = connection.execute("DBSIZE");
                Check.that(dbsize instanceof Long, "DBSIZE returns a Long but was " + dbsize);
            } finally {
                connection.close();
            }
        }));
    }

    private OperationScenarios() {
    }

}

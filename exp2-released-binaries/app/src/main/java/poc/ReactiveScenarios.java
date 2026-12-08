package poc;

import static poc.Scenarios.add;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import reactor.core.Disposable;

/** The reactive API of Spring Data Redis, which exists only on top of Lettuce. */
final class ReactiveScenarios {

    private static final Duration T = Duration.ofSeconds(5);

    static void register() {

        add("reactive.value", "ReactiveStringRedisTemplate: SET/GET/INCR/MGET/EXPIRE/DEL", () -> Env.standalone(f -> {
            ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
            String k = Env.key("reactive-value", "k");
            Check.eq(Boolean.TRUE, t.opsForValue().set(k, "v").block(T), "SET");
            Check.eq("v", t.opsForValue().get(k).block(T), "GET");
            Check.eq(1L, t.opsForValue().increment(k + ":n").block(T), "INCR");
            Check.eq(Boolean.TRUE, t.opsForValue().set(k + ":b", "w").block(T), "SET");
            Check.eq(List.of("v", "w"), t.opsForValue().multiGet(List.of(k, k + ":b")).block(T), "MGET");
            Check.eq(Boolean.TRUE, t.expire(k, Duration.ofSeconds(30)).block(T), "EXPIRE");
            Check.eq(1L, t.delete(k).block(T), "DEL");
        }));

        add("reactive.collections", "reactive hashes, lists and sorted sets", () -> Env.standalone(f -> {
            ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
            String k = Env.key("reactive-collections", "k");
            Check.eq(Boolean.TRUE, t.opsForHash().putAll(k + ":h", Map.of("a", "1", "b", "2")).block(T), "HSET");
            Check.eq(2L, t.opsForHash().entries(k + ":h").count().block(T), "HGETALL");
            Check.eq(3L, t.opsForList().rightPushAll(k + ":l", "a", "b", "c").block(T), "RPUSH");
            Check.eq(List.of("a", "b", "c"), t.opsForList().range(k + ":l", 0, -1).collectList().block(T), "LRANGE");
            Check.eq(Boolean.TRUE, t.opsForZSet().add(k + ":z", "m1", 1).block(T), "ZADD");
            Check.eq(Boolean.TRUE, t.opsForZSet().add(k + ":z", "m2", 2).block(T), "ZADD");
            Check.eq(List.of("m1", "m2"), t.opsForZSet().range(k + ":z", Range.unbounded()).collectList().block(T), "ZRANGE");
            Check.eq(2.0, t.opsForZSet().score(k + ":z", "m2").block(T), "ZSCORE");
        }));

        add("reactive.keys-scan", "reactive KEYS and SCAN", () -> Env.standalone(f -> {
            ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
            String prefix = Env.key("reactive-keys", "");
            for (int i = 0; i < 20; i++) {
                t.opsForValue().set(prefix + i, "v").block(T);
            }
            Check.eq(20L, t.keys(prefix + "*").count().block(T), "KEYS");
            Check.eq(20L, t.scan(ScanOptions.scanOptions().match(prefix + "*").count(5).build()).count().block(T), "SCAN");
        }));

        add("reactive.scripting", "reactive Lua execution", () -> Env.standalone(f -> {
            ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
            DefaultRedisScript<Long> script = new DefaultRedisScript<>("return redis.call('incrby', KEYS[1], ARGV[1])",
                    Long.class);
            String k = Env.key("reactive-script", "counter");
            Check.eq(5L, t.execute(script, List.of(k), List.of("5")).blockFirst(T), "first execution");
            Check.eq(8L, t.execute(script, List.of(k), List.of("3")).blockFirst(T), "second execution");
        }));

        add("reactive.pubsub", "reactive Pub/Sub: listenToChannel and convertAndSend",
                () -> Env.standalone(f -> reactivePubSub(f, "poc.reactive.standalone")));
    }

    static void reactivePubSub(LettuceConnectionFactory f, String channel) throws Exception {
        ReactiveStringRedisTemplate t = new ReactiveStringRedisTemplate(f);
        List<String> received = new CopyOnWriteArrayList<>();
        Disposable subscription = t.listenToChannel(channel).subscribe(message -> received.add(message.getMessage()));
        try {
            Check.eventually(5000, () -> {
                t.convertAndSend(channel, "hello").block(T);
                return received.contains("hello");
            }, "message on " + channel + ", got " + received);
        } finally {
            subscription.dispose();
        }
    }

    private ReactiveScenarios() {
    }

}

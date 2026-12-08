package poc;

import static poc.Scenarios.add;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnection;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.DefaultClientResources;

/** Standalone connections: factory lifecycle and the Lettuce client settings SDR lets an application pass through. */
final class ConnectionScenarios {

    static void register() {

        add("standalone.connect-ping", "LettuceConnectionFactory with defaults: connect, PING, INFO", () -> Env.standalone(f -> {
            RedisConnection connection = f.getConnection();
            try {
                Check.eq("PONG", connection.ping(), "PING");
                Check.that(!connection.serverCommands().info().isEmpty(), "INFO returns properties");
            } finally {
                connection.close();
            }
        }));

        add("standalone.dedicated-connections", "shareNativeConnection=false: every getConnection() is its own connection",
                () -> {
                    LettuceConnectionFactory f = new LettuceConnectionFactory(Env.standaloneConfig(), Env.defaults());
                    f.setShareNativeConnection(false);
                    Env.with(f, factory -> {
                        StringRedisTemplate t = new StringRedisTemplate(factory);
                        String k = Env.key("dedicated", "k");
                        t.opsForValue().set(k, "v");
                        Check.eq("v", t.opsForValue().get(k), "GET");
                    });
                });

        add("standalone.eager-validated-connection", "eagerInitialization=true and validateConnection=true", () -> {
            LettuceConnectionFactory f = new LettuceConnectionFactory(Env.standaloneConfig(), Env.defaults());
            f.setEagerInitialization(true);
            f.setValidateConnection(true);
            Env.with(f, factory -> {
                StringRedisTemplate t = new StringRedisTemplate(factory);
                String k = Env.key("eager", "k");
                t.opsForValue().set(k, "v");
                Check.eq("v", t.opsForValue().get(k), "GET");
            });
        });

        add("standalone.database-select", "RedisStandaloneConfiguration.setDatabase(2) is isolated from database 0", () -> {
            String k = Env.key("database", "k");
            RedisStandaloneConfiguration db2 = Env.standaloneConfig();
            db2.setDatabase(2);
            Env.with(new LettuceConnectionFactory(db2, Env.defaults()), f -> {
                new StringRedisTemplate(f).opsForValue().set(k, "in-db-2");
                Check.eq("in-db-2", new StringRedisTemplate(f).opsForValue().get(k), "GET in database 2");
            });
            Env.standalone(f -> Check.eq(null, new StringRedisTemplate(f).opsForValue().get(k), "GET in database 0"));
        });

        add("standalone.client-name", "LettuceClientConfiguration.clientName is visible to the server", () -> Env
                .standalone(LettuceClientConfiguration.builder().clientName("poc-client").build(), f -> {
                    RedisConnection connection = f.getConnection();
                    try {
                        Check.eq("poc-client", connection.serverCommands().getClientName(), "CLIENT GETNAME");
                    } finally {
                        connection.close();
                    }
                }));

        add("standalone.client-options-resp2", "ClientOptions with ProtocolVersion.RESP2", () -> protocol(ProtocolVersion.RESP2));

        add("standalone.client-options-resp3", "ClientOptions with ProtocolVersion.RESP3", () -> protocol(ProtocolVersion.RESP3));

        add("standalone.socket-and-timeout-options", "SocketOptions, TimeoutOptions, autoReconnect and commandTimeout", () -> {
            ClientOptions options = ClientOptions.builder().autoReconnect(true)
                    .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofSeconds(3)).keepAlive(true).build())
                    .timeoutOptions(TimeoutOptions.enabled(Duration.ofSeconds(3))).build();
            Env.standalone(LettuceClientConfiguration.builder().clientOptions(options).commandTimeout(Duration.ofSeconds(3))
                    .shutdownTimeout(Duration.ofMillis(50)).build(), f -> {
                        StringRedisTemplate t = new StringRedisTemplate(f);
                        String k = Env.key("options", "k");
                        t.opsForValue().set(k, "v");
                        Check.eq("v", t.opsForValue().get(k), "GET");
                    });
        });

        add("standalone.custom-client-resources", "application-provided ClientResources (thread pool sizes)", () -> {
            ClientResources resources = DefaultClientResources.builder().ioThreadPoolSize(2).computationThreadPoolSize(2)
                    .build();
            try {
                Env.standalone(LettuceClientConfiguration.builder().clientResources(resources).build(), f -> {
                    StringRedisTemplate t = new StringRedisTemplate(f);
                    String k = Env.key("resources", "k");
                    t.opsForValue().set(k, "v");
                    Check.eq("v", t.opsForValue().get(k), "GET");
                });
            } finally {
                resources.shutdown(0, 1, TimeUnit.SECONDS);
            }
        });

        add("standalone.command-timeout", "a command exceeding commandTimeout surfaces as QueryTimeoutException", () -> Env
                .standalone(LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(300)).build(), f -> {
                    StringRedisTemplate t = new StringRedisTemplate(f);
                    Check.raises(QueryTimeoutException.class,
                            () -> t.opsForList().leftPop(Env.key("timeout", "empty-list"), Duration.ofSeconds(3)),
                            "BLPOP for 3s with a 300ms command timeout");
                }));

        add("standalone.exception-translation", "a Redis error surfaces as Spring DataAccessException", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("translation", "not-a-number");
            t.opsForValue().set(k, "abc");
            Check.raises(DataAccessException.class, () -> t.opsForValue().increment(k), "INCR on a non-numeric value");
        }));

        add("standalone.connect-failure", "an unreachable endpoint surfaces as RedisConnectionFailureException", () -> {
            LettuceClientConfiguration quick = LettuceClientConfiguration.builder()
                    .clientOptions(ClientOptions.builder()
                            .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofSeconds(2)).build()).build())
                    .commandTimeout(Duration.ofSeconds(2)).build();
            Env.with(new LettuceConnectionFactory(new RedisStandaloneConfiguration(Env.HOST, 1), quick),
                    f -> Check.raises(RedisConnectionFailureException.class,
                            () -> new StringRedisTemplate(f).opsForValue().get("any"), "GET against a closed port"));
        });

        add("standalone.pooling", "LettucePoolingClientConfiguration (commons-pool2), 8 threads on a pool of 4", () -> {
            GenericObjectPoolConfig<StatefulConnection<?, ?>> pool = new GenericObjectPoolConfig<>();
            pool.setMaxTotal(4);
            pool.setMaxIdle(4);
            pool.setMinIdle(1);
            LettuceConnectionFactory f = new LettuceConnectionFactory(Env.standaloneConfig(), LettucePoolingClientConfiguration
                    .builder().poolConfig(pool).commandTimeout(Duration.ofSeconds(5)).build());
            f.setShareNativeConnection(false);
            Env.with(f, factory -> concurrentIncrements(new StringRedisTemplate(factory), Env.key("pooling", "counter")));
        });

        add("standalone.pipelining-flush-policy", "LettuceConnectionFactory.setPipeliningFlushPolicy(flushOnClose)", () -> {
            LettuceConnectionFactory f = new LettuceConnectionFactory(Env.standaloneConfig(), Env.defaults());
            f.setPipeliningFlushPolicy(LettuceConnection.PipeliningFlushPolicy.flushOnClose());
            Env.with(f, factory -> {
                StringRedisTemplate t = new StringRedisTemplate(factory);
                String k = Env.key("flush-policy", "counter");
                List<Object> results = t.executePipelined((org.springframework.data.redis.core.RedisCallback<Object>) c -> {
                    for (int i = 0; i < 20; i++) {
                        c.stringCommands().incr(k.getBytes());
                    }
                    return null;
                });
                Check.eq(20, results.size(), "pipelined results");
                Check.eq("20", t.opsForValue().get(k), "counter after pipeline");
            });
        });
    }

    private static void protocol(ProtocolVersion version) throws Exception {
        ClientOptions options = ClientOptions.builder().protocolVersion(version).build();
        Env.standalone(LettuceClientConfiguration.builder().clientOptions(options).build(), f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("protocol-" + version, "hash");
            t.opsForHash().putAll(k, Map.of("a", "1", "b", "2"));
            Check.eq(Map.of("a", "1", "b", "2"), t.opsForHash().entries(k), "HGETALL");
            t.opsForZSet().add(k + ":z", "m", 1.5);
            Check.eq(1.5, t.opsForZSet().score(k + ":z", "m"), "ZSCORE");
            Check.eq(Boolean.TRUE, t.hasKey(k), "EXISTS");
        });
    }

    static void concurrentIncrements(StringRedisTemplate t, String key) throws Exception {
        int threads = 8, perThread = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Void>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit((Callable<Void>) () -> {
                    for (int j = 0; j < perThread; j++) {
                        t.opsForValue().increment(key);
                    }
                    return null;
                }));
            }
            for (Future<Void> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        Check.eq(Integer.toString(threads * perThread), t.opsForValue().get(key), "counter after concurrent increments");
    }

    private ConnectionScenarios() {
    }

}

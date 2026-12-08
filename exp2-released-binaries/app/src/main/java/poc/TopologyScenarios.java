package poc;

import static poc.Scenarios.add;

import java.util.Collection;

import org.springframework.data.redis.connection.RedisConfiguration;
import org.springframework.data.redis.connection.RedisSentinelConnection;
import org.springframework.data.redis.connection.RedisServer;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import io.lettuce.core.ReadFrom;

/** Authentication, Sentinel, master/replica reads and configuration from a Redis URI. */
final class TopologyScenarios {

    static void register() {

        add("auth.password", "RedisStandaloneConfiguration.setPassword against a requirepass server", () -> {
            RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(Env.HOST, Env.AUTH);
            configuration.setPassword(Env.PASSWORD);
            Env.with(new LettuceConnectionFactory(configuration, Env.defaults()), f -> roundTrip(f, "auth-password"));
        });

        add("auth.acl-user", "username + password (ACL user)", () -> {
            RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(Env.HOST, Env.AUTH);
            configuration.setUsername(Env.ACL_USER);
            configuration.setPassword(Env.ACL_PASSWORD);
            Env.with(new LettuceConnectionFactory(configuration, Env.defaults()), f -> roundTrip(f, "auth-acl"));
        });

        add("auth.wrong-password", "a wrong password is rejected with an exception", () -> {
            RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(Env.HOST, Env.AUTH);
            configuration.setPassword("not-the-password");
            Env.with(new LettuceConnectionFactory(configuration, Env.defaults()), f -> Check.raises(Exception.class,
                    () -> new StringRedisTemplate(f).opsForValue().get("any"), "GET with a wrong password"));
        });

        add("config.from-redis-uri", "LettuceConnectionFactory.createRedisConfiguration(\"redis://user:password@host:port/db\")",
                () -> {
                    RedisConfiguration configuration = LettuceConnectionFactory.createRedisConfiguration(
                            "redis://" + Env.ACL_USER + ":" + Env.ACL_PASSWORD + "@" + Env.HOST + ":" + Env.AUTH + "/1");
                    Check.that(configuration instanceof RedisStandaloneConfiguration,
                            "a RedisStandaloneConfiguration but was " + configuration.getClass().getSimpleName());
                    RedisStandaloneConfiguration standalone = (RedisStandaloneConfiguration) configuration;
                    Check.eq(Env.AUTH, standalone.getPort(), "port from the URI");
                    Check.eq(1, standalone.getDatabase(), "database from the URI");
                    Check.eq(Env.ACL_USER, standalone.getUsername(), "username from the URI");
                    Env.with(new LettuceConnectionFactory(standalone, Env.defaults()), f -> roundTrip(f, "uri-standalone"));
                });

        add("config.from-sentinel-uri", "LettuceConnectionFactory.createRedisConfiguration(\"redis-sentinel://...\")", () -> {
            RedisConfiguration configuration = LettuceConnectionFactory.createRedisConfiguration(
                    "redis-sentinel://" + Env.HOST + ":" + Env.SENTINEL + "?sentinelMasterId=" + Env.SENTINEL_MASTER);
            Check.that(configuration instanceof org.springframework.data.redis.connection.RedisSentinelConfiguration,
                    "a RedisSentinelConfiguration but was " + configuration.getClass().getSimpleName());
            Env.with(new LettuceConnectionFactory(
                    (org.springframework.data.redis.connection.RedisSentinelConfiguration) configuration, Env.defaults()),
                    f -> roundTrip(f, "uri-sentinel"));
        });

        add("sentinel.connect", "RedisSentinelConfiguration: data access through the sentinel-managed master", () -> Env
                .with(new LettuceConnectionFactory(Env.sentinelConfig(), Env.defaults()), f -> roundTrip(f, "sentinel")));

        add("sentinel.connection", "RedisSentinelConnection lists the monitored master", () -> Env
                .with(new LettuceConnectionFactory(Env.sentinelConfig(), Env.defaults()), f -> {
                    RedisSentinelConnection sentinel = f.getSentinelConnection();
                    try {
                        Collection<RedisServer> masters = sentinel.masters();
                        Check.that(masters.stream().anyMatch(m -> Env.SENTINEL_MASTER.equals(m.getName())),
                                "master '" + Env.SENTINEL_MASTER + "' in " + masters);
                    } finally {
                        sentinel.close();
                    }
                }));

        add("sentinel.read-from-replica", "RedisSentinelConfiguration with ReadFrom.REPLICA_PREFERRED",
                () -> Env.with(new LettuceConnectionFactory(Env.sentinelConfig(),
                        LettuceClientConfiguration.builder().readFrom(ReadFrom.REPLICA_PREFERRED).build()),
                        f -> replicatedRoundTrip(f, "sentinel-read-from")));

        add("masterreplica.static", "RedisStaticMasterReplicaConfiguration with ReadFrom.REPLICA_PREFERRED",
                () -> Env.with(new LettuceConnectionFactory(Env.masterReplicaConfig(),
                        LettuceClientConfiguration.builder().readFrom(ReadFrom.REPLICA_PREFERRED).build()),
                        f -> replicatedRoundTrip(f, "master-replica-static")));

        add("masterreplica.discovered", "standalone configuration with ReadFrom.REPLICA_PREFERRED (topology discovery)",
                () -> Env.standalone(LettuceClientConfiguration.builder().readFrom(ReadFrom.REPLICA_PREFERRED).build(),
                        f -> replicatedRoundTrip(f, "master-replica-discovered")));
    }

    private static void roundTrip(LettuceConnectionFactory f, String scenario) {
        StringRedisTemplate t = new StringRedisTemplate(f);
        String k = Env.key(scenario, "k");
        t.opsForValue().set(k, "v");
        Check.eq("v", t.opsForValue().get(k), "GET");
        Check.eq(1L, t.opsForValue().increment(k + ":n"), "INCR");
    }

    /** Writes go to the master, reads may be served by a replica: wait for replication. */
    static void replicatedRoundTrip(LettuceConnectionFactory f, String scenario) throws Exception {
        StringRedisTemplate t = new StringRedisTemplate(f);
        String k = Env.key(scenario, "k");
        t.opsForValue().set(k, "v");
        Check.eventually(3000, () -> "v".equals(t.opsForValue().get(k)), "replicated value readable");
        t.opsForHash().put(k + ":h", "f", "1");
        Check.eventually(3000, () -> "1".equals(t.opsForHash().get(k + ":h", "f")), "replicated hash field readable");
    }

    private TopologyScenarios() {
    }

}

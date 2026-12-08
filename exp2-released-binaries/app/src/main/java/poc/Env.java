package poc;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.connection.RedisClusterConfiguration;
import org.springframework.data.redis.connection.RedisSentinelConfiguration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.RedisStaticMasterReplicaConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * Redis endpoints (overridable with system properties) and helpers that create a started
 * {@link LettuceConnectionFactory} the way an application configures Spring Data Redis with Lettuce.
 */
public final class Env {

    public static final String HOST = System.getProperty("redis.host", "127.0.0.1");

    public static final int STANDALONE = Integer.getInteger("redis.standalone.port", 6390);

    public static final int REPLICA = Integer.getInteger("redis.replica.port", 6391);

    public static final int AUTH = Integer.getInteger("redis.auth.port", 6392);

    public static final int SENTINEL = Integer.getInteger("redis.sentinel.port", 26390);

    public static final int CLUSTER = Integer.getInteger("redis.cluster.port", 7390);

    public static final String SENTINEL_MASTER = System.getProperty("redis.sentinel.master", "mymaster");

    public static final String PASSWORD = System.getProperty("redis.auth.password", "foobared");

    public static final String ACL_USER = System.getProperty("redis.auth.acl.user", "spring");

    public static final String ACL_PASSWORD = System.getProperty("redis.auth.acl.password", "data");

    /** Code that uses a started connection factory. */
    @FunctionalInterface
    public interface Use {

        void accept(LettuceConnectionFactory factory) throws Exception;

    }

    public static String key(String scenario, String name) {
        return "poc:" + scenario + ":" + name;
    }

    public static LettuceClientConfiguration defaults() {
        return LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(5)).build();
    }

    public static RedisStandaloneConfiguration standaloneConfig() {
        return new RedisStandaloneConfiguration(HOST, STANDALONE);
    }

    public static RedisClusterConfiguration clusterConfig() {
        RedisClusterConfiguration configuration = new RedisClusterConfiguration(List.of(HOST + ":" + CLUSTER));
        configuration.setMaxRedirects(3);
        return configuration;
    }

    public static RedisSentinelConfiguration sentinelConfig() {
        return new RedisSentinelConfiguration(SENTINEL_MASTER, Set.of(HOST + ":" + SENTINEL));
    }

    public static RedisStaticMasterReplicaConfiguration masterReplicaConfig() {
        RedisStaticMasterReplicaConfiguration configuration = new RedisStaticMasterReplicaConfiguration(HOST, STANDALONE);
        configuration.addNode(HOST, REPLICA);
        return configuration;
    }

    public static void standalone(Use use) throws Exception {
        with(new LettuceConnectionFactory(standaloneConfig(), defaults()), use);
    }

    public static void standalone(LettuceClientConfiguration clientConfiguration, Use use) throws Exception {
        with(new LettuceConnectionFactory(standaloneConfig(), clientConfiguration), use);
    }

    public static void cluster(Use use) throws Exception {
        with(new LettuceConnectionFactory(clusterConfig(), defaults()), use);
    }

    public static void cluster(LettuceClientConfiguration clientConfiguration, Use use) throws Exception {
        with(new LettuceConnectionFactory(clusterConfig(), clientConfiguration), use);
    }

    /** Initializes and starts the factory, runs {@code use}, and always destroys the factory. */
    public static void with(LettuceConnectionFactory factory, Use use) throws Exception {
        try {
            factory.afterPropertiesSet();
            factory.start();
            use.accept(factory);
        } finally {
            try {
                factory.destroy();
            } catch (Throwable ignore) {
                // the scenario outcome is what matters
            }
        }
    }

    private Env() {
    }

}

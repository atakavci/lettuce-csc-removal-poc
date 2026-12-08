package poc;

import java.net.URL;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Facts about what is actually on the classpath of this run. Reported as {@code info} rows, not as checks. */
final class Classpath {

    /** The six types removed from the trimmed Lettuce build. */
    static final String[] REMOVED_TYPES = { "io.lettuce.core.support.caching.ClientSideCaching",
            "io.lettuce.core.support.caching.CacheFrontend", "io.lettuce.core.support.caching.CacheAccessor",
            "io.lettuce.core.support.caching.MapCacheAccessor", "io.lettuce.core.support.caching.RedisCache",
            "io.lettuce.core.support.caching.DefaultRedisCache" };

    static Map<String, String> facts() {

        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("env.java", System.getProperty("java.version"));
        facts.put("env.spring-data-redis-jar", jarOf("org.springframework.data.redis.core.RedisTemplate"));
        facts.put("env.lettuce-jar", jarOf("io.lettuce.core.RedisClient"));
        facts.put("env.reactor-core-jar", jarOf("reactor.core.publisher.Flux"));
        facts.put("env.netty-jar", jarOf("io.netty.channel.Channel"));
        facts.put("env.spring-core-jar", jarOf("org.springframework.core.SpringVersion"));

        List<String> present = new ArrayList<>();
        for (String type : REMOVED_TYPES) {
            try {
                Class.forName(type, false, Classpath.class.getClassLoader());
                present.add(type.substring(type.lastIndexOf('.') + 1));
            } catch (ClassNotFoundException | LinkageError e) {
                // not on the classpath
            }
        }
        facts.put("env.removed-types-on-classpath", present.size() + " of " + REMOVED_TYPES.length
                + (present.isEmpty() ? "" : " (" + String.join(", ", present) + ")"));
        return facts;
    }

    /** File name of the jar a class was loaded from (no directory, so results carry no local paths). */
    private static String jarOf(String className) {
        try {
            CodeSource source = Class.forName(className, false, Classpath.class.getClassLoader()).getProtectionDomain()
                    .getCodeSource();
            if (source == null) {
                return "unknown";
            }
            URL location = source.getLocation();
            String path = location.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        } catch (ClassNotFoundException | LinkageError e) {
            return "absent (" + e.getClass().getSimpleName() + ")";
        }
    }

    private Classpath() {
    }

}

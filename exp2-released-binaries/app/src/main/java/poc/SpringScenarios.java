package poc;

import static poc.Scenarios.add;

import java.time.Duration;
import java.util.List;

import org.springframework.cache.Cache;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.support.atomic.RedisAtomicLong;
import org.springframework.data.redis.support.collections.DefaultRedisList;
import org.springframework.data.redis.support.collections.DefaultRedisMap;

import poc.repo.Person;
import poc.repo.PersonRepository;
import poc.repo.RepositoryConfig;

/** Higher-level Spring Data Redis features that sit on top of the Lettuce connection factory. */
final class SpringScenarios {

    static void register() {

        // SDR 4.x writes to the cache asynchronously by default (put, evict and clear may be deferred), so every
        // step waits for its effect instead of assuming it is visible on the next line.
        add("spring.cache-manager", "RedisCacheManager: put/get/evict/evictIfPresent/invalidate/clear with a TTL",
                () -> Env.standalone(f -> {
                    RedisCacheManager manager = RedisCacheManager.builder(f)
                            .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofSeconds(60)))
                            .build();
                    manager.afterPropertiesSet();
                    Cache cache = manager.getCache("poc-books");
                    Check.that(cache != null, "a cache named poc-books");

                    cache.put("isbn-1", "Redis in Action");
                    Check.eventually(3000, () -> "Redis in Action".equals(cache.get("isbn-1", String.class)), "value readable after put");
                    Long ttl = new StringRedisTemplate(f).getExpire("poc-books::isbn-1");
                    Check.that(ttl != null && ttl > 0 && ttl <= 60, "cache entry TTL between 1 and 60 but was " + ttl);
                    cache.evict("isbn-1");
                    Check.eventually(3000, () -> cache.get("isbn-1") == null, "value gone after evict");

                    cache.put("isbn-2", "x");
                    Check.eventually(3000, () -> cache.get("isbn-2") != null, "value readable after put");
                    cache.evictIfPresent("isbn-2");
                    Check.eventually(3000, () -> cache.get("isbn-2") == null, "value gone after evictIfPresent");

                    cache.put("isbn-3", "y");
                    Check.eventually(3000, () -> cache.get("isbn-3") != null, "value readable after put");
                    cache.invalidate();
                    Check.eventually(3000, () -> cache.get("isbn-3") == null, "value gone after invalidate");

                    cache.put("isbn-4", "z");
                    Check.eventually(3000, () -> cache.get("isbn-4") != null, "value readable after put");
                    cache.clear();
                    Check.eventually(3000, () -> cache.get("isbn-4") == null, "value gone after clear");
                }));

        add("spring.repository", "@RedisHash entity with a CrudRepository and a derived query on an @Indexed field", () -> {
            try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(RepositoryConfig.class)) {
                PersonRepository repository = context.getBean(PersonRepository.class);
                repository.save(new Person("p-1", "Ada", 36));
                repository.save(new Person("p-2", "Alan", 41));
                Check.eq(2L, repository.count(), "count");
                Check.eq("Ada", repository.findById("p-1").map(Person::getName).orElse(null), "findById");
                List<Person> alans = repository.findByName("Alan");
                Check.eq(1, alans.size(), "findByName result size");
                Check.eq(41, alans.get(0).getAge(), "findByName result");
                repository.deleteById("p-1");
                Check.eq(false, repository.existsById("p-1"), "existsById after delete");
            }
        });

        add("spring.atomic-and-collections", "RedisAtomicLong, DefaultRedisList and DefaultRedisMap", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            RedisAtomicLong counter = new RedisAtomicLong(Env.key("support", "counter"), f);
            Check.eq(1L, counter.incrementAndGet(), "incrementAndGet");
            Check.eq(true, counter.compareAndSet(1, 10), "compareAndSet");
            Check.eq(10L, counter.get(), "get");
            DefaultRedisList<String> list = new DefaultRedisList<>(Env.key("support", "list"), t);
            list.add("a");
            list.add("b");
            Check.eq(List.of("a", "b"), List.copyOf(list), "RedisList content");
            DefaultRedisMap<String, String> map = new DefaultRedisMap<>(Env.key("support", "map"), t);
            map.put("k", "v");
            Check.eq("v", map.get("k"), "RedisMap value");
            Check.eq(1, map.size(), "RedisMap size");
        }));
    }

    private SpringScenarios() {
    }

}

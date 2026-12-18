package com.bakery.inventory;

import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Real Redis for tests of logic that lives in Redis commands and Lua scripts.
 * Needs the docker-compose Redis running; uses database 15 so dev keys in database 0 are never touched.
 */
public final class RedisTestSupport {

    private static StringRedisTemplate template;

    private RedisTestSupport() {
    }

    /** A template on an emptied test database. */
    public static synchronized StringRedisTemplate cleanTemplate() {
        if (template == null) {
            RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(
                    System.getenv().getOrDefault("REDIS_HOST", "localhost"),
                    Integer.parseInt(System.getenv().getOrDefault("REDIS_PORT", "6379"))
            );
            config.setDatabase(15);

            LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
            factory.afterPropertiesSet();
            factory.start();

            template = new StringRedisTemplate(factory);
        }

        template.execute(connection -> {
            connection.serverCommands().flushDb();
            return null;
        }, true);

        return template;
    }
}

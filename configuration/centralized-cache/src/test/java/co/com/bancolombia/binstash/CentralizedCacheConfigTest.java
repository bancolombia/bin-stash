package co.com.bancolombia.binstash;

import co.com.bancolombia.binstash.adapter.redis.RedisProperties;
import co.com.bancolombia.binstash.adapter.redis.RedisStash;
import co.com.bancolombia.binstash.config.CentralizedCacheConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import redis.embedded.RedisServer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class CentralizedCacheConfigTest {

    private static RedisServer redisServer;
    private CentralizedCacheConfig config;
    private RedisProperties redisProperties;

    @BeforeAll
    static void prepare() throws IOException {
        redisServer = new RedisServer(16379);
        redisServer.start();
    }

    @AfterAll
    static void clean() throws IOException {
        redisServer.stop();
    }

    @BeforeEach
    void before() {
        config = new CentralizedCacheConfig();
        redisProperties = new RedisProperties();
        redisProperties.setHost("localhost");
        redisProperties.setPort(16379);
    }

    @Test
    @DisplayName("Create redis stash")
    void createStash() {
        try (RedisStash stash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(stash);
        }
    }

    @Test
    @DisplayName("Create factory")
    void createFactory() {
        try (RedisStash stash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(config.newFactory(stash, new ObjectMapper()));
        }
    }
}

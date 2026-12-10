package co.com.bancolombia.binstash;

import co.com.bancolombia.binstash.adapter.redis.RedisProperties;
import co.com.bancolombia.binstash.adapter.redis.RedisStash;
import co.com.bancolombia.binstash.config.HybridCacheConfig;
import org.junit.jupiter.api.*;
import redis.embedded.RedisServer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class HybridCacheConfigTest {

    private static RedisServer redisServer;
    private HybridCacheConfig config;

    private RedisProperties redisProperties;

    @BeforeAll
    static void prepare() throws IOException {
        redisServer = new RedisServer(16380);
        redisServer.start();
    }

    @AfterAll
    static void clean() throws IOException {
        redisServer.stop();
    }

    @BeforeEach
    void before() {
        config = new HybridCacheConfig();
        redisProperties = new RedisProperties();
        redisProperties.setHost("localhost");
        redisProperties.setPort(16380);
    }

    @Test
    @DisplayName("Create object memory stash")
    void createMemStash() {
        assertNotNull(config.memStash(30, 1_000));
    }

    @Test
    @DisplayName("Create object redis stash")
    void createRedisStash() {
        try (RedisStash stash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(stash);
        }
    }

    @Test
    @DisplayName("Create map memory cache")
    void createMapLocalStash() {
        assertNotNull(config.localMapCache(config.memStash(30, 1_000)));
    }

    @Test
    @DisplayName("Create map redis cache")
    void createMapDistrStash() {
        try (RedisStash stash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(config.centralizedMapCache(stash));
        }
    }

    @Test
    @DisplayName("Create object memory cache")
    void createObjectLocalStash() {
        assertNotNull(config.localObjectCache(config.memStash(30, 1_000), new ObjectMapper()));
    }

    @Test
    @DisplayName("Create object redis cache")
    void createObjectDistrStash() {
        try (RedisStash stash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(config.centralizedObjectCache(stash, new ObjectMapper()));
        }
    }

    @Test
    @DisplayName("Create factory")
    void createFactory() {
        try (RedisStash objectStash = (RedisStash) config.redisStash(redisProperties);
             RedisStash mapStash = (RedisStash) config.redisStash(redisProperties)) {
            assertNotNull(config.hybridCacheFactory(
                    config.localObjectCache(config.memStash(30, 1_000), new ObjectMapper()),
                    config.centralizedObjectCache(objectStash, new ObjectMapper()),
                    config.localMapCache(config.memStash(30, 1_000)),
                    config.centralizedMapCache(mapStash)
                    )
            );
        }
    }
}

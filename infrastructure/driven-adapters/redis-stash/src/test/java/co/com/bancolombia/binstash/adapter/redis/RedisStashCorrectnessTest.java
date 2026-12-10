package co.com.bancolombia.binstash.adapter.redis;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;
import redis.embedded.RedisServer;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisStashCorrectnessTest {

    private static final int PORT = 16382;
    private static RedisServer redisServer;
    private RedisProperties properties;
    private RedisStash stash;

    @BeforeAll
    static void prepare() throws IOException {
        redisServer = new RedisServer(PORT);
        redisServer.start();
    }

    @AfterAll
    static void clean() throws IOException {
        redisServer.stop();
    }

    @BeforeEach
    void before() {
        properties = new RedisProperties();
        properties.setExpireTime(3600);
        properties.setHost("127.0.0.1");
        properties.setPort(PORT);
        stash = RedisStashFactory.redisStash(properties);
        stash.evictAll().block();
    }

    @AfterEach
    void after() {
        try {
            stash.evictAll().block();
        } catch (Exception ignored) {
            // stash may already be closed by a test
        }
        try {
            stash.close();
        } catch (Exception ignored) {
            // close is expected to be idempotent enough for teardown
        }
    }

    @Test
    @DisplayName("hSave uses the configured expireTime instead of a hard-coded 300s")
    void hSaveUsesConfiguredExpireTime() {
        StepVerifier.create(stash.hSave("map", Map.of("k", "v")))
                .expectNext(Map.of("k", "v"))
                .verifyComplete();
        assertTrue(ttl("map") > 300, "hash TTL should be the configured 3600s, not 300s, but was " + ttl("map"));
    }

    @Test
    @DisplayName("hDelete on a missing hash does not throw")
    void hDeleteOnMissingHash() {
        StepVerifier.create(stash.hDelete("absent"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    @DisplayName("exists uses EXISTS and works on a set index key")
    void existsOnSetIndex() {
        StepVerifier.create(stash.setSave("idx", "k", "v").then(stash.exists("idx")))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    @DisplayName("setSave applies a TTL to the index key")
    void setSaveExpiresTheIndexKey() {
        StepVerifier.create(stash.setSave("idx", "k", "v"))
                .expectNext("v")
                .verifyComplete();
        assertTrue(ttl("idx") > 0, "index key TTL should be > 0 but was " + ttl("idx"));
    }

    @Test
    @DisplayName("RedisStash is AutoCloseable and close is safe to call")
    void redisStashIsAutoCloseable() {
        assertInstanceOf(AutoCloseable.class, stash);
        stash.close();
        stash.close();
    }

    @Test
    @DisplayName("setSave with a shorter TTL does not shorten the set index TTL")
    void shorterTtlDoesNotShortenTheIndexTtl() throws InterruptedException {
        stash.setSave("idx", "a", "va", 3600).block();
        stash.setSave("idx", "b", "vb", 1).block();
        Thread.sleep(2_100);

        assertEquals(Boolean.TRUE, stash.exists("a").block());
        assertEquals(List.of("va"), stash.setGetAll("idx").collectList().block());
        assertTrue(ttl("idx") > 3000, "index key TTL should stay close to 3600s but was " + ttl("idx"));
    }

    @Test
    @DisplayName("setSave extends the set index TTL when the new member lives longer")
    void longerTtlExtendsTheIndexTtl() {
        stash.setSave("idx", "b", "vb", 60).block();
        stash.setSave("idx", "a", "va", 3600).block();

        assertTrue(ttl("idx") > 60, "index key TTL should be extended to 3600s but was " + ttl("idx"));
    }

    @Test
    @DisplayName("hDelete(key) deletes a hash")
    void hDeleteDeletesAHash() {
        stash.hSave("map", Map.of("f", "v")).block();

        StepVerifier.create(stash.hDelete("map"))
                .expectNext(true)
                .verifyComplete();
        assertEquals(Boolean.FALSE, stash.exists("map").block());
    }

    @Test
    @DisplayName("hDelete(key) does not delete a string")
    void hDeleteDoesNotDeleteAString() {
        stash.save("str", "v").block();

        StepVerifier.create(stash.hDelete("str"))
                .expectNext(false)
                .verifyComplete();
        assertEquals("v", stash.get("str").block());
    }

    @Test
    @DisplayName("hDelete(key) does not delete a set index")
    void hDeleteDoesNotDeleteASetIndex() {
        stash.setSave("idx", "k", "v").block();

        StepVerifier.create(stash.hDelete("idx"))
                .expectNext(false)
                .verifyComplete();
        assertTrue(stash.exists("idx").block());
    }

    private long ttl(String key) {
        RedisURI uri = RedisURI.builder().withHost("127.0.0.1").withPort(PORT).build();
        try (RedisClient client = RedisClient.create(uri);
             StatefulRedisConnection<String, String> connection = client.connect()) {
            return connection.sync().ttl(key);
        }
    }
}

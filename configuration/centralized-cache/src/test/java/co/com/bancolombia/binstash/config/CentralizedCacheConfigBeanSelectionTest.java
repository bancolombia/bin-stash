package co.com.bancolombia.binstash.config;

import co.com.bancolombia.binstash.adapter.redis.RedisStash;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyProperties;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyStash;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyStashFactory;
import co.com.bancolombia.binstash.model.api.Stash;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.embedded.RedisServer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class CentralizedCacheConfigBeanSelectionTest {

    private static final int EMBEDDED_REDIS_PORT = 16380;

    private static RedisServer redisServer;

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(CentralizedCacheConfig.class, JacksonTestConfig.class);

    @BeforeAll
    static void startEmbeddedRedis() throws IOException {
        redisServer = new RedisServer(EMBEDDED_REDIS_PORT);
        redisServer.start();
    }

    @AfterAll
    static void stopEmbeddedRedis() throws IOException {
        if (redisServer != null) {
            redisServer.stop();
        }
    }

    @Test
    @DisplayName("Should wire Redis as central stash when only stash.redis.host is configured")
    void shouldUseRedisWhenValkeyHostIsNotConfigured() {
        contextRunner
                .withPropertyValues(
                        "stash.redis.host=localhost",
                        "stash.redis.port=" + EMBEDDED_REDIS_PORT
                )
                .run(context -> {
                    assertEquals(1, context.getBeansOfType(Stash.class).size());
                    assertInstanceOf(RedisStash.class, context.getBean("centralMemStashBean"));
                    assertFalse(context.containsBean("valkeyProperties"));
                });
    }

    @Test
    @DisplayName("Should wire Redis when stash.valkey.host is empty")
    void shouldUseRedisWhenValkeyHostIsEmpty() {
        contextRunner
                .withPropertyValues(
                        "stash.valkey.host=",
                        "stash.redis.host=localhost",
                        "stash.redis.port=" + EMBEDDED_REDIS_PORT
                )
                .run(context -> {
                    assertInstanceOf(RedisStash.class, context.getBean("centralMemStashBean"));
                    assertFalse(context.containsBean("valkeyProperties"));
                });
    }

    @Test
    @DisplayName("Should enable Valkey when host contains special characters")
    void shouldEnableValkeyWhenHostContainsApostrophe() {
        ValkeyStash valkeyStash = mock(ValkeyStash.class);

        try (MockedStatic<ValkeyStashFactory> valkeyFactory = mockStatic(ValkeyStashFactory.class)) {
            valkeyFactory.when(() -> ValkeyStashFactory.valkeyStash(any(ValkeyProperties.class)))
                    .thenReturn(valkeyStash);

            contextRunner
                    .withPropertyValues(
                            "stash.valkey.host=o'brien",
                            "stash.valkey.port=" + EMBEDDED_REDIS_PORT,
                            "stash.redis.host=localhost",
                            "stash.redis.port=" + EMBEDDED_REDIS_PORT
                    )
                    .run(context -> {
                        assertSame(valkeyStash, context.getBean("centralMemStashBean"));
                        assertNotNull(context.getBean("valkeyProperties"));
                    });
        }
    }

    @Test
    @DisplayName("Should prefer Valkey over Redis when stash.valkey.host is set")
    void shouldUseValkeyWhenValkeyHostIsConfigured() {
        ValkeyStash valkeyStash = mock(ValkeyStash.class);

        try (MockedStatic<ValkeyStashFactory> valkeyFactory = mockStatic(ValkeyStashFactory.class)) {
            valkeyFactory.when(() -> ValkeyStashFactory.valkeyStash(any(ValkeyProperties.class)))
                    .thenReturn(valkeyStash);

            contextRunner
                    .withPropertyValues(
                            "stash.valkey.host=localhost",
                            "stash.valkey.port=" + EMBEDDED_REDIS_PORT,
                            "stash.redis.host=localhost",
                            "stash.redis.port=" + EMBEDDED_REDIS_PORT
                    )
                    .run(context -> {
                        assertSame(valkeyStash, context.getBean("centralMemStashBean"));
                        assertNotNull(context.getBean("valkeyProperties"));
                        assertFalse(context.getBean("centralMemStashBean") instanceof RedisStash);
                    });
        }
    }

    @Configuration
    static class JacksonTestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }
}
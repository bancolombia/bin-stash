package co.com.bancolombia.binstash.config;

import co.com.bancolombia.binstash.CentralizedCacheFactory;
import co.com.bancolombia.binstash.adapter.redis.RedisProperties;
import co.com.bancolombia.binstash.adapter.redis.RedisStashFactory;
import co.com.bancolombia.binstash.model.api.Stash;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class CentralizedCacheConfig {

    // "redisProperties" is kept as an alias so applications that inject this bean by its old name keep working.
    // Only this module declares the alias: if HybridCacheConfig declared it too, loading both configurations
    // would fail with a duplicate bean definition.
    @Bean(name = {"centralizedRedisProperties", "redisProperties"})
    @ConfigurationProperties(prefix = "stash.redis")
    public RedisProperties centralizedRedisProperties() {
        return new RedisProperties();
    }

    @Bean(name = "centralMemStashBean")
    public Stash redisStash(@Qualifier("centralizedRedisProperties") RedisProperties redisProperties) {
        return RedisStashFactory.redisStash(redisProperties);
    }

    @Bean
    public CentralizedCacheFactory newFactory(@Qualifier("centralMemStashBean") Stash centralizedStash,
                                              ObjectMapper objectMapper) {
        return new CentralizedCacheFactory(centralizedStash, objectMapper);
    }
}

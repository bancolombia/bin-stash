package co.com.bancolombia.binstash.config;

import co.com.bancolombia.binstash.HybridCacheFactory;
import co.com.bancolombia.binstash.SerializatorHelper;
import co.com.bancolombia.binstash.SingleTierMapCacheUseCase;
import co.com.bancolombia.binstash.SingleTierObjectCacheUseCase;
import co.com.bancolombia.binstash.adapter.memory.MemoryStash;
import co.com.bancolombia.binstash.adapter.redis.RedisProperties;
import co.com.bancolombia.binstash.adapter.redis.RedisStashFactory;
import co.com.bancolombia.binstash.adapter.valkey.OnNonBlankValkeyHostCondition;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyProperties;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyStashFactory;
import co.com.bancolombia.binstash.model.api.MapCache;
import co.com.bancolombia.binstash.model.api.ObjectCache;
import co.com.bancolombia.binstash.model.api.Stash;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class HybridCacheConfig {

    @Bean
    @ConfigurationProperties(prefix = "stash.redis")
    public RedisProperties redisProperties() {
        return new RedisProperties();
    }

    @Bean
    @Conditional(OnNonBlankValkeyHostCondition.class)
    @ConfigurationProperties(prefix ="stash.valkey")
    public ValkeyProperties valkeyProperties(){
        return new ValkeyProperties();
    }

    @Bean(name = "hybridMemStashBean")
    public Stash memStash(@Value("${stash.memory.expireTime:-1}") int localExpireTime,
                          @Value("${stash.memory.maxSize:10000}") int localMaxSize) {
        return new MemoryStash.Builder()
                .expireAfter(localExpireTime)
                .maxSize(localMaxSize)
                .build();
    }

    @Bean(name = "hybridCentralStashBean")
    @Conditional(OnNonBlankValkeyHostCondition.class)
    @ConditionalOnMissingBean(name = "hybridCentralStashBean")
    public Stash valkeyStash(ValkeyProperties valkeyProperties){
        return ValkeyStashFactory.valkeyStash(valkeyProperties);
    }

    @Bean(name = "hybridCentralStashBean")
    @ConditionalOnMissingBean(name = "hybridCentralStashBean")
    public Stash redisStash(RedisProperties redisProperties) {
        return RedisStashFactory.redisStash(redisProperties);
    }

    @Bean(name = "hybridLocalObjCacheBean")
    public <V> ObjectCache<V> localObjectCache(@Qualifier("hybridMemStashBean") Stash memStash,
                                           ObjectMapper objectMapper) {
        return new SingleTierObjectCacheUseCase<>(memStash,
                new SerializatorHelper<>(objectMapper));
    }

    @Bean(name = "hybridCentralObjCacheBean")
    public <V> ObjectCache<V> centralizedObjectCache(@Qualifier("hybridCentralStashBean") Stash cacheStash,
                                                 ObjectMapper objectMapper) {
        return new SingleTierObjectCacheUseCase<>(cacheStash,
                new SerializatorHelper<>(objectMapper));
    }

    @Bean(name = "hybridLocalMapCacheBean")
    public MapCache localMapCache(@Qualifier("hybridMemStashBean") Stash memStash) {
        return new SingleTierMapCacheUseCase(memStash);
    }

    @Bean(name = "hybridCentralMapCacheBean")
    public MapCache centralizedMapCache(@Qualifier("hybridCentralStashBean") Stash cacheStash) {
        return new SingleTierMapCacheUseCase(cacheStash);
    }

    @Bean
    public <V> HybridCacheFactory<V> hybridCacheFactory(@Qualifier("hybridLocalObjCacheBean") ObjectCache<V> localObjectCache,
                                                    @Qualifier("hybridCentralObjCacheBean") ObjectCache<V> centralizedObjectCache,
                                                    @Qualifier("hybridLocalMapCacheBean") MapCache localMapCache,
                                                    @Qualifier("hybridCentralMapCacheBean") MapCache centralizedMapCache) {
        return new HybridCacheFactory<>(localObjectCache, centralizedObjectCache,
                localMapCache, centralizedMapCache);
    }
}

package co.com.bancolombia.binstash.config;

import co.com.bancolombia.binstash.CentralizedCacheFactory;
import co.com.bancolombia.binstash.adapter.redis.RedisProperties;
import co.com.bancolombia.binstash.adapter.redis.RedisStashFactory;
import co.com.bancolombia.binstash.adapter.valkey.OnNonBlankValkeyHostCondition;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyProperties;
import co.com.bancolombia.binstash.adapter.valkey.ValkeyStashFactory;
import co.com.bancolombia.binstash.model.api.Stash;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class CentralizedCacheConfig {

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

    @Bean(name = "centralMemStashBean")
    @Conditional(OnNonBlankValkeyHostCondition.class)
    @ConditionalOnMissingBean(name = "centralMemStashBean")
    public Stash valkeyStash(ValkeyProperties valkeyProperties){
        return ValkeyStashFactory.valkeyStash(valkeyProperties);
    }

    @Bean(name = "centralMemStashBean")
    @ConditionalOnMissingBean(name = "centralMemStashBean")
    public Stash redisStash(RedisProperties redisProperties) {
        return RedisStashFactory.redisStash(redisProperties);
    }

    @Bean
    public CentralizedCacheFactory newFactory(@Qualifier("centralMemStashBean") Stash centralizedStash,
                                              ObjectMapper objectMapper) {
        return new CentralizedCacheFactory(centralizedStash, objectMapper);
    }
}

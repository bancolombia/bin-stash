package co.com.bancolombia.binstash;

import co.com.bancolombia.binstash.model.api.MapCache;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Set;

@RequiredArgsConstructor
public class DoubleTierMapCacheUseCase implements MapCache {

    private final MapCache localCache;
    private final MapCache centralizedCache;
    private final RuleEvaluatorUseCase ruleEvaluatorUseCase;

    @Override
    public Mono<Map<String, String>> saveMap(String key, Map<String, String> value) {
        return saveMap(key, value, -1);
    }

    @Override
    public Mono<Map<String, String>> saveMap(String key, Map<String, String> value, int ttl) {
        return localCache.saveMap(key, value, ttl)
                .doOnSuccess(saved -> HybridSync.upstream(ruleEvaluatorUseCase, key,
                        () -> centralizedCache.existsMap(key)
                                .filter(elementExistsInDistCache -> !elementExistsInDistCache)
                                .flatMap(absent -> centralizedCache.saveMap(key, value, ttl))));
    }

    @Override
    public Mono<String> saveMap(String key, String field, String value) {
        return saveMap(key, field, value, -1);
    }

    @Override
    public Mono<String> saveMap(String key, String field, String value, int ttl) {
        return Mono.fromSupplier(() -> ruleEvaluatorUseCase.evalForUpstreamSync(key))
                .flatMap(upstreamAllowed -> {
                    if (!Boolean.TRUE.equals(upstreamAllowed)) {
                        // the local cache is the only store for this key, so writing the field there is fine
                        return localCache.saveMap(key, field, value, ttl);
                    }
                    // Upstream sync is allowed, so the centralized cache holds the full map. Writing a single
                    // field locally could create a local map with only that field, and a later getMap(key) would
                    // return it without the other fields. Write the field to the centralized cache instead (only
                    // if it is absent there, as for the other upstream writes) and drop the local map, so the next
                    // getMap(key) reloads the whole map. Both steps run inline so that a centralized failure
                    // reaches the caller and the local map is only dropped once the centralized write succeeded.
                    return centralizedCache.existsMap(key, field)
                            .flatMap(existsInCentralized -> Boolean.TRUE.equals(existsInCentralized)
                                    ? Mono.just(value)
                                    : centralizedCache.saveMap(key, field, value, ttl))
                            .then(Mono.defer(() -> localCache.evictMap(key)))
                            .thenReturn(value);
                });
    }

    @Override
    public Mono<String> getMap(String key, String field) {
        return localCache.getMap(key, field)
            .switchIfEmpty(Mono.defer(() ->
                Mono.just(ruleEvaluatorUseCase.evalForUpstreamSync(key))
                    .filter(shouldFetchFromDist -> shouldFetchFromDist)
                    // A single field is never copied into the local map: it could create a partial local map,
                    // and even in an existing local map it would get a fresh TTL and outlive the other fields.
                    .flatMap(shouldFetch -> this.centralizedCache.getMap(key, field))
            ));
    }

    @Override
    public Mono<Map<String, String>> getMap(String key) {
        return localCache.getMap(key)
            .switchIfEmpty(Mono.defer(() ->
                Mono.just(ruleEvaluatorUseCase.evalForUpstreamSync(key))
                    .filter(shouldFetchFromDist -> shouldFetchFromDist)
                    .flatMap(shouldFetch -> this.centralizedCache.getMap(key)
                        .doOnNext(next -> HybridSync.downstream(ruleEvaluatorUseCase, key,
                                () -> this.localCache.saveMap(key, next))))
            ));
    }

    @Override
    public Mono<Boolean> existsMap(String key) {
        return localCache.existsMap(key);
    }

    @Override
    public Mono<Boolean> existsMap(String key, String field) {
        return localCache.existsMap(key, field);
    }

    @Override
    public Mono<Set<String>> keySet() {
        return localCache.keySet();
    }

    @Override
    public Flux<String> keys(String pattern, int limit) {
        return localCache.keys(pattern, limit);
    }

    @Override
    public Mono<Boolean> evictMap(String key) {
        return localCache.evictMap(key)
                .doOnSuccess(evicted -> HybridSync.upstream(ruleEvaluatorUseCase, key,
                        () -> centralizedCache.evictMap(key)));
    }

    @Override
    public Mono<Boolean> evictMap(String key, String field) {
        return localCache.evictMap(key, field)
                .doOnSuccess(evicted -> HybridSync.upstream(ruleEvaluatorUseCase, key,
                        () -> centralizedCache.evictMap(key, field)));
    }

}

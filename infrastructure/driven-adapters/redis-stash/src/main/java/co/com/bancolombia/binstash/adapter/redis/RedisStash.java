package co.com.bancolombia.binstash.adapter.redis;

import co.com.bancolombia.binstash.model.InvalidKeyException;
import co.com.bancolombia.binstash.model.api.Stash;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.KeyValue;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RedisStash implements Stash {

    private static final String ERROR_KEY_MSG = "Caching key cannot be null";
    private static final String INVALID_PATTERN_MSG = "Invalid pattern for keys";

    private static final int DEFAULT_PER_KEY_EXPIRATION_SECONDS = 300;
    static final int SET_GET_ALL_BATCH_SIZE = 500;
    static final int SCAN_COUNT = 1000;

    private final RedisReactiveCommands<String, String> redisReactiveCommands;

    private final int expireAfter;

    @Override
    public Mono<String> save(String key, String value, int ttl) {
        if (StringUtils.isAnyBlank(key, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.set(key, value, SetArgs.Builder.ex(computeTtl(ttl)))
                    .map(r -> value);
        }
    }

    @Override
    public Mono<String> save(String key, String value) {
        return save(key, value, this.expireAfter); // with default expire ttl
    }

    @Override
    public Mono<String> get(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.get(key);
        }
    }

    /**
     * Walks the whole keyspace with {@code SCAN} (see {@link #keys(String, int)}) instead of {@code KEYS}, which
     * blocks the server until it has read every key.
     */
    @Override
    public Mono<Set<String>> keySet() {
        return scan("*", 0).collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * Walks the keyspace with {@code SCAN}, asking for at most {@value #SCAN_COUNT} keys per call, and stops as soon
     * as {@code limit} keys were emitted. {@code SCAN} may return a key more than once, so the result may hold
     * duplicates.
     */
    @Override
    public Flux<String> keys(String pattern, int limit) {
        if (StringUtils.isBlank(pattern)) {
            return Flux.error(new IllegalArgumentException(INVALID_PATTERN_MSG));
        }
        return scan(pattern, limit);
    }

    // expand walks the pages without nesting one subscriber per page, and there is no state shared between
    // subscriptions. The next page is only read when the subscriber still requests keys.
    private Flux<String> scan(String pattern, int limit) {
        ScanArgs scanArgs = new ScanArgs().match(pattern).limit(limit > 0 ? Math.min(limit, SCAN_COUNT) : SCAN_COUNT);
        Flux<String> scanned = scanPage("0", scanArgs)
                .expand(page -> page.isFinished() ? Mono.empty() : scanPage(page.getCursor(), scanArgs))
                .concatMapIterable(KeyScanCursor::getKeys);
        return limit > 0 ? scanned.take(limit) : scanned;
    }

    // Deferred, so the SCAN of a page is only sent when the page is subscribed.
    private Mono<KeyScanCursor<String>> scanPage(String cursor, ScanArgs scanArgs) {
        return Mono.defer(() -> redisReactiveCommands.scan(ScanCursor.of(cursor), scanArgs));
    }

    @Override
    public Mono<Boolean> exists(String key) {
        return this.get(key)
                .map(r -> true)
                .defaultIfEmpty(false);
    }

    @Override
    public Mono<Boolean> evict(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.del(key)
                    .map(num -> num > 0);
        }
    }

    @Override
    public Mono<Boolean> evictAll() {
        return redisReactiveCommands.flushdb()
                .map(reply -> true);
    }

    @Override
    public Mono<Map<String, String>> hSave(String key, Map<String, String> value) {
        return hSave(key, value, DEFAULT_PER_KEY_EXPIRATION_SECONDS);
    }

    @Override
    public Mono<Map<String, String>> hSave(String key, Map<String, String> value, int ttl) {
        if (StringUtils.isBlank(key) || value == null) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hset(key, value)
                    .zipWith(redisReactiveCommands.expire(key, computeTtl(ttl)))
                    .map(r -> value);
        }
    }

    @Override
    public Mono<String> hSave(String key, String field, String value) {
        return hSave(key, field, value, DEFAULT_PER_KEY_EXPIRATION_SECONDS);
    }

    @Override
    public Mono<String> hSave(String key, String field, String value, int ttl) {
        if (StringUtils.isAnyBlank(key, field, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hset(key, field, value)
                    .zipWith(redisReactiveCommands.expire(key, computeTtl(ttl)))
                    .map(r -> value);
        }
    }

    @Override
    public Mono<String> hGet(String key, String field) {
        if (StringUtils.isAnyBlank(key, field)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hget(key, field);
        }
    }

    @Override
    public Mono<Map<String, String>> hGetAll(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hgetall(key)
                    .collectMap(KeyValue::getKey, KeyValue::getValue);
        }
    }

    @Override
    public Mono<Boolean> hDelete(String key, String field) {
        if (StringUtils.isAnyBlank(key, field)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hdel(key, field).map(count -> count == 1);
        }
    }

    @Override
    public Mono<Boolean> hDelete(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.hgetall(key).map(KeyValue::getKey)
                    .collectList()
                    .map(fields -> fields.toArray(new String[]{}))
                    .flatMap(fields -> redisReactiveCommands.hdel(key, fields))
                    .map(count -> count >= 1);
        }
    }

    private int computeTtl(int cadidateTtl) {
        int computed;
        if (cadidateTtl > 0) {
            computed = cadidateTtl;
        }
        else if (cadidateTtl < 0 && this.expireAfter > 0) {
            computed = this.expireAfter;
        }
        else {
            computed = DEFAULT_PER_KEY_EXPIRATION_SECONDS;
        }
        return computed;
    }

    @Override
    public Mono<String> setSave(String indexKey, String key, String value, int ttl) {
        if (StringUtils.isAnyBlank(indexKey, key, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.set(key, value, SetArgs.Builder.ex(computeTtl(ttl)))
                    .flatMap(r -> redisReactiveCommands.sadd(indexKey, key))
                    .map(r -> value);
        }
    }

    @Override
    public Mono<String> setSave(String indexKey, String key, String value) {
        return this.setSave(indexKey, key, value, this.expireAfter);
    }

    /**
     * Reads the member keys with {@code SMEMBERS}, then fetches their values with {@code MGET} in batches of
     * {@value #SET_GET_ALL_BATCH_SIZE} keys. Members whose values have expired are removed from the set with
     * one {@code SREM} per batch.
     */
    @Override
    public Flux<String> setGetAll(String indexKey) {
        if (StringUtils.isAnyBlank(indexKey)) {
            return Flux.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.smembers(indexKey)
                    .collectList()
                    .flatMapMany(keys -> Flux.fromIterable(partition(keys, SET_GET_ALL_BATCH_SIZE))
                            .concatMap(batch -> fetchSetMembers(indexKey, batch)));
        }
    }

    private Flux<String> fetchSetMembers(String indexKey, List<String> batch) {
        if (batch.isEmpty()) {
            return Flux.empty();
        }
        return redisReactiveCommands.mget(batch.toArray(new String[0]))
                .collectList()
                .flatMapMany(results -> {
                    List<String> values = new ArrayList<>();
                    List<String> expired = new ArrayList<>();
                    for (KeyValue<String, String> result : results) {
                        if (result.hasValue()) {
                            values.add(result.getValue());
                        } else {
                            expired.add(result.getKey());
                        }
                    }
                    Mono<Void> cleanup = expired.isEmpty()
                            ? Mono.empty()
                            : redisReactiveCommands.srem(indexKey, expired.toArray(new String[0]))
                                    .then()
                                    // best-effort: a failed cleanup shouldn't fail the read; the next call retries it
                                    .onErrorResume(e -> Mono.empty());
                    return Flux.fromIterable(values).concatWith(cleanup.thenMany(Flux.empty()));
                });
    }

    static List<List<String>> partition(List<String> keys, int batchSize) {
        List<List<String>> batches = new ArrayList<>();
        for (int i = 0; i < keys.size(); i += batchSize) {
            batches.add(List.copyOf(keys.subList(i, Math.min(i + batchSize, keys.size()))));
        }
        return batches;
    }

    @Override
    public Mono<Boolean> setRemove(String indexKey, String key) {
        if (StringUtils.isAnyBlank(indexKey, key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return redisReactiveCommands.srem(indexKey, key)
                    .filter(result -> result == 1)
                    .flatMap( unused -> redisReactiveCommands.del(key))
                    .map(count -> count == 1)
                    .defaultIfEmpty(Boolean.FALSE);
        }
    }
}

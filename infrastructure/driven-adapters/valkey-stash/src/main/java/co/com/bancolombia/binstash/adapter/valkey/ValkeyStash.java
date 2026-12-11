package co.com.bancolombia.binstash.adapter.valkey;

import co.com.bancolombia.binstash.model.InvalidKeyException;
import co.com.bancolombia.binstash.model.api.Stash;
import glide.api.GlideClient;
import glide.api.models.commands.SetOptions;
import glide.api.models.commands.scan.ScanOptions;
import org.apache.commons.lang3.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ExecutionException;

public class ValkeyStash implements Stash, AutoCloseable {

    private static final String ERROR_KEY_MSG = "Caching key cannot be null";
    private static final String INVALID_PATTERN_MSG = "Invalid pattern for keys";

    private static final int DEFAULT_PER_KEY_EXPIRATION_SECONDS = 300;
    private static final int SET_GET_ALL_MAX_CONCURRENCY = 32;

    private final GlideClient glideClient;
    private final int expireAfter;

    ValkeyStash(GlideClient glideClient, int expireAfter) {
        this.glideClient = glideClient;
        this.expireAfter = expireAfter;

    }

    @Override
    public Mono<Map<String, String>> hSave(String key, Map<String, String> value) {
        return hSave(key, value, this.expireAfter);
    }

    @Override
    public Mono<Map<String, String>> hSave(String key, Map<String, String> value, int ttl) {
        if (StringUtils.isBlank(key) || value == null) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.hset(key, value))
                    .flatMap(fields -> Mono.fromFuture(() -> glideClient.expire(key, computeTtl(ttl))))
                    .thenReturn(value);
        }
    }

    @Override
    public Mono<String> hSave(String key, String field, String value) {
        return hSave(key, field, value, this.expireAfter);
    }

    @Override
    public Mono<String> hSave(String key, String field, String value, int ttl) {
        if (StringUtils.isAnyBlank(key, field, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return hSave(key, Map.of(field, value), ttl)
                    .thenReturn(value);

        }
    }

    @Override
    public Mono<String> hGet(String key, String field) {
        if (StringUtils.isAnyBlank(key, field)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.hget(key, field));
        }
    }

    @Override
    public Mono<Map<String, String>> hGetAll(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.hgetall(key));
        }
    }

    @Override
    public Mono<Boolean> hDelete(String key, String field) {
        if (StringUtils.isAnyBlank(key, field)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.hdel(key, new String[]{field}))
                    .map(count -> count == 1);
        }
    }

    @Override
    public Mono<Boolean> hDelete(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.hgetall(key))
                    .map(Map::keySet)
                    .filter(fields -> !fields.isEmpty())
                    .flatMap(fields -> Mono.fromFuture(() ->
                            glideClient.hdel(
                                    key, fields.toArray(new String[0])
                            )))
                    .map(count -> count >= 1)
                    .defaultIfEmpty(Boolean.FALSE);
        }
    }

    @Override
    public Mono<String> save(String key, String value, int ttl) {
        if (StringUtils.isAnyBlank(key, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {

            return Mono.fromFuture(() -> glideClient.set(key,
                            value,
                            SetOptions.builder()
                                    .expiry(SetOptions.Expiry.Seconds(computeTtl(ttl)))
                                    .build()))
                    .thenReturn(value);
        }
    }

    @Override
    public Mono<String> save(String key, String value) {
        return save(key, value, this.expireAfter);
    }

    @Override
    public Mono<String> get(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.get(key));
        }
    }

    @Override
    public Mono<Set<String>> keySet() {
        return Mono.fromFuture(() -> glideClient.keys("*"))
                .map(keys -> {
                    if (keys.length == 0) {
                        return new HashSet<String>();
                    }
                    return new HashSet<>(Arrays.asList(keys));
                });
    }

    @Override
    public Flux<String> keys(String pattern, int limit) {
        if (StringUtils.isBlank(pattern)) {
            return Flux.error(new IllegalArgumentException(INVALID_PATTERN_MSG));
        }
        return Flux.defer(() -> {
            final ScanOptions scanOptions = ScanOptions.builder()
                    .matchPattern(pattern)
                    .count(limit > 0 ? (long) limit : Long.MAX_VALUE)
                    .build();
            Flux<String> scanned = scanRecursive("0", scanOptions);
            return limit > 0 ? scanned.take(limit) : scanned;
        });
    }

    private Flux<String> scanRecursive(String cursor, ScanOptions scanOptions) {
        return Flux.defer(() ->
                Mono.fromFuture(() -> glideClient.scan(cursor, scanOptions))
                        .flatMapMany(scanResult -> {
                            String nextCursor = String.valueOf(scanResult[0]);
                            Object[] rawKeys = (Object[]) scanResult[1];

                            List<String> keys = new ArrayList<>();
                            if (rawKeys != null) {
                                for (Object rawKey : rawKeys) {
                                    if (rawKey != null) {
                                        keys.add(rawKey.toString());
                                    }
                                }
                            }

                            Flux<String> currentBatch = Flux.fromIterable(keys);
                            boolean finished = "0".equals(nextCursor);
                            if (finished) {
                                return currentBatch;
                            }
                            return currentBatch.concatWith(
                                    scanRecursive(nextCursor, scanOptions)
                            );
                        })
        );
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
            return Mono.fromFuture(() -> glideClient.del(new String[]{key}))
                    .map(num -> num > 0);
        }
    }

    @Override
    public Mono<Boolean> evictAll() {
        return Mono.fromFuture(() -> glideClient.flushdb())
                .map(reply -> true);
    }

    @Override
    public Mono<String> setSave(String indexKey, String key, String value, int ttl) {
        if (StringUtils.isAnyBlank(indexKey, key, value)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return save(key, value, ttl)
                    .flatMap(r -> Mono.fromFuture(() -> glideClient.sadd(indexKey, new String[]{key})))
                    .map(r -> value);
        }
    }

    @Override
    public Mono<String> setSave(String indexKey, String key, String value) {
        return setSave(indexKey, key, value, this.expireAfter);
    }

    @Override
    public Flux<String> setGetAll(String indexKey) {
        if (StringUtils.isAnyBlank(indexKey)) {
            return Flux.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.smembers(indexKey))
                    .flatMapMany(members -> {
                        if (members == null || members.isEmpty()) {
                            return Flux.empty();
                        }
                        return Flux.fromIterable(members);
                    })
                    .flatMap(memberKey ->
                                    get(memberKey).switchIfEmpty(removeStaleIndexMember(indexKey, memberKey)),
                            SET_GET_ALL_MAX_CONCURRENCY
                    );
        }
    }

    @Override
    public Mono<Boolean> setRemove(String indexKey, String key) {
        if (StringUtils.isAnyBlank(indexKey, key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            return Mono.fromFuture(() -> glideClient.srem(indexKey, new String[]{key}))
                    .filter(result -> result == 1)
                    .flatMap(unused -> Mono.fromFuture(() -> glideClient.del(new String[]{key})))
                    .map(count -> count == 1)
                    .defaultIfEmpty(Boolean.FALSE);
        }
    }

    private Mono<String> removeStaleIndexMember(String indexKey, String memberKey) {
        return Mono.fromFuture(() -> glideClient.srem(indexKey, new String[]{memberKey}))
                .flatMap(ignored -> Mono.<String>empty())
                .onErrorResume(error -> Mono.<String>empty());
    }

    private long computeTtl(int cadidateTtl) {
        long computed;
        if (cadidateTtl > 0) {
            computed = (long) cadidateTtl;
        } else if (cadidateTtl < 0 && this.expireAfter > 0) {
            computed = (long) this.expireAfter;
        } else {
            computed = DEFAULT_PER_KEY_EXPIRATION_SECONDS;
        }
        return computed;
    }

    @Override
    public void close() {
        try {
            glideClient.close();
        } catch (ExecutionException e) {
            throw new IllegalStateException("Error closing Valkey client", e);
        }
    }

}

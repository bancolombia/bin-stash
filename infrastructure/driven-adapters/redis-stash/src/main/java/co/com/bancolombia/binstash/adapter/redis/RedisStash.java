package co.com.bancolombia.binstash.adapter.redis;

import co.com.bancolombia.binstash.model.InvalidKeyException;
import co.com.bancolombia.binstash.model.api.Stash;
import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisClient;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.ScriptOutputType;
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
import java.util.logging.Level;
import java.util.logging.Logger;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RedisStash implements Stash, AutoCloseable {

    private static final String ERROR_KEY_MSG = "Caching key cannot be null";
    private static final String INVALID_PATTERN_MSG = "Invalid pattern for keys";

    private static final int DEFAULT_PER_KEY_EXPIRATION_SECONDS = 300;
    static final int SET_GET_ALL_BATCH_SIZE = 500;

    private static final Logger LOGGER = Logger.getLogger(RedisStash.class.getName());

    /**
     * Sets the TTL of the key only if it has no TTL or its TTL is shorter than the requested one, so a shorter TTL
     * never cuts short the life of a set index that still holds longer-lived members. Unlike {@code EXPIRE GT}
     * (Redis 7+), this works on Redis 6.2.
     */
    private static final String EXTEND_TTL_SCRIPT =
            "local ttl = redis.call('TTL', KEYS[1]) "
            + "if ttl >= 0 and ttl >= tonumber(ARGV[1]) then return 0 end "
            + "return redis.call('EXPIRE', KEYS[1], ARGV[1])";

    /**
     * Deletes the key only if it is a hash, so {@code hDelete(key)} does not remove strings or set indexes.
     * {@code TYPE} and {@code DEL} run in one script so the check and the delete are atomic.
     */
    private static final String DELETE_HASH_SCRIPT =
            "if redis.call('TYPE', KEYS[1])['ok'] == 'hash' then return redis.call('DEL', KEYS[1]) end "
            + "return 0";

    private final RedisReactiveCommands<String, String> redisReactiveCommands;

    private final int expireAfter;

    private final RedisClient redisClient;

    private final AutoCloseable connection;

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

    @Override
    public Mono<Set<String>> keySet() {
        return redisReactiveCommands.keys("*").collectList()
                .map(HashSet::new);
    }

    @Override
    public Flux<String> keys(String pattern, int limit) {
        if (StringUtils.isBlank(pattern)) {
            return Flux.error(new IllegalArgumentException(INVALID_PATTERN_MSG));
        }
        final ScanArgs scanArgs = new ScanArgs().match(pattern).limit(limit <= 0 ? Long.MAX_VALUE : limit);
        final int[] emitted = {0};
        return scanRecursive("0", scanArgs, emitted, limit);
    }

    private Flux<String> scanRecursive(String cursor, ScanArgs scanArgs, int[] emitted, int limit) {
        return Flux.defer(() ->
                redisReactiveCommands.scan(ScanCursor.of(cursor), scanArgs)
                        .flatMapMany(scanResult -> {
                            List<String> keys = scanResult.getKeys();
                            emitted[0] += keys.size();
                            Flux<String> currentBatch = Flux.fromIterable(keys);
                            if (scanResult.isFinished() || emitted[0] >= limit) {
                                return currentBatch;
                            }
                            return currentBatch.concatWith(
                                    scanRecursive(scanResult.getCursor(), scanArgs, emitted, limit)
                            );
                        })
        );
    }

    @Override
    public Mono<Boolean> exists(String key) {
        if (StringUtils.isBlank(key)) {
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        }
        return redisReactiveCommands.exists(key).map(count -> count > 0);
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
        return hSave(key, value, -1);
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
        return hSave(key, field, value, -1);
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
            return redisReactiveCommands.<Long>eval(DELETE_HASH_SCRIPT, ScriptOutputType.INTEGER,
                            new String[]{key})
                    .next()
                    .map(count -> count != null && count > 0)
                    .defaultIfEmpty(Boolean.FALSE);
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
            int computed = computeTtl(ttl);
            return redisReactiveCommands.set(key, value, SetArgs.Builder.ex(computed))
                    .flatMap(r -> redisReactiveCommands.sadd(indexKey, key))
                    .flatMap(r -> redisReactiveCommands.<Long>eval(EXTEND_TTL_SCRIPT, ScriptOutputType.INTEGER,
                            new String[]{indexKey}, String.valueOf(computed)).next())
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

    @Override
    public void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (Exception e) {
                // the client shutdown below still releases the event loop
                LOGGER.log(Level.WARNING, "Could not close the Redis connection", e);
            }
        }
        if (redisClient != null) {
            redisClient.shutdown();
        }
    }
}

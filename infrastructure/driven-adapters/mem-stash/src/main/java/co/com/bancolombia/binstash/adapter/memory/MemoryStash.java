package co.com.bancolombia.binstash.adapter.memory;

import co.com.bancolombia.binstash.model.InvalidKeyException;
import co.com.bancolombia.binstash.model.InvalidValueException;
import co.com.bancolombia.binstash.model.api.Stash;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.RemovalCause;
import lombok.AccessLevel;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MemoryStash implements Stash {

    private static final int DEFAULT_PER_KEY_EXPIRATION_SECONDS = 300;
    private static final String ERROR_KEY_MSG = "Caching key cannot be null";
    private static final String ERROR_VALUE_MSG = "Caching empty or null value not allowed";

    private final ConcurrentHashMap<String, Set<String>> indexKeyMap = new ConcurrentHashMap<>();

    private final Cache<String, MemoryStash.Entry> caffeineCache;
    private final Cache<String, ConcurrentHashMap<String, MemoryStash.Entry>> hashCache;
    private final int expireAfter;

    @Override
    public Mono<String> save(String key, String value) {
        return save(key, value, -1);
    }

    @Override
    public Mono<String> save(String key, String value, int ttl) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isBlank(key))
                throw new InvalidKeyException(ERROR_KEY_MSG);
            caffeineCache.put(key, new Entry(value, computeTtl(ttl)));
            return value;
        });
    }

    @Override
    public Mono<Map<String, String>> hSave(String key, Map<String, String> value) {
        return hSave(key, value, -1);
    }

    public Mono<Map<String, String>> hSave(String key, Map<String, String> value, int ttl) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isBlank(key)) {
                throw new InvalidKeyException(ERROR_KEY_MSG);
            }
            if (value == null || value.isEmpty()) {
                throw new InvalidValueException(ERROR_VALUE_MSG);
            }
            int computed = computeTtl(ttl);
            hashCache.asMap().compute(key, (k, fields) -> {
                ConcurrentHashMap<String, Entry> updated = fields == null ? new ConcurrentHashMap<>() : fields;
                value.forEach((name, item) -> updated.put(name, new Entry(item, computed)));
                return updated;
            });
            return value;
        });
    }

    @Override
    public Mono<String> hSave(String key, String name, String value) {
        return hSave(key, name, value, -1);
    }

    public Mono<String> hSave(String key, String name, String value, int ttl) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isAnyBlank(key, name)) {
                throw new InvalidKeyException(ERROR_KEY_MSG);
            }
            if (StringUtils.isBlank(value)) {
                throw new InvalidValueException(ERROR_KEY_MSG);
            }
            Entry entry = new Entry(value, computeTtl(ttl));
            hashCache.asMap().compute(key, (k, fields) -> {
                ConcurrentHashMap<String, Entry> updated = fields == null ? new ConcurrentHashMap<>() : fields;
                updated.put(name, entry);
                return updated;
            });
            return value;
        });
    }

    @Override
    public Mono<String> get(String key) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isBlank(key))
                throw new InvalidKeyException(ERROR_KEY_MSG);
            return caffeineCache.getIfPresent(key);
        })
        .filter(entry -> !entry.amIExpired(System.currentTimeMillis()))
        .map(Entry::getData);
    }

    @Override
    public Mono<Set<String>> keySet() {
        return Mono.fromSupplier(() -> {
            pruneExpired();
            Set<String> keys = new HashSet<>(liveStringKeys());
            keys.addAll(liveHashKeys());
            return keys;
        });
    }

    @Override
    public Flux<String> keys(String pattern, int limit) {
        String glob = StringUtils.isBlank(pattern) ? "*" : pattern;
        return Flux.fromStream(() -> {
            pruneExpired();
            Set<String> keys = new HashSet<>(liveStringKeys());
            keys.addAll(liveHashKeys());
            return keys.stream()
                    .filter(k -> globMatches(glob, k))
                    .limit(limit <= 0 ? Integer.MAX_VALUE : limit);
        });
    }

    @Override
    public Mono<String> hGet(String key, String name) {
        if (StringUtils.isAnyBlank(key, name))
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        return Mono.fromSupplier(() -> fieldEntry(key, name))
                .map(Entry::getData);
    }

    @Override
    public Mono<Map<String, String>> hGetAll(String key) {
        if (StringUtils.isBlank(key))
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        return Mono.fromSupplier(() -> liveFields(key))
                .filter(dataMap -> !dataMap.isEmpty());
    }

    @Override
    public Mono<Boolean> exists(String key) {
        if (StringUtils.isBlank(key))
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        return this.get(key)
                .map(r -> true)
                .defaultIfEmpty(false)
                .flatMap(found -> found ? Mono.just(true) : Mono.fromSupplier(() -> !liveFields(key).isEmpty()));
    }

    @Override
    public Mono<Boolean> evict(String key) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isBlank(key))
                return false;
            caffeineCache.invalidate(key);
            hashCache.invalidate(key);
            return true;
        });
    }

    @Override
    public Mono<Boolean> hDelete(String key, String name) {
        if (StringUtils.isAnyBlank(key, name))
            return Mono.just(false);
        return Mono.fromSupplier(() -> {
            boolean[] removed = {false};
            hashCache.asMap().computeIfPresent(key, (k, fields) -> {
                removed[0] = fields.remove(name) != null;
                return fields.isEmpty() ? null : fields;
            });
            return removed[0];
        });
    }

    @Override
    public Mono<Boolean> hDelete(String key) {
        if (StringUtils.isBlank(key))
            return Mono.error(new InvalidKeyException(ERROR_KEY_MSG));
        return Mono.fromSupplier(() -> {
            boolean present = hashCache.getIfPresent(key) != null;
            hashCache.invalidate(key);
            return present;
        });
    }

    @Override
    public Mono<Boolean> evictAll() {
        return Mono.fromSupplier(() -> {
            indexKeyMap.clear();
            caffeineCache.invalidateAll();
            hashCache.invalidateAll();
            return true;
        });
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
        return Mono.fromSupplier( () ->{
            if (StringUtils.isAnyBlank(indexKey, key, value)) {
                throw new InvalidKeyException(ERROR_KEY_MSG);
            } else {
                caffeineCache.put(key, new Entry(value, computeTtl(ttl)));
                indexKeyMap.computeIfAbsent(indexKey, k ->
                        ConcurrentHashMap.newKeySet()).add(key);
                return value;
            }
        });
    }

    @Override
    public Mono<String> setSave(String indexKey, String key, String value) {
        return setSave(indexKey, key, value, -1);
    }

    @Override
    public Flux<String> setGetAll(String indexKey) {
        if (StringUtils.isAnyBlank(indexKey)) {
            return Flux.error(new InvalidKeyException(ERROR_KEY_MSG));
        } else {
            Set<String> keys = indexKeyMap.getOrDefault(indexKey, Set.of());
            return Flux.fromIterable(Set.copyOf(keys))
                    .flatMap(key -> {
                        Entry entry = caffeineCache.getIfPresent(key);
                        if (entry != null && !entry.amIExpired(System.currentTimeMillis())) {
                            return Mono.just(entry.getData());
                        } else {
                            dropFromIndex(indexKey, key);
                            return Mono.empty();
                        }
                    });
        }
    }

    @Override
    public Mono<Boolean> setRemove(String indexKey, String key) {
        return Mono.fromSupplier(() -> {
            if (StringUtils.isAnyBlank(indexKey, key)) {
                throw new InvalidKeyException(ERROR_KEY_MSG);
            } else {
                boolean removed = dropFromIndex(indexKey, key);
                caffeineCache.invalidate(key);
                return removed;
            }
        });
    }

    private boolean dropFromIndex(String indexKey, String key) {
        Set<String> set = indexKeyMap.get(indexKey);
        if (set == null) {
            return false;
        }
        boolean removed = set.remove(key);
        if (set.isEmpty()) {
            indexKeyMap.remove(indexKey, set);
        }
        return removed;
    }

    private void removeKeyFromAllIndexes(String key) {
        indexKeyMap.entrySet().removeIf(entry -> {
            entry.getValue().remove(key);
            return entry.getValue().isEmpty();
        });
    }

    private void pruneExpired() {
        caffeineCache.cleanUp();
        hashCache.cleanUp();
        long now = System.currentTimeMillis();
        hashCache.asMap().forEach((key, fields) -> {
            fields.values().removeIf(entry -> entry.amIExpired(now));
            if (fields.isEmpty()) {
                hashCache.invalidate(key);
            }
        });
    }

    private Set<String> liveStringKeys() {
        long now = System.currentTimeMillis();
        return caffeineCache.asMap().entrySet().stream()
                .filter(e -> !e.getValue().amIExpired(now))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private Set<String> liveHashKeys() {
        return hashCache.asMap().keySet().stream()
                .filter(key -> !liveFields(key).isEmpty())
                .collect(Collectors.toSet());
    }

    private Entry fieldEntry(String key, String name) {
        ConcurrentHashMap<String, Entry> fields = hashCache.getIfPresent(key);
        if (fields == null) {
            return null;
        }
        Entry entry = fields.get(name);
        if (entry == null || entry.amIExpired(System.currentTimeMillis())) {
            if (entry != null) {
                fields.remove(name, entry);
                if (fields.isEmpty()) {
                    hashCache.invalidate(key);
                }
            }
            return null;
        }
        return entry;
    }

    private Map<String, String> liveFields(String key) {
        ConcurrentHashMap<String, Entry> fields = hashCache.getIfPresent(key);
        if (fields == null) {
            return Map.of();
        }
        long now = System.currentTimeMillis();
        Map<String, String> live = new HashMap<>();
        fields.entrySet().removeIf(e -> {
            if (e.getValue().amIExpired(now)) {
                return true;
            }
            live.put(e.getKey(), e.getValue().getData());
            return false;
        });
        if (fields.isEmpty()) {
            hashCache.invalidate(key);
        }
        return live;
    }

    int indexSize() {
        return indexKeyMap.size();
    }

    long stringCacheSize() {
        caffeineCache.cleanUp();
        return caffeineCache.estimatedSize();
    }

    @Data
    public static final class Entry {
        private String data;
        private long expiresAt;

        public Entry(String data, int ttlSecods) {
            this.data = data;
            this.expiresAt = System.currentTimeMillis() + (ttlSecods * 1_000L);
        }

        public boolean amIExpired(long timestamp) {
            return timestamp > this.expiresAt;
        }
    }

    private static long remainingNanos(Entry entry) {
        long remainingMs = entry.getExpiresAt() - System.currentTimeMillis();
        return TimeUnit.MILLISECONDS.toNanos(Math.max(0, remainingMs));
    }

    private static long remainingNanos(ConcurrentHashMap<String, Entry> fields) {
        long now = System.currentTimeMillis();
        long maxExpires = now;
        for (Entry entry : fields.values()) {
            if (entry.getExpiresAt() > maxExpires) {
                maxExpires = entry.getExpiresAt();
            }
        }
        return TimeUnit.MILLISECONDS.toNanos(Math.max(0, maxExpires - now));
    }

    public static final class Builder {
        private int expireAfter = -1; // seconds
        private int maxSize = 1_000;

        public Builder expireAfter(int seconds) {
            this.expireAfter  = seconds;
            return this;
        }

        public Builder maxSize(int size) {
            this.maxSize = size;
            return this;
        }

        public MemoryStash build() {
            MemoryStash[] owner = new MemoryStash[1];
            Cache<String, Entry> strings = Caffeine.newBuilder()
                    .maximumSize(this.maxSize)
                    .executor(Runnable::run)
                    .expireAfter(new Expiry<String, Entry>() {
                        @Override
                        public long expireAfterCreate(String key, Entry value, long currentTime) {
                            return remainingNanos(value);
                        }

                        @Override
                        public long expireAfterUpdate(String key, Entry value, long currentTime,
                                                      long currentDuration) {
                            return remainingNanos(value);
                        }

                        @Override
                        public long expireAfterRead(String key, Entry value, long currentTime,
                                                    long currentDuration) {
                            return currentDuration;
                        }
                    })
                    .removalListener((String key, Entry value, RemovalCause cause) -> {
                        MemoryStash stash = owner[0];
                        if (stash != null && key != null && cause != RemovalCause.REPLACED) {
                            stash.removeKeyFromAllIndexes(key);
                        }
                    })
                    .build();
            Cache<String, ConcurrentHashMap<String, Entry>> hashes = Caffeine.newBuilder()
                    .maximumSize(this.maxSize)
                    .executor(Runnable::run)
                    .expireAfter(new Expiry<String, ConcurrentHashMap<String, Entry>>() {
                        @Override
                        public long expireAfterCreate(String key,
                                                      ConcurrentHashMap<String, Entry> value,
                                                      long currentTime) {
                            return remainingNanos(value);
                        }

                        @Override
                        public long expireAfterUpdate(String key,
                                                      ConcurrentHashMap<String, Entry> value,
                                                      long currentTime,
                                                      long currentDuration) {
                            return remainingNanos(value);
                        }

                        @Override
                        public long expireAfterRead(String key,
                                                    ConcurrentHashMap<String, Entry> value,
                                                    long currentTime,
                                                    long currentDuration) {
                            return currentDuration;
                        }
                    })
                    .build();
            MemoryStash stash = new MemoryStash(strings, hashes, this.expireAfter);
            owner[0] = stash;
            return stash;
        }
    }

    /**
     * Redis-style glob: {@code *} {@code ?} {@code [abc]} {@code [^a]} {@code [a-z]}
     * and {@code \x} escapes. Worst case O(glob length * key length).
     */
    static boolean globMatches(String glob, String key) {
        int g = 0, k = 0, starG = -1, starK = -1;
        while (k < key.length()) {
            if (g < glob.length() && glob.charAt(g) == '*') {
                starG = ++g;
                starK = k;
                continue;
            }
            int next = g < glob.length() ? matchToken(glob, g, key.charAt(k)) : -1;
            if (next >= 0) {
                g = next;
                k++;
            } else if (starG >= 0) {
                g = starG;
                k = ++starK;
            } else {
                return false;
            }
        }
        while (g < glob.length() && glob.charAt(g) == '*') {
            g++;
        }
        return g == glob.length();
    }

    /** Index after the token at {@code g} if it matches {@code c}, otherwise -1. */
    private static int matchToken(String glob, int g, char c) {
        char t = glob.charAt(g);
        if (t == '?') {
            return g + 1;
        }
        if (t == '\\' && g + 1 < glob.length()) {
            return glob.charAt(g + 1) == c ? g + 2 : -1;
        }
        if (t == '[') {
            int i = g + 1;
            boolean negate = i < glob.length() && glob.charAt(i) == '^';
            if (negate) {
                i++;
            }
            boolean found = false;
            while (i < glob.length() && glob.charAt(i) != ']') {
                if (glob.charAt(i) == '\\' && i + 1 < glob.length()) {
                    found |= glob.charAt(i + 1) == c;
                    i += 2;
                } else if (i + 2 < glob.length() && glob.charAt(i + 1) == '-' && glob.charAt(i + 2) != ']') {
                    char lo = (char) Math.min(glob.charAt(i), glob.charAt(i + 2));
                    char hi = (char) Math.max(glob.charAt(i), glob.charAt(i + 2));
                    found |= c >= lo && c <= hi;
                    i += 3;
                } else {
                    found |= glob.charAt(i) == c;
                    i++;
                }
            }
            if (i >= glob.length()) {
                return c == '[' ? g + 1 : -1; // unclosed '[' is a literal
            }
            return found != negate ? i + 1 : -1;
        }
        return t == c ? g + 1 : -1;
    }

}

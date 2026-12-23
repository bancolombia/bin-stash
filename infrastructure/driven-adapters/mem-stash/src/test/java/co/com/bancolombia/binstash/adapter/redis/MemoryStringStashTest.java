package co.com.bancolombia.binstash.adapter.redis;

import co.com.bancolombia.binstash.adapter.memory.MemoryStash;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryStringStashTest {

    private static final String TEST_KEY = "key1";
    private static final String TEST_VALUE = "Hello World";

    private MemoryStash stash;
    private Map<String, String> demoMap;

    @BeforeEach
    void prepare() {
        demoMap = new HashMap<>();
        demoMap.put("name", "Peter");
        demoMap.put("lastName", "Parker");

        stash = new MemoryStash.Builder()
                .expireAfter(1)
                .maxSize(10)
                .build();
    }

    @AfterEach
    void clean() {
        stash.evictAll();
        stash = null;
    }

    @Test
    @DisplayName("Should create instance")
    void testCreate() {
        MemoryStash stash2 = new MemoryStash.Builder()
                .expireAfter(2)
                .maxSize(10)
                .build();
        assertNotNull(stash2);
    }

    @Test
    @DisplayName("Should create instance with defaults")
    void testCreateWithDefaults() {
        MemoryStash stash2 = new MemoryStash.Builder()
                .build();
        assertNotNull(stash2);
    }

    @Test
    @DisplayName("Should save element")
    void testSave() {
        StepVerifier.create(stash.save(TEST_KEY, TEST_VALUE))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should save element whit ttl")
    void testSaveWhitTtl() {
        StepVerifier.create(stash.save(TEST_KEY, TEST_VALUE,1))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should not save with null key")
    void testSaveWithNullKey() {
        StepVerifier.create(stash.save(null, TEST_VALUE))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should save then get element")
    void testSaveGet() {
        Mono<String> op = stash.save(TEST_KEY, TEST_VALUE)
                .then(stash.get(TEST_KEY));

        StepVerifier.create(op)
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should get empty on unexistent key")
    void testGetEmpty() {
        StepVerifier.create(stash.get("unexistent-key"))
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should handle get with null key")
    void testGetNullKey() {
        StepVerifier.create(stash.get(null))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should save, expire, then try to get element")
    void testPutExpireGet() {
        Mono<String> op = stash.save(TEST_KEY, TEST_VALUE)
                .delayElement(Duration.ofSeconds(2))
                .then(stash.get(TEST_KEY));

        StepVerifier.create(op)
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should save, evict, then try to get element")
    void testPutEvictGet() {
        Mono<String> op = stash.save(TEST_KEY, TEST_VALUE)
                .then(stash.evict(TEST_KEY))
                .then(stash.get(TEST_KEY));

        StepVerifier.create(op)
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should test if key exists")
    void testExists() {
        Mono<Boolean> op = stash.save(TEST_KEY, TEST_VALUE)
                .then(stash.exists(TEST_KEY));

        StepVerifier.create(op)
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        StepVerifier.create(stash.exists("unexistent-key"))
                .expectSubscription()
                .expectNext(false)
                .expectComplete()
                .verify();

        StepVerifier.create(stash.exists(null))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }


    @Test
    @DisplayName("Should handle null key on evit")
    void testEvictWithNullKey() {
        StepVerifier.create(stash.evict(null))
                .expectSubscription()
                .expectNext(false)
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should save keys, then evict all")
    void testPutEvictAll() {
        Mono<String> op = stash.save(TEST_KEY, TEST_VALUE)
                .then(stash.save(TEST_KEY+"b", TEST_VALUE))
                .then(stash.evictAll())
                .then(stash.get(TEST_KEY));

        StepVerifier.create(op)
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should allow get all keys")
    void testGetKeys() {
        Mono<Set<String>> op = stash.save(TEST_KEY, TEST_VALUE)
                        .then(stash.keySet());

        StepVerifier.create(op)
                .expectSubscription()
                .expectNext(Set.of(TEST_KEY))
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should allow get keys given a pattern")
    void testGetKeysPattern() {
        stash.save(TEST_KEY, TEST_VALUE).subscribe();
        Flux<String> op = stash.keys("*", 1);

        StepVerifier.create(op)
                .expectSubscription()
                .expectNext(TEST_KEY)
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should treat a null or blank pattern as * and match every key")
    void testGetKeysBlankPattern() {
        StepVerifier.create(stash.save("k1", TEST_VALUE).then(stash.save("k2", TEST_VALUE)))
                .expectNextCount(1)
                .verifyComplete();

        for (String pattern : new String[]{null, "", "  ", "\t"}) {
            StepVerifier.create(stash.keys(pattern, 0).collect(java.util.stream.Collectors.toSet()))
                    .expectNext(Set.of("k1", "k2"))
                    .verifyComplete();
            StepVerifier.create(stash.keys(pattern, 1).count())
                    .expectNext(1L)
                    .verifyComplete();
        }
        // a pattern with spaces around it isn't blank, so it is matched as written
        StepVerifier.create(stash.keys(" k1", 0))
                .verifyComplete();
    }

    @Test
    @DisplayName("Should not get keys given a pattern")
    void testGetKeysPatternMiss() {
        stash.save(TEST_KEY, TEST_VALUE).subscribe();
        Flux<String> op = stash.keys("foo*", 1);

        StepVerifier.create(op)
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should save element with indexKey and retrieve it")
    void testSSaveAndSetGetAll() {
        String indexKey = "group1";
        StepVerifier.create(stash.setSave(indexKey, TEST_KEY, TEST_VALUE))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();

        StepVerifier.create(stash.setGetAll(indexKey))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();
    }


    @Test
    @DisplayName("Should save element with indexKey and ttl, then expire")
    void testSetSaveWithTtlExpire() throws Exception {
        String indexKey = "group2";
        Field field = stash.getClass().getDeclaredField("indexKeyMap");
        field.setAccessible(true);
        ConcurrentHashMap<String, Set<String>> indexKeyMap = (ConcurrentHashMap<String, Set<String>>) field.get(stash);

        StepVerifier.create(stash.setSave(indexKey, TEST_KEY, TEST_VALUE, 1))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();

        assertFalse(indexKeyMap.get(indexKey).isEmpty());

        StepVerifier.create(stash.setGetAll(indexKey).delaySubscription(Duration.ofSeconds(2)))
                .expectSubscription()
                .expectComplete()
                .verify();

        assertTrue(Objects.isNull(indexKeyMap.get(indexKey)));

    }

    @Test
    @DisplayName("Should not save with null indexKey")
    void testSetSaveWithNullIndexKey() {
        StepVerifier.create(stash.setSave(null, TEST_KEY, TEST_VALUE))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should remove element from indexKey")
    void testSetRemove() {
        String indexKey = "group3";

        StepVerifier.create(stash.setSave(indexKey, TEST_KEY, TEST_VALUE))
                .expectSubscription()
                .expectNext(TEST_VALUE)
                .expectComplete()
                .verify();

        StepVerifier.create(stash.setRemove(indexKey, TEST_KEY))
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        StepVerifier.create(stash.setGetAll(indexKey))
                .expectSubscription()
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("Should handle setRemove with null key")
    void testSetRemoveWithNullKey() {
        StepVerifier.create(stash.setRemove("group4", null))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should handle setGetAll with null indexKey")
    void testSetGetAllWithNullIndexKey() {
        StepVerifier.create(stash.setGetAll(null))
                .expectSubscription()
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("keys() treats a dot in the glob as a literal character")
    void keysTreatsDotAsLiteral() {
        StepVerifier.create(
                        stash.save("abc", TEST_VALUE)
                                .then(stash.save("a.c", TEST_VALUE))
                                .thenMany(stash.keys("a.c", 0))
                                .collectList()
                )
                .assertNext(keys -> assertEquals(Set.of("a.c"), new HashSet<>(keys)))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys() does not throw when the glob contains regex metacharacters")
    void keysDoesNotThrowOnRegexMetacharacters() {
        StepVerifier.create(
                        stash.save("abc", TEST_VALUE)
                                .then(stash.save("a(bc", TEST_VALUE))
                                .thenMany(stash.keys("a(b*", 0))
                                .collectList()
                )
                .assertNext(keys -> assertEquals(Set.of("a(bc"), new HashSet<>(keys)))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys() finishes quickly on a many-star glob over many keys")
    void keysPathologicalPatternDoesNotHang() {
        MemoryStash large = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(2000)
                .build();
        String thirtyA = "a".repeat(30);
        Flux.range(0, 1000)
                .concatMap(n -> large.save(thirtyA + n, TEST_VALUE))
                .then()
                .block();
        String pattern = "*a".repeat(8) + "*b";
        assertTimeoutPreemptively(Duration.ofSeconds(1), () ->
                StepVerifier.create(large.keys(pattern, 0).collectList())
                        .assertNext(keys -> assertTrue(keys.isEmpty()))
                        .verifyComplete()
        );
        large.evictAll().block();
    }

    @Test
    @DisplayName("keys() supports Redis character classes")
    void keysSupportsCharacterClasses() {
        stash.save("user:5abc", TEST_VALUE)
                .then(stash.save("user:xabc", TEST_VALUE))
                .then(stash.save("hallo", TEST_VALUE))
                .then(stash.save("hbllo", TEST_VALUE))
                .then(stash.save("hcllo", TEST_VALUE))
                .block();
        StepVerifier.create(stash.keys("user:[0-9]*", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of("user:5abc"), new HashSet<>(keys)))
                .verifyComplete();
        StepVerifier.create(stash.keys("user:[^x]*", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of("user:5abc"), new HashSet<>(keys)))
                .verifyComplete();
        StepVerifier.create(stash.keys("h[a-b]llo", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of("hallo", "hbllo"), new HashSet<>(keys)))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys() supports backslash escapes in globs and classes")
    void keysSupportsEscapes() {
        stash.save("a*b", TEST_VALUE)
                .then(stash.save("axb", TEST_VALUE))
                .then(stash.save("x]y", TEST_VALUE))
                .block();
        StepVerifier.create(stash.keys("a\\*b", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of("a*b"), new HashSet<>(keys)))
                .verifyComplete();
        StepVerifier.create(stash.keys("x[\\]]y", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of("x]y"), new HashSet<>(keys)))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys() lets * and ? match a newline in the key")
    void keysStarMatchesNewlineInKey() {
        String withNewline = "line1\nline2";
        StepVerifier.create(
                        stash.save(withNewline, TEST_VALUE)
                                .then(stash.save("line1line2", TEST_VALUE))
                                .then(stash.save("unrelated", TEST_VALUE))
                                .thenMany(stash.keys("line1?line2", 0))
                                .collectList()
                )
                .assertNext(keys -> assertEquals(Set.of(withNewline), new HashSet<>(keys)))
                .verifyComplete();
        StepVerifier.create(stash.keys("line1*line2", 0).collectList())
                .assertNext(keys -> assertEquals(Set.of(withNewline, "line1line2"), new HashSet<>(keys)))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys() supports ? as a single-character wildcard")
    void keysSupportsSingleCharacterWildcard() {
        StepVerifier.create(
                        stash.save("ab", TEST_VALUE)
                                .then(stash.save("abc", TEST_VALUE))
                                .then(stash.save("a-c", TEST_VALUE))
                                .thenMany(stash.keys("a?c", 0))
                                .collectList()
                )
                .assertNext(keys -> assertEquals(Set.of("abc", "a-c"), new HashSet<>(keys)))
                .verifyComplete();
    }

}

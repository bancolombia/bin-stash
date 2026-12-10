package co.com.bancolombia.binstash.adapter.memory;

import co.com.bancolombia.binstash.model.InvalidKeyException;
import co.com.bancolombia.binstash.model.InvalidValueException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryStashReviewTest {

    private MemoryStash stash;

    @AfterEach
    void clean() {
        if (stash != null) {
            stash.evictAll().block();
        }
    }

    @Test
    @DisplayName("setSave does not lose a key when another thread keeps emptying the same set")
    void setSaveLostWhenIndexEmptiedConcurrently() throws Exception {
        stash = new MemoryStash.Builder().maxSize(100_000).build();
        AtomicBoolean stop = new AtomicBoolean();
        Thread other = new Thread(() -> {
            while (!stop.get()) {
                stash.setSave("idx", "a", "va").block();
                stash.setRemove("idx", "a").block();
            }
        });
        other.start();
        int lost = 0;
        for (int i = 0; i < 200_000; i++) {
            String k = "c" + i;
            stash.setSave("idx", k, "vc").block();
            if (!stash.setGetAll("idx").collectList().block().contains("vc")) {
                lost++;
            }
            stash.setRemove("idx", k).block();
        }
        stop.set(true);
        other.join();
        assertEquals(0, lost);
    }

    @Test
    @DisplayName("setGetAll reads the set when it is subscribed, not when it is built")
    void setGetAllIsLazy() {
        stash = new MemoryStash.Builder().maxSize(100).build();
        stash.setSave("idx", "a", "va").block();
        Flux<String> f = stash.setGetAll("idx");
        stash.setSave("idx", "b", "vb").block();
        StepVerifier.create(f.collectList())
                .assertNext(values -> assertEquals(Set.of("va", "vb"), Set.copyOf(values)))
                .verifyComplete();
        // Re-subscription sees later changes too.
        stash.setSave("idx", "c", "vc").block();
        StepVerifier.create(f.collectList())
                .assertNext(values -> assertEquals(Set.of("va", "vb", "vc"), Set.copyOf(values)))
                .verifyComplete();
    }

    @Test
    @DisplayName("removing a key only touches the sets that contain it and clears the reverse map")
    void reverseIndexIsCleanedOnRemoval() throws Exception {
        stash = new MemoryStash.Builder().maxSize(100).build();
        stash.setSave("a", "k", "v").block();
        stash.setSave("b", "k", "v").block();
        stash.setSave("c", "other", "v").block();
        assertEquals(Set.of("a", "b"), reverseIndexes("k"));
        assertEquals(Set.of("c"), reverseIndexes("other"));

        // evict removes the value, so the key leaves both sets it belonged to.
        stash.evict("k").block();
        assertTrue(stash.setGetAll("a").collectList().block().isEmpty());
        assertTrue(stash.setGetAll("b").collectList().block().isEmpty());
        assertEquals(List.of("v"), stash.setGetAll("c").collectList().block());
        assertFalse(reverseMap().containsKey("k"));
        assertEquals(1, stash.indexSize());

        stash.evictAll().block();
        assertTrue(reverseMap().isEmpty());
        assertEquals(0, stash.indexSize());
    }

    @Test
    @DisplayName("expired hash fields are dropped without removing a hash that still has live fields")
    void expiredHashFieldsArePrunedAtomically() throws Exception {
        stash = new MemoryStash.Builder().expireAfter(60).maxSize(100).build();
        stash.hSave("h", "short", "v1", 1).block();
        stash.hSave("h", "long", "v2", 60).block();
        stash.hSave("gone", "short", "v3", 1).block();
        Thread.sleep(1_300);
        assertEquals(Set.of("h"), stash.keySet().block());
        assertEquals(Map.of("long", "v2"), stash.hGetAll("h").block());
        StepVerifier.create(stash.keys("*", 0).collectList())
                .assertNext(keys -> assertEquals(List.of("h"), keys))
                .verifyComplete();
    }

    @Test
    @DisplayName("hSave with a blank value reports the value error")
    void hSaveBlankValueUsesValueMessage() {
        stash = new MemoryStash.Builder().maxSize(10).build();
        StepVerifier.create(stash.hSave("h", "f", " ", 10))
                .expectErrorSatisfies(e -> {
                    assertTrue(e instanceof InvalidValueException, e.toString());
                    assertEquals("Caching empty or null value not allowed", e.getMessage());
                })
                .verify();
    }

    @Test
    @DisplayName("hDelete(key, field) with a blank argument errors like RedisStash")
    void hDeleteFieldBlankArgumentErrors() {
        stash = new MemoryStash.Builder().maxSize(10).build();
        StepVerifier.create(stash.hDelete("h", ""))
                .expectError(InvalidKeyException.class)
                .verify();
        StepVerifier.create(stash.hDelete("", "f"))
                .expectError(InvalidKeyException.class)
                .verify();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Set<String>> reverseMap() throws Exception {
        Field f = MemoryStash.class.getDeclaredField("keyIndexMap");
        f.setAccessible(true);
        return (ConcurrentHashMap<String, Set<String>>) f.get(stash);
    }

    private Set<String> reverseIndexes(String key) throws Exception {
        return Set.copyOf(reverseMap().getOrDefault(key, Set.of()));
    }
}

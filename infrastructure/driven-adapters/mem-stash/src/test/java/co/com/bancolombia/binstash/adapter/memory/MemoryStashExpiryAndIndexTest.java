package co.com.bancolombia.binstash.adapter.memory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryStashExpiryAndIndexTest {

    private MemoryStash stash;

    @AfterEach
    void clean() {
        if (stash != null) {
            stash.evictAll().block();
        }
    }

    @Test
    @DisplayName("expired entries are removed from the cache instead of occupying maxSize")
    void expiredEntriesAreRemoved() throws InterruptedException {
        stash = new MemoryStash.Builder()
                .expireAfter(-1)
                .maxSize(1_000)
                .build();
        StepVerifier.create(
                        Flux.range(0, 100)
                                .concatMap(i -> stash.save("k" + i, "v", 1))
                                .then()
                )
                .expectComplete()
                .verify();
        Thread.sleep(1_200);
        assertEquals(0, stash.stringCacheSize(), "expired entries still occupy the cache");
    }

    @Test
    @DisplayName("a per-key TTL longer than expireAfter is honoured")
    void perKeyTtlIsNotCappedByExpireAfter() throws InterruptedException {
        stash = new MemoryStash.Builder()
                .expireAfter(1)
                .maxSize(10)
                .build();
        StepVerifier.create(stash.save("k", "v", 5))
                .expectNext("v")
                .expectComplete()
                .verify();
        Thread.sleep(1_500);
        StepVerifier.create(stash.get("k"))
                .expectNext("v")
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("the set index is cleaned when members are evicted")
    void setIndexIsBoundedByMaxSize() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10)
                .build();
        StepVerifier.create(
                        Flux.range(0, 10_000)
                                .concatMap(i -> stash.setSave("idx-" + i, "k" + i, "v"))
                                .then()
                )
                .expectComplete()
                .verify();
        long cacheSize = stash.stringCacheSize();
        int indexSize = stash.indexSize();
        assertTrue(indexSize <= 10,
                "indexKeyMap holds " + indexSize + " keys for a maxSize=10 cache (cacheSize=" + cacheSize + ")");
    }

    @Test
    @DisplayName("evictAll also clears the set index")
    void evictAllClearsSetIndex() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10)
                .build();
        StepVerifier.create(stash.setSave("idx", "k", "v").then(stash.evictAll()))
                .expectNext(true)
                .expectComplete()
                .verify();
        assertEquals(0, stash.indexSize(), "indexKeyMap after evictAll: not empty");
    }

    @Test
    @DisplayName("setRemove on an unknown index returns false instead of throwing")
    void setRemoveOnUnknownIndex() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10)
                .build();
        StepVerifier.create(stash.setRemove("missing", "k"))
                .expectNext(false)
                .expectComplete()
                .verify();
    }
    @Test
    @DisplayName("overwriting a set member with save keeps it in the set")
    void overwriteWithSaveKeepsSetMembership() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10)
                .build();
        StepVerifier.create(
                        stash.setSave("idx", "k", "v1")
                                .then(stash.save("k", "v2"))
                                .thenMany(Flux.defer(() -> stash.setGetAll("idx")))
                                .collectList()
                )
                .assertNext(values -> assertEquals(List.of("v2"), values))
                .verifyComplete();
    }

    @Test
    @DisplayName("overwriting a key in one set does not drop it from another")
    void overwriteInOneSetKeepsOtherSetMembership() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10)
                .build();
        StepVerifier.create(
                        stash.setSave("a", "k", "v1")
                                .then(stash.setSave("b", "k", "v2"))
                                .thenMany(Flux.defer(() -> stash.setGetAll("a")))
                                .collectList()
                )
                .assertNext(values -> assertEquals(List.of("v2"), values))
                .verifyComplete();
    }
}

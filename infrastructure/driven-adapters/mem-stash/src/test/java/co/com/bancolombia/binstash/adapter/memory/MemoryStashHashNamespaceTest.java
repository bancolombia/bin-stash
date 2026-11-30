package co.com.bancolombia.binstash.adapter.memory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

class MemoryStashHashNamespaceTest {

    private MemoryStash stash;

    @BeforeEach
    void prepare() {
        stash = new MemoryStash.Builder()
                .expireAfter(60)
                .maxSize(10_000)
                .build();
    }

    @AfterEach
    void clean() {
        stash.evictAll().block();
    }

    @Test
    @DisplayName("plain key with # does not leak into a hash of the same prefix")
    void plainKeyWithSeparatorDoesNotLeakIntoHash() {
        StepVerifier.create(
                        stash.save("user#token", "s3cr3t")
                                .then(stash.hGetAll("user"))
                )
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("hDelete only deletes its own hash, not a plain key that shares the old prefix")
    void hDeleteOnlyDeletesItsOwnHash() {
        StepVerifier.create(
                        stash.save("user#x", "plain")
                                .then(stash.hSave("user", "name", "Ada"))
                                .then(stash.hDelete("user"))
                                .then(stash.get("user#x"))
                )
                .expectNext("plain")
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("keySet returns the hash key, not field keys")
    void keySetReturnsHashKeyNotFieldKeys() {
        Map<String, String> fields = new HashMap<>();
        fields.put("name", "Ada");
        fields.put("lastName", "Lovelace");
        StepVerifier.create(stash.hSave("user", fields).then(stash.keySet()))
                .expectNext(Set.of("user"))
                .expectComplete()
                .verify();
    }

    @Test
    @DisplayName("hGetAll is a single lookup and is not blocked by unrelated keys")
    void hGetAllDoesNotScanUnrelatedKeys() {
        Flux<String> populate = Flux.range(0, 5_000)
                .concatMap(i -> stash.save("other-" + i, "v"));
        StepVerifier.create(
                        populate.then(stash.hSave("target", "name", "Ada"))
                                .then(stash.hGetAll("target"))
                )
                .expectNext(Map.of("name", "Ada"))
                .expectComplete()
                .verify(Duration.ofSeconds(1));
    }
}

package co.com.bancolombia.binstash;

import co.com.bancolombia.binstash.adapter.memory.MemoryStash;
import co.com.bancolombia.binstash.model.SyncRule;
import co.com.bancolombia.binstash.model.SyncType;
import co.com.bancolombia.binstash.model.api.MapCache;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression tests for #94 with real MemoryStash tiers: a single map field must never leave a partial local map.
 */
class HybridMapPartialLocalTest {

    private static MapCache memoryMap(int expireAfter) {
        return new SingleTierMapCacheUseCase(new MemoryStash.Builder().expireAfter(expireAfter).build());
    }

    private static MapCache hybrid(MapCache local, MapCache centralized, SyncRule rule) {
        return new DoubleTierMapCacheUseCase(local, centralized, new RuleEvaluatorUseCase(List.of(rule)));
    }

    @Test
    @DisplayName("A field read from the centralized cache does not outlive the other local fields")
    void syncedFieldDoesNotOutliveEarlierLocalFields() throws InterruptedException {
        MapCache local = memoryMap(2);
        MapCache central = memoryMap(-1);
        MapCache hybrid = hybrid(local, central, (key, type) -> true);
        central.saveMap("k", "a", "1").block();
        central.saveMap("k", "b", "2").block();

        assertEquals(Map.of("a", "1", "b", "2"), hybrid.getMap("k").block());
        Thread.sleep(1_500);
        central.saveMap("k", "c", "3").block();
        assertEquals("3", hybrid.getMap("k", "c").block());
        Thread.sleep(800);

        // a and b have expired locally, so the local map is empty and the whole map is reloaded
        assertEquals(Map.of("a", "1", "b", "2", "c", "3"), hybrid.getMap("k").block());
    }

    @Test
    @DisplayName("saveMap(key, field) with upstream sync does not leave a partial local map")
    void saveFieldWithUpstreamSyncDoesNotLeavePartialLocalMap() {
        MapCache local = memoryMap(-1);
        MapCache central = memoryMap(-1);
        MapCache hybrid = hybrid(local, central, (key, type) -> true);
        central.saveMap("k", Map.of("a", "1", "b", "2", "c", "3")).block();

        assertEquals("x", hybrid.saveMap("k", "d", "x").block());

        Map<String, String> expected = Map.of("a", "1", "b", "2", "c", "3", "d", "x");
        assertEquals(expected, central.getMap("k").block());
        assertEquals(expected, hybrid.getMap("k").block());
    }

    @Test
    @DisplayName("saveMap(key, field) without upstream sync still writes the local cache")
    void saveFieldWithoutUpstreamSyncWritesLocal() {
        MapCache local = memoryMap(-1);
        MapCache central = memoryMap(-1);
        MapCache hybrid = hybrid(local, central, (key, type) -> type == SyncType.DOWNSTREAM);

        assertEquals("x", hybrid.saveMap("k", "d", "x").block());

        assertEquals(Map.of("d", "x"), local.getMap("k").block());
        assertEquals(Map.of("d", "x"), hybrid.getMap("k").block());
    }
}

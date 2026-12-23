package co.com.bancolombia.binstash;

import co.com.bancolombia.binstash.model.api.MapCache;
import lombok.SneakyThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class DoubleTierMapCacheUseCaseTest {

    private DoubleTierMapCacheUseCase cache;

    @Mock
    private MapCache localCache;
    @Mock
    private MapCache centralizedCache;
    @Mock
    private RuleEvaluatorUseCase ruleEvaluatorUseCase;

    private Map<String, String> demoMap;

    @BeforeEach
    void before() {
        cache = new DoubleTierMapCacheUseCase(localCache, centralizedCache, ruleEvaluatorUseCase);
        demoMap = new HashMap<>();
        demoMap.put("name", "Peter");
        demoMap.put("lastName", "Parker");
    }

    @Test
    @DisplayName("Create cache")
    void testCreate() {
        assertNotNull(cache);
    }

    @SneakyThrows
    @Test
    @DisplayName("save local map cache, sync upstream")
    void testSave() {

        when(localCache.saveMap(anyString(), any(Map.class), anyInt())).thenReturn(Mono.just(demoMap));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.existsMap(anyString())).thenReturn(Mono.just(false));
        when(centralizedCache.saveMap(anyString(), any(Map.class), anyInt())).thenReturn(Mono.just(demoMap));

        StepVerifier.create(cache.saveMap("pparker", demoMap))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verify();

        verify(localCache).saveMap("pparker", demoMap, -1);
        verify(centralizedCache, timeout(1000)).saveMap("pparker", demoMap, -1);
    }

    @SneakyThrows
    @Test
    @DisplayName("save local map cache, try sync upstream, key exists")
    void testSave2() {

        when(localCache.saveMap(anyString(), any(Map.class), anyInt())).thenReturn(Mono.just(demoMap));

        StepVerifier.create(cache.saveMap("pparker", demoMap))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verify();

        verify(localCache).saveMap("pparker", demoMap, -1);
    }

    @SneakyThrows
    @Test
    @DisplayName("save local map cache, dont sync upstream")
    void testSave3() {

        when(localCache.saveMap(anyString(), any(Map.class), anyInt())).thenReturn(Mono.just(demoMap));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(false);

        StepVerifier.create(cache.saveMap("pparker", demoMap))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(localCache).saveMap("pparker", demoMap, -1);
        verify(centralizedCache, timeout(1000).times(0)).saveMap("pparker", demoMap);
    }


    @SneakyThrows
    @Test
    @DisplayName("save map prop in local cache, sync upstream")
    void testSaveProp() {
        when(localCache.saveMap(anyString(), anyString(), anyString(), anyInt())).thenReturn(Mono.just("NY"));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.existsMap(anyString(), anyString())).thenReturn(Mono.just(false));
        when(centralizedCache.saveMap(anyString(), anyString(), anyString(), anyInt())).thenReturn(Mono.just("NY"));

        StepVerifier.create(cache.saveMap("pparker", "city", "NY"))
                .expectSubscription()
                .expectNext("NY")
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(localCache).saveMap("pparker", "city", "NY", -1);
        verify(centralizedCache, timeout(1000)).saveMap("pparker", "city", "NY", -1);
    }


    @SneakyThrows
    @Test
    @DisplayName("Get map from local cache only")
    void testGet() {

        when(localCache.getMap(anyString())).thenReturn(Mono.just(demoMap));

        StepVerifier.create(cache.getMap("pparker"))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache, times(0)).getMap("pparker");
    }

    @SneakyThrows
    @Test
    @DisplayName("Get keyset")
    void testKeyset() {

        when(localCache.keySet()).thenReturn(Mono.just(demoMap.keySet()));

        StepVerifier.create(cache.keySet())
                .expectSubscription()
                .expectNext(demoMap.keySet())
                .expectComplete()
                .verify();

        verify(centralizedCache, times(0)).keySet();
    }

    @SneakyThrows
    @Test
    @DisplayName("Get keys")
    void testKeys() {

        when(localCache.keys(anyString(), anyInt())).thenReturn(Flux.fromStream(demoMap.keySet().stream()));

        StepVerifier.create(cache.keys("*", 10))
                .expectSubscription()
                .expectNextCount(2)
                .expectComplete()
                .verify();

        verify(centralizedCache, times(0)).keys(anyString(), anyInt());
    }

    @SneakyThrows
    @Test
    @DisplayName("Get map field from local cache only")
    void testGetField() {

        when(localCache.getMap(anyString(), anyString())).thenReturn(Mono.just("NY"));

        StepVerifier.create(cache.getMap("pparker", "city"))
                .expectSubscription()
                .expectNext("NY")
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache, times(0)).getMap("pparker");
    }

    @SneakyThrows
    @Test
    @DisplayName("Miss map field from local cache, sync downstream")
    void testGetField2() {

        when(localCache.getMap(anyString(), anyString())).thenReturn(Mono.empty());
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.getMap(anyString(), anyString())).thenReturn(Mono.just("NY"));
        when(ruleEvaluatorUseCase.evalForDownstreamSync(anyString())).thenReturn(true);
        when(localCache.saveMap(anyString(), anyString(), anyString())).thenReturn(Mono.just("NY"));

        StepVerifier.create(cache.getMap("pparker", "city"))
                .expectSubscription()
                .expectNext("NY")
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache).getMap("pparker", "city");
        verify(localCache).saveMap("pparker", "city", "NY");
    }

    @SneakyThrows
    @Test
    @DisplayName("Miss map field from local cache and miss from centralized")
    void testGetField3() {

        when(localCache.getMap(anyString(), anyString())).thenReturn(Mono.empty());
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.getMap(anyString(), anyString())).thenReturn(Mono.empty());

        StepVerifier.create(cache.getMap("pparker", "city"))
                .expectSubscription()
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache).getMap("pparker", "city");
        verify(localCache, times(0)).saveMap("pparker", "city", "NY");
    }

    @SneakyThrows
    @Test
    @DisplayName("Miss map from local cache, fetch from centralized, sync local")
    void testGet2() {

        when(localCache.getMap(anyString())).thenReturn(Mono.empty());
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(ruleEvaluatorUseCase.evalForDownstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.getMap(anyString())).thenReturn(Mono.just(demoMap));
        when(localCache.saveMap(anyString(), any(Map.class))).thenReturn(Mono.just(demoMap));

        StepVerifier.create(cache.getMap("pparker"))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache).getMap("pparker");
        verify(localCache).saveMap(eq("pparker"), any(Map.class));
    }

    @SneakyThrows
    @Test
    @DisplayName("Miss map from local cache, fetch from centralized, dont sync local")
    void testGet3() {

        when(localCache.getMap(anyString())).thenReturn(Mono.empty());
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(ruleEvaluatorUseCase.evalForDownstreamSync(anyString())).thenReturn(false);
        when(centralizedCache.getMap(anyString())).thenReturn(Mono.just(demoMap));

        StepVerifier.create(cache.getMap("pparker"))
                .expectSubscription()
                .expectNext(demoMap)
                .expectComplete()
                .verifyThenAssertThat()
                .hasNotDiscardedElements()
                .hasNotDroppedElements();

        verify(centralizedCache).getMap("pparker");
        verify(localCache, times(0)).saveMap(eq("pparker"), any(Map.class));
    }

    @Test
    @DisplayName("Check map exists on local cache")
    void testExist() {

        when(localCache.existsMap(anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.existsMap("pparker"))
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        verify(localCache).existsMap("pparker");
    }

    @Test
    @DisplayName("Check field exists on map cache")
    void testFieldExist() {

        when(localCache.existsMap(anyString(), anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.existsMap("pparker", "name"))
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        verify(localCache).existsMap("pparker", "name");
    }

    @Test
    @DisplayName("evict map in cache")
    void testEvict() {

        when(localCache.evictMap(anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.evictMap("pparker"))
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        verify(localCache).evictMap("pparker");
    }

    @Test
    @DisplayName("evict field in map cache")
    void testEvictField() {

        when(localCache.evictMap(anyString(), anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.evictMap("pparker", "name"))
                .expectSubscription()
                .expectNext(true)
                .expectComplete()
                .verify();

        verify(localCache).evictMap("pparker", "name");
    }

    @Test
    @DisplayName("Failed local map save is not synced upstream")
    void testFailedLocalSaveIsNotSyncedUpstream() {
        when(localCache.saveMap(anyString(), any(Map.class), anyInt()))
                .thenReturn(Mono.error(new IllegalStateException("local failure")));
        lenient().when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);

        StepVerifier.create(cache.saveMap("pparker", demoMap))
                .expectError(IllegalStateException.class)
                .verify();

        // the sync rule is evaluated synchronously when the sync is triggered, so this check is deterministic
        verify(ruleEvaluatorUseCase, never()).evalForUpstreamSync(anyString());
        verify(centralizedCache, after(200).never()).existsMap(anyString());
        verify(centralizedCache, never()).saveMap(anyString(), any(Map.class), anyInt());
    }

    @Test
    @DisplayName("Centralized map sync error is logged instead of being dropped")
    void testCentralizedSyncErrorIsLogged() throws InterruptedException {
        when(localCache.saveMap(anyString(), anyString(), anyString(), anyInt())).thenReturn(Mono.just("Peter"));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.existsMap(anyString(), anyString()))
                .thenReturn(Mono.error(new IllegalStateException("SECRET-DETAIL")));

        try (SyncFailureCapture capture = new SyncFailureCapture("map-upsync-err")) {
            StepVerifier.create(cache.saveMap("map-upsync-err", "name", "Peter"))
                    .expectNext("Peter")
                    .verifyComplete();

            assertTrue(capture.awaitLogged());
            String message = capture.warnings().get(0);
            assertTrue(message.contains(IllegalStateException.class.getName()));
            assertFalse(message.contains("SECRET-DETAIL"));
            // the key may contain user data, so it is only logged at FINE
            assertFalse(message.contains("upsync-err"));
            assertTrue(capture.dropped().isEmpty());
        }
    }

    @Test
    @DisplayName("evict map is synced upstream")
    void testEvictIsSyncedUpstream() {
        when(localCache.evictMap(anyString())).thenReturn(Mono.just(true));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.evictMap(anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.evictMap("pparker"))
                .expectNext(true)
                .verifyComplete();

        verify(centralizedCache, timeout(1000)).evictMap("pparker");
    }

    @Test
    @DisplayName("evict field in map is synced upstream")
    void testEvictFieldIsSyncedUpstream() {
        when(localCache.evictMap(anyString(), anyString())).thenReturn(Mono.just(true));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.evictMap(anyString(), anyString())).thenReturn(Mono.just(true));

        StepVerifier.create(cache.evictMap("pparker", "name"))
                .expectNext(true)
                .verifyComplete();

        verify(centralizedCache, timeout(1000)).evictMap("pparker", "name");
    }

    @Test
    @DisplayName("A field save followed by its evict reaches the centralized cache in that order")
    void testSaveFieldThenEvictFieldKeepsOrderUpstream() {
        Sinks.Empty<Void> slowExists = Sinks.empty();
        when(localCache.saveMap(anyString(), anyString(), anyString(), anyInt())).thenReturn(Mono.just("v"));
        when(localCache.evictMap(anyString(), anyString())).thenReturn(Mono.just(true));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.existsMap("order-k", "f")).thenReturn(slowExists.asMono().then(Mono.just(false)));
        when(centralizedCache.saveMap("order-k", "f", "v", -1)).thenReturn(Mono.just("v"));
        when(centralizedCache.evictMap("order-k", "f")).thenReturn(Mono.just(true));

        StepVerifier.create(cache.saveMap("order-k", "f", "v")).expectNext("v").verifyComplete();
        StepVerifier.create(cache.evictMap("order-k", "f")).expectNext(true).verifyComplete();

        // the save sync is still checking the field, so the evict must not reach the centralized cache yet
        verify(centralizedCache, timeout(1000)).existsMap("order-k", "f");
        verify(centralizedCache, after(300).never()).evictMap("order-k", "f");

        slowExists.tryEmitEmpty();
        verify(centralizedCache, timeout(1000)).evictMap("order-k", "f");
        InOrder inOrder = inOrder(centralizedCache);
        inOrder.verify(centralizedCache).existsMap("order-k", "f");
        inOrder.verify(centralizedCache).saveMap("order-k", "f", "v", -1);
        inOrder.verify(centralizedCache).evictMap("order-k", "f");
    }

    @Test
    @DisplayName("A map save followed by the map evict reaches the centralized cache in that order")
    void testSaveMapThenEvictMapKeepsOrderUpstream() {
        Sinks.Empty<Void> slowExists = Sinks.empty();
        when(localCache.saveMap(anyString(), anyMap(), anyInt())).thenReturn(Mono.just(demoMap));
        when(localCache.evictMap(anyString())).thenReturn(Mono.just(true));
        when(ruleEvaluatorUseCase.evalForUpstreamSync(anyString())).thenReturn(true);
        when(centralizedCache.existsMap("order-map")).thenReturn(slowExists.asMono().then(Mono.just(false)));
        when(centralizedCache.saveMap("order-map", demoMap, 60)).thenReturn(Mono.just(demoMap));
        when(centralizedCache.evictMap("order-map")).thenReturn(Mono.just(true));

        StepVerifier.create(cache.saveMap("order-map", demoMap, 60)).expectNext(demoMap).verifyComplete();
        StepVerifier.create(cache.evictMap("order-map")).expectNext(true).verifyComplete();

        verify(centralizedCache, timeout(1000)).existsMap("order-map");
        verify(centralizedCache, after(300).never()).evictMap("order-map");

        slowExists.tryEmitEmpty();
        verify(centralizedCache, timeout(1000)).evictMap("order-map");
        InOrder inOrder = inOrder(centralizedCache);
        inOrder.verify(centralizedCache).saveMap("order-map", demoMap, 60);
        inOrder.verify(centralizedCache).evictMap("order-map");
    }
}

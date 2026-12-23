package co.com.bancolombia.binstash.adapter.valkey;

import glide.api.GlideClient;
import glide.api.models.commands.SetOptions;
import glide.api.models.commands.scan.ScanOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValkeyStashTest {

    private static final String TEST_VALUE = "Hello World";
    private static final String TEST_INDEX_KEY = "setKey";
    private static final int EXPIRE_AFTER = 60;

    @Mock
    private GlideClient glideClient;

    private ValkeyStash stash;
    private Map<String, String> demoMap;

    @BeforeEach
    void setUp() {
        demoMap = new HashMap<>();
        demoMap.put("name", "Peter");
        demoMap.put("lastName", "Parker");
        stash = new ValkeyStash(glideClient, EXPIRE_AFTER);
    }

    private static <T> CompletableFuture<T> future(T value) {
        return CompletableFuture.completedFuture(value);
    }

    @Test
    @DisplayName("Should save element")
    void testPut() {
        when(glideClient.set(eq("key1"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));

        StepVerifier.create(stash.save("key1", TEST_VALUE))
                .expectNext(TEST_VALUE)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should handle save with null key")
    void testPutNullKey() {
        StepVerifier.create(stash.save(null, TEST_VALUE))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
        StepVerifier.create(stash.save("key1", null))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should save then get element")
    void testPutGet() {
        when(glideClient.set(eq("key2"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.get("key2")).thenReturn(future(TEST_VALUE));

        Mono<String> op = stash.save("key2", TEST_VALUE).then(stash.get("key2"));

        StepVerifier.create(op)
                .expectNext(TEST_VALUE)
                .verifyComplete();

        StepVerifier.create(stash.get(null))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should verify key exists")
    void testExists() {
        when(glideClient.set(eq("key2"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.get("key2")).thenReturn(future(TEST_VALUE));

        StepVerifier.create(stash.save("key2", TEST_VALUE).then(stash.exists("key2")))
                .expectNext(true)
                .verifyComplete();

        when(glideClient.get("missing")).thenReturn(future(null));
        StepVerifier.create(stash.exists("missing"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should get keyset by walking every SCAN page instead of using KEYS")
    void testKeySet() {
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"42", new Object[]{"key1", "key2"}}));
        when(glideClient.scan(eq("42"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"0", new Object[]{"key2", "key3"}}));

        StepVerifier.create(stash.keySet())
                .expectNext(Set.of("key1", "key2", "key3"))
                .verifyComplete();

        verify(glideClient, never()).keys(anyString());
    }

    @Test
    @DisplayName("Should get an empty keyset from an empty keyspace")
    void testKeySetEmpty() {
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"0", new Object[]{}}));

        StepVerifier.create(stash.keySet())
                .expectNext(Set.of())
                .verifyComplete();
    }

    @Test
    @DisplayName("Should ask SCAN for a bounded COUNT, also without a limit")
    void testKeysScanCountIsBounded() {
        List<ScanOptions> asked = new ArrayList<>();
        when(glideClient.scan(eq("0"), any(ScanOptions.class))).thenAnswer(invocation -> {
            asked.add(invocation.getArgument(1));
            return future(new Object[]{"0", new Object[]{"key1"}});
        });
        int[] limits = {0, -1, Integer.MIN_VALUE, 1, 5, 999, 1000, 1001, Integer.MAX_VALUE};
        long[] expected = {1000, 1000, 1000, 1, 5, 999, 1000, 1000, 1000};

        for (int i = 0; i < limits.length; i++) {
            asked.clear();
            StepVerifier.create(stash.keys("k*", limits[i]))
                    .expectNext("key1")
                    .verifyComplete();
            assertEquals(expected[i], asked.get(0).getCount(), "limit " + limits[i]);
        }
        StepVerifier.create(stash.keySet())
                .expectNext(Set.of("key1"))
                .verifyComplete();
        assertEquals(1000L, asked.get(0).getCount(), "keySet");
    }

    @Test
    @DisplayName("Should get keys given a pattern")
    void testKeysSearch() {
        Object[] finishedScan = new Object[]{"0", new Object[]{"key1", "key2", "key3"}};
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(finishedScan));

        StepVerifier.create(stash.keys("k*", 2).collectList())
                .expectNext(List.of("key1", "key2"))
                .verifyComplete();

        StepVerifier.create(stash.keys("k*", -1).count())
                .expectNext(3L)
                .verifyComplete();

        StepVerifier.create(stash.keys("k*", -1).count())
                .expectNext(3L)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should cap keys scan at limit exactly")
    void testKeysSearchRespectsLimit() {
        Object[] pageOne = new Object[]{"42", new Object[]{"key1", "key2", "key3"}};
        Object[] pageTwo = new Object[]{"0", new Object[]{"key4", "key5"}};
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(pageOne));
        when(glideClient.scan(eq("42"), any(ScanOptions.class)))
                .thenReturn(future(pageTwo));

        StepVerifier.create(stash.keys("k*", 4).collectList())
                .expectNext(List.of("key1", "key2", "key3", "key4"))
                .verifyComplete();
    }

    @Test
    @DisplayName("Should stop scanning once limit keys were emitted")
    void testKeysStopsScanningAtLimit() {
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"42", new Object[]{"key1", "key2", "key3"}}));

        StepVerifier.create(stash.keys("k*", 3).collectList())
                .expectNext(List.of("key1", "key2", "key3"))
                .verifyComplete();

        verify(glideClient, never()).scan(eq("42"), any(ScanOptions.class));
    }

    @Test
    @DisplayName("Should keep scanning across pages until limit keys were emitted, and not further")
    void testKeysLimitSpansPages() {
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"7", new Object[]{"a", "b"}}));
        when(glideClient.scan(eq("7"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"9", new Object[]{}}));
        when(glideClient.scan(eq("9"), any(ScanOptions.class)))
                .thenReturn(future(new Object[]{"11", new Object[]{"c", "d"}}));

        StepVerifier.create(stash.keys("*", 3).collectList())
                .expectNext(List.of("a", "b", "c"))
                .verifyComplete();

        verify(glideClient, never()).scan(eq("11"), any(ScanOptions.class));
    }

    @Test
    @DisplayName("Should not send the next SCAN once limit keys arrived, when pages complete on another thread")
    void testKeysLimitWithAsyncPages() throws InterruptedException {
        Executor later = CompletableFuture.delayedExecutor(20, TimeUnit.MILLISECONDS);
        when(glideClient.scan(eq("0"), any(ScanOptions.class))).thenAnswer(invocation ->
                CompletableFuture.supplyAsync(() -> new Object[]{"7", new Object[]{"a", "b"}}, later));
        when(glideClient.scan(eq("7"), any(ScanOptions.class))).thenAnswer(invocation ->
                CompletableFuture.supplyAsync(() -> new Object[]{"9", new Object[]{"c", "d"}}, later));

        for (int limit : new int[]{2, 3, 4}) {
            StepVerifier.create(stash.keys("*", limit).count())
                    .expectNext((long) limit)
                    .verifyComplete();
        }
        Thread.sleep(200);

        verify(glideClient, times(3)).scan(eq("0"), any(ScanOptions.class));
        // only the limits 3 and 4 need the second page
        verify(glideClient, times(2)).scan(eq("7"), any(ScanOptions.class));
        verify(glideClient, never()).scan(eq("9"), any(ScanOptions.class));
    }

    @Test
    @DisplayName("Should not scan the whole keyspace for a subscriber that requests one key")
    void testKeysReadsOnePageAhead() {
        List<String> asked = new ArrayList<>();
        when(glideClient.scan(any(String.class), any(ScanOptions.class))).thenAnswer(invocation -> {
            int cursor = Integer.parseInt(invocation.getArgument(0));
            asked.add(String.valueOf(cursor));
            String next = cursor == 4 ? "0" : String.valueOf(cursor + 1);
            return future(new Object[]{next, new Object[]{"key" + cursor + "a", "key" + cursor + "b"}});
        });

        for (Flux<String> keys : List.of(stash.keys("*", 0), stash.keys("*", 100))) {
            asked.clear();
            StepVerifier.create(keys, 1)
                    .expectNext("key0a")
                    .thenCancel()
                    .verify();
            assertTrue(asked.size() <= 2, asked.toString());
        }
    }

    @Test
    @DisplayName("Should walk many SCAN pages without overflowing the stack")
    @Timeout(30)
    void testKeysManyPages() {
        int count = 20_000;
        when(glideClient.scan(any(String.class), any(ScanOptions.class))).thenAnswer(invocation -> {
            int cursor = Integer.parseInt(invocation.getArgument(0));
            String next = cursor == count - 1 ? "0" : String.valueOf(cursor + 1);
            return future(new Object[]{next, new Object[]{"key" + cursor}});
        });

        StepVerifier.create(stash.keys("k*", 0).count())
                .expectNext((long) count)
                .verifyComplete();
        StepVerifier.create(stash.keySet().map(Set::size))
                .expectNext(count)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should treat a null or blank pattern as * when scanning keys")
    void testKeysSearchWithBlankPattern() {
        List<ScanOptions> asked = new ArrayList<>();
        when(glideClient.scan(eq("0"), any(ScanOptions.class))).thenAnswer(invocation -> {
            asked.add(invocation.getArgument(1));
            return future(new Object[]{"0", new Object[]{"key1", "key2"}});
        });

        for (String pattern : new String[]{null, "", "  ", "\t"}) {
            asked.clear();
            StepVerifier.create(stash.keys(pattern, 0).collectList())
                    .expectNext(List.of("key1", "key2"))
                    .verifyComplete();
            assertEquals("*", asked.get(0).getMatchPattern().getString(), "pattern " + pattern);
            StepVerifier.create(stash.keys(pattern, 1).collectList())
                    .expectNext(List.of("key1"))
                    .verifyComplete();
        }
    }

    @Test
    @DisplayName("Should send a pattern with spaces around it as written")
    void testKeysSearchWithPaddedPattern() {
        List<ScanOptions> asked = new ArrayList<>();
        when(glideClient.scan(eq("0"), any(ScanOptions.class))).thenAnswer(invocation -> {
            asked.add(invocation.getArgument(1));
            return future(new Object[]{"0", new Object[]{}});
        });

        StepVerifier.create(stash.keys(" k* ", 0))
                .verifyComplete();

        assertEquals(" k* ", asked.get(0).getMatchPattern().getString());
    }

    @Test
    @DisplayName("Should save, evict, then try to get element")
    void testPutEvictGet() {
        when(glideClient.set(eq("key4"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.del(new String[]{"key4"})).thenReturn(future(1L));
        when(glideClient.get("key4")).thenReturn(future(null));

        StepVerifier.create(
                        stash.save("key4", TEST_VALUE)
                                .then(stash.evict("key4"))
                                .then(stash.get("key4")))
                .verifyComplete();

        StepVerifier.create(stash.evict(null))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should save keys, then evict all")
    void testPutEvictAll() {
        when(glideClient.set(eq("key5"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.set(eq("key5b"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.flushdb()).thenReturn(future("OK"));
        when(glideClient.get("key5")).thenReturn(future(null));

        StepVerifier.create(
                        stash.save("key5", TEST_VALUE)
                                .then(stash.save("key5b", TEST_VALUE))
                                .then(stash.evictAll())
                                .then(stash.get("key5")))
                .verifyComplete();
    }

    @Test
    @DisplayName("Should save map")
    void testPutMap() {
        when(glideClient.hset("keyMap", demoMap)).thenReturn(future(2L));
        when(glideClient.expire(eq("keyMap"), eq((long) EXPIRE_AFTER))).thenReturn(future(true));

        StepVerifier.create(stash.hSave("keyMap", demoMap))
                .expectNext(demoMap)
                .verifyComplete();

        verify(glideClient).expire(eq("keyMap"), eq((long) EXPIRE_AFTER));

        StepVerifier.create(stash.hSave("keyMap", null))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should save field in map")
    void testPutFieldMap() {
        when(glideClient.hset(eq("keyMap"), any(Map.class))).thenReturn(future(1L));
        when(glideClient.expire(eq("keyMap"), eq((long) EXPIRE_AFTER))).thenReturn(future(true));

        StepVerifier.create(stash.hSave("keyMap", "location", "NJ"))
                .expectNext("NJ")
                .verifyComplete();

        verify(glideClient).expire(eq("keyMap"), eq((long) EXPIRE_AFTER));
    }

    @Test
    @DisplayName("Should use 300s TTL on hSave when expireAfter is zero")
    void testHSaveFallsBackTo300WhenExpireAfterIsZero() {
        ValkeyStash stashWithDefaultTtl = new ValkeyStash(glideClient, 0);
        when(glideClient.hset("keyMap", demoMap)).thenReturn(future(2L));
        when(glideClient.expire(eq("keyMap"), eq(300L))).thenReturn(future(true));

        StepVerifier.create(stashWithDefaultTtl.hSave("keyMap", demoMap))
                .expectNext(demoMap)
                .verifyComplete();

        verify(glideClient).expire(eq("keyMap"), eq(300L));
    }

    @Test
    @DisplayName("Should get field from map")
    void testGetFieldMap() {
        when(glideClient.hget("keyMap", "name")).thenReturn(future("Peter"));

        StepVerifier.create(stash.hGet("keyMap", "name"))
                .expectNext("Peter")
                .verifyComplete();

        StepVerifier.create(stash.hGet(null, "name"))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should get map")
    void testGetMap() {
        when(glideClient.hgetall("keyMap")).thenReturn(future(demoMap));

        StepVerifier.create(stash.hGetAll("keyMap"))
                .expectNext(demoMap)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should delete entire hash")
    void testDeleteMap() {
        when(glideClient.hgetall("keyMap")).thenReturn(future(demoMap));
        when(glideClient.hdel(eq("keyMap"), any(String[].class))).thenReturn(future(2L));

        StepVerifier.create(stash.hDelete("keyMap"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should return false when deleting empty hash")
    void testDeleteEmptyMap() {
        when(glideClient.hgetall("keyMap")).thenReturn(future(Map.of()));

        StepVerifier.create(stash.hDelete("keyMap"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should delete field from map")
    void testDeleteFieldMap() {
        when(glideClient.hdel("keyMap", new String[]{"name"})).thenReturn(future(1L));

        StepVerifier.create(stash.hDelete("keyMap", "name"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should save element in set and retrieve it")
    void testSetSaveAndSetGetAll() {
        when(glideClient.set(eq("key1"), eq(TEST_VALUE), any(SetOptions.class)))
                .thenReturn(future("OK"));
        when(glideClient.sadd(TEST_INDEX_KEY, new String[]{"key1"})).thenReturn(future(1L));
        when(glideClient.smembers(TEST_INDEX_KEY)).thenReturn(future(Set.of("key1")));
        when(glideClient.get("key1")).thenReturn(future(TEST_VALUE));

        StepVerifier.create(stash.setSave(TEST_INDEX_KEY, "key1", TEST_VALUE))
                .expectNext(TEST_VALUE)
                .verifyComplete();

        StepVerifier.create(stash.setGetAll(TEST_INDEX_KEY))
                .expectNext(TEST_VALUE)
                .verifyComplete();

        verify(glideClient, never()).srem(TEST_INDEX_KEY, new String[]{"key1"});

        StepVerifier.create(stash.setGetAll(TEST_INDEX_KEY))
                .expectNext(TEST_VALUE)
                .verifyComplete();

        verify(glideClient, never()).srem(TEST_INDEX_KEY, new String[]{"key1"});
    }

    @Test
    @DisplayName("Should handle setSave with null arguments")
    void testSetSaveNullArgs() {
        StepVerifier.create(stash.setSave(null, "key1", TEST_VALUE))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
        StepVerifier.create(stash.setSave(TEST_INDEX_KEY, null, TEST_VALUE))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
        StepVerifier.create(stash.setSave(TEST_INDEX_KEY, "key1", null))
                .expectErrorMessage("Caching key cannot be null")
                .verify();
    }

    @Test
    @DisplayName("Should remove element from set")
    void testSetRemove() {
        when(glideClient.srem(TEST_INDEX_KEY, new String[]{"key1"})).thenReturn(future(1L));
        when(glideClient.del(new String[]{"key1"})).thenReturn(future(1L));

        StepVerifier.create(stash.setRemove(TEST_INDEX_KEY, "key1"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should return false when removing non-existent key from set")
    void testSetRemoveNonExistentKey() {
        when(glideClient.srem(TEST_INDEX_KEY, new String[]{"missing"})).thenReturn(future(0L));

        StepVerifier.create(stash.setRemove(TEST_INDEX_KEY, "missing"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should return live members when SREM fails for expired index entries")
    void testSetGetAllContinuesWhenSremFails() {
        when(glideClient.smembers(TEST_INDEX_KEY)).thenReturn(future(Set.of("key-live", "key-expired")));
        when(glideClient.get("key-live")).thenReturn(future(TEST_VALUE));
        when(glideClient.get("key-expired")).thenReturn(future(null));
        when(glideClient.srem(eq(TEST_INDEX_KEY), any(String[].class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("SREM timeout")));

        StepVerifier.create(stash.setGetAll(TEST_INDEX_KEY))
                .expectNext(TEST_VALUE)
                .verifyComplete();
    }

    @Test
    @DisplayName("Should remove set reference if item does not exist")
    void testSetGetAllRemovesMissingItem() {
        when(glideClient.smembers(TEST_INDEX_KEY)).thenReturn(future(Set.of("key1")));
        when(glideClient.get("key1")).thenReturn(future(null));
        when(glideClient.srem(TEST_INDEX_KEY, new String[]{"key1"})).thenReturn(future(1L));

        StepVerifier.create(stash.setGetAll(TEST_INDEX_KEY))
                .verifyComplete();

        verify(glideClient).srem(TEST_INDEX_KEY, new String[]{"key1"});
    }

    @Test
    @DisplayName("Should propagate scan errors from client")
    void testKeysSearchPropagatesError() {
        when(glideClient.scan(eq("0"), any(ScanOptions.class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Scan error")));

        Flux<String> keys = stash.keys("k*", 5);

        StepVerifier.create(keys)
                .expectErrorMessage("Scan error")
                .verify();
    }

    @Test
    @DisplayName("Should return empty flux when index has no members")
    void testSetGetAllEmptyIndex() {
        when(glideClient.smembers(TEST_INDEX_KEY)).thenReturn(future(Set.of()));

        StepVerifier.create(stash.setGetAll(TEST_INDEX_KEY))
                .verifyComplete();
    }

    @Test
    @DisplayName("Should close glide client when stash is closed")
    void testClose() throws ExecutionException {
        stash.close();
        verify(glideClient).close();
    }

    @Test
    @DisplayName("Should not run Valkey command until the Mono is subscribed")
    void testEvictAllIsLazyUntilSubscribe() {
        stash.evictAll();
        verify(glideClient, never()).flushdb();

        when(glideClient.flushdb()).thenReturn(future("OK"));
        StepVerifier.create(stash.evictAll())
                .expectNext(true)
                .verifyComplete();
        verify(glideClient).flushdb();
    }
}
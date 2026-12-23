package co.com.bancolombia.binstash.adapter.redis;

import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.protocol.CommandArgs;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisStashKeyListingTest {

    private static final long SCAN_COUNT = 1000;

    @Mock
    private RedisReactiveCommands<String, String> redisReactiveCommands;

    private final Map<String, KeyScanCursor<String>> pagesByCursor = new HashMap<>();
    private final List<String> askedCursors = new ArrayList<>();
    private final List<String> askedArgs = new ArrayList<>();

    private RedisStash stash() {
        when(redisReactiveCommands.scan(any(ScanCursor.class), any(ScanArgs.class))).thenAnswer(invocation -> {
            ScanCursor cursor = invocation.getArgument(0);
            askedCursors.add(cursor.getCursor());
            askedArgs.add(commandString(invocation.getArgument(1)));
            return Mono.just(pagesByCursor.get(cursor.getCursor()));
        });
        return new RedisStash(redisReactiveCommands, 1);
    }

    @SafeVarargs
    private void pages(KeyScanCursor<String>... pages) {
        String cursor = "0";
        for (KeyScanCursor<String> page : pages) {
            pagesByCursor.put(cursor, page);
            cursor = page.getCursor();
        }
    }

    private static KeyScanCursor<String> page(String nextCursor, String... keys) {
        KeyScanCursor<String> page = new KeyScanCursor<>();
        page.setCursor(nextCursor);
        page.setFinished("0".equals(nextCursor));
        page.getKeys().addAll(List.of(keys));
        return page;
    }

    // CommandArgs prints the MATCH pattern as Base64 because it is sent as bytes, so it is decoded back here.
    private static String commandString(ScanArgs scanArgs) {
        CommandArgs<String, String> args = new CommandArgs<>(StringCodec.UTF8);
        scanArgs.build(args);
        String[] tokens = args.toCommandString().split(" ");
        for (int i = 1; i < tokens.length; i++) {
            if ("MATCH".equals(tokens[i - 1])) {
                tokens[i] = new String(Base64.getDecoder().decode(tokens[i]), StandardCharsets.UTF_8);
            }
        }
        return String.join(" ", tokens);
    }

    @Test
    @DisplayName("keySet walks every SCAN page instead of using KEYS")
    void keySetUsesScan() {
        pages(page("7", "a", "b"), page("0", "c", "d"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keySet())
                .expectNext(Set.of("a", "b", "c", "d"))
                .verifyComplete();

        verify(redisReactiveCommands, never()).keys(anyString());
        assertEquals(List.of("0", "7"), askedCursors);
        assertEquals("MATCH * COUNT " + SCAN_COUNT, askedArgs.get(0));
    }

    @Test
    @DisplayName("keySet drops the duplicates SCAN may return")
    void keySetDropsDuplicates() {
        pages(page("7", "a", "b"), page("0", "b", "a"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keySet())
                .expectNext(Set.of("a", "b"))
                .verifyComplete();
    }

    @Test
    @DisplayName("keySet on an empty keyspace returns an empty set")
    void keySetEmpty() {
        pages(page("0"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keySet())
                .expectNext(Set.of())
                .verifyComplete();
    }

    @Test
    @DisplayName("keys without a limit asks for a bounded COUNT and returns every page")
    void unlimitedKeysReturnsAllPagesWithBoundedCount() {
        pages(page("7", "a", "b"), page("9", "c"), page("0", "d"));
        RedisStash stash = stash();

        for (int limit : new int[]{0, -1, Integer.MIN_VALUE}) {
            askedArgs.clear();
            StepVerifier.create(stash.keys("*", limit).collectList())
                    .expectNext(List.of("a", "b", "c", "d"))
                    .verifyComplete();
            assertEquals(List.of("MATCH * COUNT " + SCAN_COUNT), askedArgs.subList(0, 1), "limit " + limit);
            assertEquals(3, askedArgs.size(), "limit " + limit);
        }
    }

    @Test
    @DisplayName("keys asks for COUNT = limit up to the SCAN page size, and never more")
    void countIsCappedAtScanPageSize() {
        pages(page("0", "a"));
        RedisStash stash = stash();
        int[] limits = {1, 5, (int) SCAN_COUNT - 1, (int) SCAN_COUNT, (int) SCAN_COUNT + 1, Integer.MAX_VALUE};
        long[] expected = {1, 5, SCAN_COUNT - 1, SCAN_COUNT, SCAN_COUNT, SCAN_COUNT};

        for (int i = 0; i < limits.length; i++) {
            askedArgs.clear();
            StepVerifier.create(stash.keys("k*", limits[i]))
                    .expectNext("a")
                    .verifyComplete();
            assertEquals("MATCH k* COUNT " + expected[i], askedArgs.get(0), "limit " + limits[i]);
        }
    }

    @Test
    @DisplayName("keys returns at most limit keys even if one SCAN page has more")
    void limitIsEnforcedOnOutput() {
        pages(page("0", IntStream.range(0, 10).mapToObj(i -> "k" + i).toArray(String[]::new)));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("k*", 3).collectList())
                .expectNext(List.of("k0", "k1", "k2"))
                .verifyComplete();
    }

    @Test
    @DisplayName("keys stops scanning once limit keys were emitted")
    void stopsScanningAtLimit() {
        pages(page("7", "a", "b", "c"), page("0", "d"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("*", 3).collectList())
                .expectNext(List.of("a", "b", "c"))
                .verifyComplete();

        assertEquals(List.of("0"), askedCursors);
    }

    @Test
    @DisplayName("keys keeps scanning across pages until limit keys were emitted")
    void limitSpansPages() {
        pages(page("7", "a", "b"), page("9"), page("11", "c", "d"), page("0", "e"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("*", 3).collectList())
                .expectNext(List.of("a", "b", "c"))
                .verifyComplete();

        assertEquals(List.of("0", "7", "9"), askedCursors);
    }

    @Test
    @DisplayName("A subscriber that requests one key doesn't scan the whole keyspace")
    void readsOnePageAhead() {
        pages(page("1", "a", "b"), page("2", "c", "d"), page("3", "e"), page("4", "f"), page("0", "g"));
        RedisStash stash = stash();

        for (Flux<String> keys : List.of(stash.keys("*", 0), stash.keys("*", 100))) {
            askedCursors.clear();
            StepVerifier.create(keys, 1)
                    .expectNext("a")
                    .thenCancel()
                    .verify();
            assertTrue(askedCursors.size() <= 2, askedCursors.toString());
        }
    }

    @Test
    @DisplayName("keys with a limit above the keyspace returns every key")
    void limitAboveKeyspace() {
        pages(page("7", "a"), page("0", "b"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("*", 50).collectList())
                .expectNext(List.of("a", "b"))
                .verifyComplete();
    }

    @Test
    @DisplayName("Each subscription to the same keys Flux starts a new scan")
    void fluxIsRepeatable() {
        pages(page("7", "a", "b"), page("0", "c", "d"));
        RedisStash stash = stash();

        for (int limit : new int[]{0, 3}) {
            Flux<String> keys = stash.keys("*", limit);
            List<String> expected = limit > 0 ? List.of("a", "b", "c") : List.of("a", "b", "c", "d");
            StepVerifier.create(keys.collectList()).expectNext(expected).verifyComplete();
            StepVerifier.create(keys.collectList()).expectNext(expected).verifyComplete();
        }
        verify(redisReactiveCommands, times(8)).scan(any(ScanCursor.class), any(ScanArgs.class));
    }

    @Test
    @DisplayName("keys handles many SCAN pages without overflowing the stack")
    @Timeout(30)
    void manyPages() {
        int count = 20_000;
        for (int i = 0; i < count; i++) {
            pagesByCursor.put(String.valueOf(i == 0 ? 0 : i), page(i == count - 1 ? "0" : String.valueOf(i + 1),
                    "k" + i));
        }
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("*", 0).count())
                .expectNext((long) count)
                .verifyComplete();
    }

    @Test
    @DisplayName("keys treats a null or blank pattern as * and scans every key")
    void blankPatternMatchesEveryKey() {
        pages(page("7", "a"), page("0", "b"));
        RedisStash stash = stash();

        for (String pattern : new String[]{null, "", "  ", "\t"}) {
            askedArgs.clear();
            StepVerifier.create(stash.keys(pattern, 0).collectList())
                    .expectNext(List.of("a", "b"))
                    .verifyComplete();
            assertEquals("MATCH * COUNT " + SCAN_COUNT, askedArgs.get(0), "pattern " + pattern);
            StepVerifier.create(stash.keys(pattern, 1).collectList())
                    .expectNext(List.of("a"))
                    .verifyComplete();
        }
    }

    @Test
    @DisplayName("keys sends a pattern with spaces around it as written")
    void paddedPatternIsNotBlank() {
        pages(page("0"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys(" k* ", 0))
                .verifyComplete();

        assertEquals("MATCH  k*  COUNT " + SCAN_COUNT, askedArgs.get(0));
    }

    @Test
    @DisplayName("A SCAN error reaches the subscriber of keys and keySet")
    void scanErrorPropagates() {
        when(redisReactiveCommands.scan(any(ScanCursor.class), any(ScanArgs.class)))
                .thenReturn(Mono.error(new IllegalStateException("scan failed")));
        RedisStash stash = new RedisStash(redisReactiveCommands, 1);

        StepVerifier.create(stash.keys("*", 0))
                .expectErrorMessage("scan failed")
                .verify();
        StepVerifier.create(stash.keySet())
                .expectErrorMessage("scan failed")
                .verify();
    }

    @Test
    @DisplayName("keys passes the pattern to SCAN as MATCH")
    void patternIsSentAsMatch() {
        pages(page("0", "user:1"));
        RedisStash stash = stash();

        StepVerifier.create(stash.keys("user:*", 0))
                .expectNext("user:1")
                .verifyComplete();

        assertTrue(askedArgs.get(0).startsWith("MATCH user:* "), askedArgs.get(0));
    }
}

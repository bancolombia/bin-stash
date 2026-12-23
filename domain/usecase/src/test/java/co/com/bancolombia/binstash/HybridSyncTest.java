package co.com.bancolombia.binstash;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HybridSyncTest {

    private RuleEvaluatorUseCase rules;

    @BeforeEach
    void before() {
        rules = mock(RuleEvaluatorUseCase.class);
        when(rules.evalForUpstreamSync(anyString())).thenReturn(true);
    }

    @AfterEach
    void queuesAreDrained() throws InterruptedException {
        assertTrue(awaitDrained(), "an upstream queue was left behind");
    }

    @Test
    @DisplayName("Upstream operations of one key run one at a time, in call order")
    @Timeout(30)
    void runsOperationsOfOneKeyInCallOrder() throws InterruptedException {
        int count = 200;
        List<Integer> order = new CopyOnWriteArrayList<>();
        AtomicInteger active = new AtomicInteger();
        AtomicInteger maxActive = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(count);

        for (int i = 0; i < count; i++) {
            int id = i;
            // later operations are often faster, so without ordering they would finish first
            Duration delay = Duration.ofMillis((count - id) % 3L);
            HybridSync.upstream(rules, "order-key", () -> Mono.fromRunnable(() ->
                            maxActive.accumulateAndGet(active.incrementAndGet(), Math::max))
                    .then(Mono.delay(delay))
                    .then(Mono.fromRunnable(() -> {
                        order.add(id);
                        active.decrementAndGet();
                        done.countDown();
                    })));
        }

        assertTrue(done.await(20, TimeUnit.SECONDS));
        assertEquals(IntStream.range(0, count).boxed().toList(), order);
        assertEquals(1, maxActive.get());
    }

    @Test
    @DisplayName("The next upstream operation of a key waits until the running one completes")
    void nextOperationWaitsForTheRunningOne() throws InterruptedException {
        Sinks.Empty<Void> gate = Sinks.empty();
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch secondRan = new CountDownLatch(1);

        HybridSync.upstream(rules, "wait-key", () -> {
            firstStarted.countDown();
            return gate.asMono();
        });
        HybridSync.upstream(rules, "wait-key", () -> Mono.fromRunnable(secondRan::countDown));

        assertTrue(firstStarted.await(2, TimeUnit.SECONDS));
        assertFalse(secondRan.await(300, TimeUnit.MILLISECONDS));
        assertEquals(1, HybridSync.pendingUpstreamKeys());

        gate.tryEmitEmpty();
        assertTrue(secondRan.await(2, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("A running upstream operation does not block other keys")
    void otherKeysAreNotBlocked() throws InterruptedException {
        Sinks.Empty<Void> gate = Sinks.empty();
        CountDownLatch blockedStarted = new CountDownLatch(1);
        CountDownLatch otherRan = new CountDownLatch(1);

        HybridSync.upstream(rules, "blocked-key", () -> {
            blockedStarted.countDown();
            return gate.asMono();
        });
        assertTrue(blockedStarted.await(2, TimeUnit.SECONDS));

        HybridSync.upstream(rules, "other-key", () -> Mono.fromRunnable(otherRan::countDown));

        assertTrue(otherRan.await(2, TimeUnit.SECONDS));
        gate.tryEmitEmpty();
    }

    @Test
    @DisplayName("A failed upstream operation is logged and the next one of the key still runs")
    void failedOperationDoesNotBlockTheKey() throws InterruptedException {
        assertNextRunsAfter("failed-key", () -> Mono.error(new IllegalStateException("SECRET-DETAIL")), true);
    }

    @Test
    @DisplayName("A supplier that throws is logged and the next operation of the key still runs")
    void throwingSupplierDoesNotBlockTheKey() throws InterruptedException {
        assertNextRunsAfter("throwing-key", () -> {
            throw new IllegalStateException("SECRET-DETAIL");
        }, true);
    }

    @Test
    @DisplayName("A supplier that returns null is logged and the next operation of the key still runs")
    void nullMonoDoesNotBlockTheKey() throws InterruptedException {
        assertNextRunsAfter("null-key", () -> null, true);
    }

    @Test
    @DisplayName("An empty upstream operation does not block the key")
    void emptyOperationDoesNotBlockTheKey() throws InterruptedException {
        assertNextRunsAfter("empty-key", Mono::empty, false);
    }

    @Test
    @DisplayName("No upstream operation is queued or run when the rule says no")
    void ruleFalseQueuesNothing() throws InterruptedException {
        when(rules.evalForUpstreamSync("skipped-key")).thenReturn(false);
        AtomicInteger calls = new AtomicInteger();

        HybridSync.upstream(rules, "skipped-key", () -> Mono.fromRunnable(calls::incrementAndGet));

        assertEquals(0, HybridSync.pendingUpstreamKeys());
        Thread.sleep(200);
        assertEquals(0, calls.get());
    }

    @Test
    @DisplayName("A rule that throws is logged and queues nothing")
    void ruleErrorQueuesNothing() throws InterruptedException {
        when(rules.evalForUpstreamSync("rule-err-key")).thenThrow(new IllegalStateException("SECRET-DETAIL"));
        AtomicInteger calls = new AtomicInteger();

        try (SyncFailureCapture capture = new SyncFailureCapture("rule-err-key")) {
            HybridSync.upstream(rules, "rule-err-key", () -> Mono.fromRunnable(calls::incrementAndGet));

            assertTrue(capture.awaitLogged());
            assertFalse(capture.warnings().get(0).contains("SECRET-DETAIL"));
            assertTrue(capture.dropped().isEmpty());
        }
        assertEquals(0, HybridSync.pendingUpstreamKeys());
        assertEquals(0, calls.get());
    }

    @Test
    @DisplayName("A key leaves the queue map when its last operation ends, and a later call runs right away")
    void keyIsRemovedWhenDrainedAndCanBeReused() throws InterruptedException {
        CountDownLatch first = new CountDownLatch(1);
        HybridSync.upstream(rules, "reuse-key", () -> Mono.fromRunnable(first::countDown));
        assertTrue(first.await(2, TimeUnit.SECONDS));
        assertTrue(awaitDrained());

        CountDownLatch second = new CountDownLatch(1);
        HybridSync.upstream(rules, "reuse-key", () -> Mono.fromRunnable(second::countDown));
        assertTrue(second.await(2, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("A long queue of synchronous operations runs without overflowing the stack")
    @Timeout(60)
    void longQueueOfSynchronousOperations() throws InterruptedException {
        int count = 10_000;
        Sinks.Empty<Void> gate = Sinks.empty();
        CountDownLatch firstStarted = new CountDownLatch(1);
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(count);

        HybridSync.upstream(rules, "long-key", () -> {
            firstStarted.countDown();
            return gate.asMono();
        });
        assertTrue(firstStarted.await(2, TimeUnit.SECONDS));
        for (int i = 0; i < count; i++) {
            HybridSync.upstream(rules, "long-key", () -> Mono.fromRunnable(() -> {
                runs.incrementAndGet();
                done.countDown();
            }));
        }

        gate.tryEmitEmpty();
        assertTrue(done.await(45, TimeUnit.SECONDS));
        assertEquals(count, runs.get());
    }

    @Test
    @DisplayName("Concurrent callers of one key never run its operations at the same time and none is lost")
    @Timeout(60)
    void concurrentCallersOfOneKey() throws InterruptedException {
        int threads = 8;
        int perThread = 250;
        AtomicInteger active = new AtomicInteger();
        AtomicInteger maxActive = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(threads * perThread);
        CountDownLatch start = new CountDownLatch(1);
        Supplier<Mono<?>> operation = () -> Mono.fromRunnable(() ->
                        maxActive.accumulateAndGet(active.incrementAndGet(), Math::max))
                .then(Mono.delay(Duration.ofNanos(1)))
                .then(Mono.fromRunnable(() -> {
                    active.decrementAndGet();
                    done.countDown();
                }));

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Runnable> callers = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                callers.add(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    for (int i = 0; i < perThread; i++) {
                        HybridSync.upstream(rules, "concurrent-key", operation);
                    }
                });
            }
            callers.forEach(pool::execute);
            start.countDown();
            assertTrue(done.await(45, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, maxActive.get());
    }

    private void assertNextRunsAfter(String key, Supplier<Mono<?>> first, boolean logged)
            throws InterruptedException {
        CountDownLatch nextRan = new CountDownLatch(1);
        try (SyncFailureCapture capture = new SyncFailureCapture(key)) {
            HybridSync.upstream(rules, key, first);
            HybridSync.upstream(rules, key, () -> Mono.fromRunnable(nextRan::countDown));

            assertTrue(nextRan.await(2, TimeUnit.SECONDS));
            if (logged) {
                assertTrue(capture.awaitLogged());
                assertFalse(capture.warnings().get(0).contains("SECRET-DETAIL"));
            } else {
                assertTrue(capture.warnings().isEmpty());
            }
            assertTrue(capture.dropped().isEmpty());
        }
    }

    private static boolean awaitDrained() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (HybridSync.pendingUpstreamKeys() != 0) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            Thread.sleep(10);
        }
        return true;
    }
}

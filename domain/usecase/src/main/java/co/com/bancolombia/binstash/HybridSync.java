package co.com.bancolombia.binstash;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.java.Log;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Background sync between the local and centralized tiers of the hybrid cache.
 * Failures are logged instead of being dropped; neither the key nor the exception message is logged at WARNING,
 * because both may contain user data.
 */
@Log
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HybridSync {

    private static final Scheduler ELASTIC_SCHEDULER = Schedulers.boundedElastic();

    /**
     * Upstream operations waiting for the running one of the same key. A key is present while one of its operations
     * runs, and it is removed when its queue is drained. The queues are only read and changed inside
     * {@code compute} and {@code computeIfPresent}, which run atomically for each key.
     */
    private static final Map<String, Queue<Supplier<Mono<?>>>> PENDING_UPSTREAM = new ConcurrentHashMap<>();

    /**
     * Runs the centralized operation in the background if the upstream rule allows it. Call it only after the local
     * operation completed without error.
     * <p>
     * The operations of one key run one at a time, in the order of the calls, so a write followed by an eviction
     * reaches the centralized cache in that order. The next operation starts when the previous one completes,
     * fails or is empty. Operations of different keys still run in parallel. The order only holds within one
     * application instance. An operation that never completes holds back the later operations of its key, so the
     * centralized client should have a command timeout.
     */
    static void upstream(RuleEvaluatorUseCase ruleEvaluatorUseCase, String key,
                         Supplier<Mono<?>> centralizedOperation) {
        Mono.fromCallable(() -> ruleEvaluatorUseCase.evalForUpstreamSync(key))
                .filter(shouldSync -> shouldSync)
                .subscribe(shouldSync -> enqueueUpstream(key, centralizedOperation),
                        error -> logFailure("upstream", key, error));
    }

    private static void enqueueUpstream(String key, Supplier<Mono<?>> centralizedOperation) {
        AtomicBoolean idle = new AtomicBoolean();
        PENDING_UPSTREAM.compute(key, (k, queue) -> {
            if (queue == null) {
                idle.set(true);
                return new ArrayDeque<>();
            }
            queue.add(centralizedOperation);
            return queue;
        });
        if (idle.get()) {
            runUpstream(key, centralizedOperation);
        }
    }

    private static void runUpstream(String key, Supplier<Mono<?>> centralizedOperation) {
        Mono.defer(centralizedOperation)
                .subscribeOn(ELASTIC_SCHEDULER)
                .doFinally(signal -> runNextUpstream(key))
                .subscribe(null, error -> logFailure("upstream", key, error));
    }

    private static void runNextUpstream(String key) {
        AtomicReference<Supplier<Mono<?>>> next = new AtomicReference<>();
        PENDING_UPSTREAM.computeIfPresent(key, (k, queue) -> {
            next.set(queue.poll());
            return next.get() == null ? null : queue;
        });
        if (next.get() != null) {
            runUpstream(key, next.get());
        }
    }

    /**
     * Number of keys with an upstream operation running or waiting. Only for tests.
     */
    static int pendingUpstreamKeys() {
        return PENDING_UPSTREAM.size();
    }

    /**
     * Runs the local operation if the downstream rule allows it.
     */
    static void downstream(RuleEvaluatorUseCase ruleEvaluatorUseCase, String key, Supplier<Mono<?>> localOperation) {
        Mono.fromCallable(() -> ruleEvaluatorUseCase.evalForDownstreamSync(key))
                .filter(shouldSync -> shouldSync)
                .flatMap(shouldSync -> Mono.defer(localOperation))
                .subscribe(null, error -> logFailure("downstream", key, error));
    }

    private static void logFailure(String direction, String key, Throwable error) {
        // the key and the stack trace are only logged at FINE, right before the warning, to debug the failure
        log.log(Level.FINE, error, () -> String.format("Hybrid cache %s sync failed for key %s", direction, key));
        log.warning(() -> String.format("Hybrid cache %s sync failed: %s", direction, error.getClass().getName()));
    }
}

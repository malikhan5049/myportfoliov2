package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.pool.PoolMetrics;
import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.Wrapped;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@IntegrationTest
class LifecycleLockRepositoryIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Autowired
    LifecycleLockRepository locks;

    @Autowired
    DatabaseClient db;

    @Autowired
    ConnectionFactory connectionFactory;

    @Test
    void tryAcquire_is_exclusive_and_release_frees_the_lock() {
        var first = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block(TIMEOUT);
        assertThat(first).isNotNull();
        try {
            assertThat(locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block(TIMEOUT)).isNull();
        } finally {
            locks.release(first).block(TIMEOUT);
        }
        var second = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block(TIMEOUT);
        assertThat(second).isNotNull();
        locks.release(second).block(TIMEOUT);
    }

    @Test
    void cancelling_a_contended_acquire_frees_the_connection_and_the_lock() {
        long key = LifecycleLockRepository.SCHEDULER_LOCK_KEY;
        int baseline = acquiredSize();
        var holder = locks.tryAcquire(key).block(TIMEOUT);
        assertThat(holder).isNotNull();
        try {
            AtomicBoolean cancelled = new AtomicBoolean();
            Disposable pending = locks
                .acquire(key)
                .doOnCancel(() -> cancelled.set(true))
                .subscribe(
                    handle -> {},
                    error -> {}
                );
            awaitWaitingAdvisoryLock();
            pending.dispose();
            assertThat(cancelled).isTrue();
        } finally {
            locks.release(holder).block(TIMEOUT);
        }

        var reacquired = awaitTryAcquire(key);
        assertThat(reacquired).as("the cancelled acquire must not retain the session lock").isNotNull();
        locks.release(reacquired).block(TIMEOUT);
        awaitAcquiredSize(baseline);
    }

    @Test
    void cancelling_release_still_unlocks_and_closes_the_connection() {
        long key = LifecycleLockRepository.IMPORT_LOCK_KEY;
        int baseline = acquiredSize();
        var handle = locks.tryAcquire(key).block(TIMEOUT);
        assertThat(handle).isNotNull();

        Disposable releasing = locks.release(handle).subscribe();
        releasing.dispose();

        var reacquired = awaitTryAcquire(key);
        assertThat(reacquired).as("a cancelled release must still unlock and close its connection").isNotNull();
        locks.release(reacquired).block(TIMEOUT);
        awaitAcquiredSize(baseline);
    }

    private LifecycleLockRepository.LockHandle awaitTryAcquire(long key) {
        return poll(80, Duration.ofMillis(50), () -> locks.tryAcquire(key));
    }

    private void awaitWaitingAdvisoryLock() {
        Long waiting = poll(120, Duration.ofMillis(25), () ->
            db
                .sql("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")
                .map((row, metadata) -> row.get(0, Long.class))
                .one()
                .filter(count -> count != null && count > 0)
        );
        assertThat(waiting).as("the contended acquire must be waiting on the advisory lock").isNotNull();
    }

    private ConnectionPool pool() {
        ConnectionFactory factory = connectionFactory;
        while (factory != null && !(factory instanceof ConnectionPool)) {
            if (!(factory instanceof Wrapped<?> wrapped)) {
                break;
            }
            Object unwrapped = wrapped.unwrap();
            if (!(unwrapped instanceof ConnectionFactory next) || next == factory) {
                break;
            }
            factory = next;
        }
        return factory instanceof ConnectionPool pool ? pool : null;
    }

    private int acquiredSize() {
        ConnectionPool pool = pool();
        assertThat(pool).as("the R2DBC connection factory must be a pool").isNotNull();
        return pool.getMetrics().map(PoolMetrics::acquiredSize).orElse(-1);
    }

    private void awaitAcquiredSize(int expected) {
        ConnectionPool pool = pool();
        Integer actual = poll(80, Duration.ofMillis(25), () ->
            Mono
                .fromSupplier(() -> pool.getMetrics().map(PoolMetrics::acquiredSize).orElse(-1))
                .filter(size -> size == expected)
        );
        assertThat(actual).as("connections held by the pool should return to %s", expected).isNotNull();
        assertThat(pool.getMetrics().map(PoolMetrics::acquiredSize).orElse(-1)).isEqualTo(expected);
    }

    /** Bounded polling: probes sequentially until one emits, so a bug fails fast at {@link #TIMEOUT}. */
    private static <T> T poll(int attempts, Duration delay, java.util.function.Supplier<Mono<T>> probe) {
        return Flux
            .range(0, attempts)
            .concatMap(tick -> Mono.delay(delay).then(probe.get()))
            .next()
            .block(TIMEOUT);
    }
}

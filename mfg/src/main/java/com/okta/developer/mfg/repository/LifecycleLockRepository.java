package com.okta.developer.mfg.repository;

import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ConnectionFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

/**
 * PostgreSQL session-level advisory locks used to serialize work that must not overlap across instances.
 *
 * <p>An advisory lock belongs to the database session that took it, so acquisition keeps the dedicated connection
 * open inside the returned {@link LockHandle} until release. Both acquisition and release are cancel-safe:
 * cancelling a pending acquire leaves the in-flight query subscribed until the server answers (so the connection is
 * never returned to the pool with a query still in flight), and then unlocks and closes the same connection. A
 * release whose subscriber cancels still finishes its unlock-then-close on a detached subscription. Closing a
 * pooled connection alone does not end the PostgreSQL session, so every cleanup path unlocks before closing.
 */
@Repository
public class LifecycleLockRepository {

    /** Serializes every offer import - the admin upload, the CLI runner and the scheduler all take it. */
    public static final long IMPORT_LOCK_KEY = 720261220L;

    /** Serializes the hourly lifecycle scheduler, so only one instance reconciles and alerts at a time. */
    public static final long SCHEDULER_LOCK_KEY = 720261221L;

    private static final String ACQUIRE_SQL = "SELECT pg_advisory_lock($1)";
    private static final String TRY_ACQUIRE_SQL = "SELECT pg_try_advisory_lock($1)";
    private static final String RELEASE_SQL = "SELECT pg_advisory_unlock($1)";

    private final ConnectionFactory connectionFactory;

    public LifecycleLockRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    /** Waits until the database grants the session lock on {@code key}. */
    public Mono<LockHandle> acquire(long key) {
        return acquire(key, false);
    }

    /** Takes the session lock only if it is free right now; an empty {@link Mono} means another session holds it. */
    public Mono<LockHandle> tryAcquire(long key) {
        return acquire(key, true);
    }

    /**
     * Unlocks {@code handle}'s key on its own connection and only then closes that connection. The cleanup runs on
     * a detached subscription, so cancelling this returned {@link Mono} (for example on a timeout) still completes
     * the unlock and close instead of leaking the connection and its session lock.
     */
    public Mono<Void> release(LockHandle handle) {
        return handle.release();
    }

    private Mono<LockHandle> acquire(long key, boolean tryOnly) {
        return Mono.usingWhen(
            Mono.from(connectionFactory.create()).map(connection -> new Attempt(connection, key)),
            attempt -> attempt.acquire(tryOnly),
            Attempt::closeIfNotHandedOff,
            (attempt, error) -> attempt.releaseAfterQuery(),
            Attempt::releaseAfterQuery
        );
    }

    /** One acquisition on one dedicated connection, tracking whether the connection was handed off to a caller. */
    private static final class Attempt {

        private final LockHandle handle;
        private final AtomicBoolean handedOff = new AtomicBoolean();
        private final AtomicBoolean queryStarted = new AtomicBoolean();
        private final Sinks.Empty<Void> queryFinished = Sinks.empty();

        Attempt(Connection connection, long key) {
            this.handle = new LockHandle(key, connection);
        }

        /**
         * Runs the lock query on a subscription that downstream cancellation does not dispose: a cancelled wait must
         * not leave the connection busy mid-query. When it eventually answers, a cancelled attempt is cleaned up by
         * {@link #releaseAfterQuery()}.
         */
        Mono<LockHandle> acquire(boolean tryOnly) {
            return Mono.create(sink -> {
                queryStarted.set(true);
                String sql = tryOnly ? TRY_ACQUIRE_SQL : ACQUIRE_SQL;
                Mono<Boolean> query = Mono
                    .defer(() -> Mono.from(handle.connection.createStatement(sql).bind(0, handle.key).execute()))
                    .flatMap(result ->
                        Mono.from(
                            result.map((row, metadata) ->
                                tryOnly ? Boolean.TRUE.equals(row.get(0, Boolean.class)) : Boolean.TRUE
                            )
                        )
                    );
                AtomicBoolean signalled = new AtomicBoolean();
                query.doFinally(signal -> queryFinished.tryEmitEmpty()).subscribe(
                    acquired -> {
                        if (!signalled.compareAndSet(false, true)) {
                            return;
                        }
                        if (acquired) {
                            handedOff.set(true);
                            sink.success(handle);
                        } else {
                            sink.success();
                        }
                    },
                    error -> {
                        if (signalled.compareAndSet(false, true)) {
                            sink.error(error);
                        }
                    },
                    () -> {
                        if (signalled.compareAndSet(false, true)) {
                            sink.success();
                        }
                    }
                );
            });
        }

        /** Successful handoff keeps the connection open inside the {@link LockHandle}; otherwise close it. */
        Mono<Void> closeIfNotHandedOff() {
            if (handedOff.get()) {
                return Mono.empty();
            }
            return handle.cleanup(() -> closeConnection(handle.connection, handle.closed));
        }

        /**
         * Error/cancel path: wait for the shielded query to answer (if it started), then unlock and close on the same
         * connection. Waiting is what prevents unlocking on a connection that is still busy with the blocked query.
         */
        Mono<Void> releaseAfterQuery() {
            return handle.cleanup(() -> {
                Mono<Void> queryDone = queryStarted.get() ? queryFinished.asMono() : Mono.empty();
                return queryDone.then(Mono.defer(() -> unlockThenClose(handle.connection, handle.key, handle.closed)));
            });
        }
    }

    /** Opaque proof of a held session lock: it names the key and owns the connection the lock lives on. */
    public static final class LockHandle {

        private final long key;
        private final Connection connection;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean cleanupStarted = new AtomicBoolean();
        private final Sinks.Empty<Void> cleanupDone = Sinks.empty();

        private LockHandle(long key, Connection connection) {
            this.key = key;
            this.connection = connection;
        }

        private Mono<Void> release() {
            return cleanup(() -> unlockThenClose(connection, key, closed));
        }

        /**
         * Runs a connection cleanup once on a detached subscription and mirrors its terminal signal. Cancelling a
         * mirror subscriber does not cancel the cleanup itself; a second call shares the same cleanup result.
         */
        private Mono<Void> cleanup(Supplier<Mono<Void>> action) {
            return Mono.defer(() -> {
                if (cleanupStarted.compareAndSet(false, true)) {
                    Mono.defer(action)
                        .subscribe(
                            ignored -> {},
                            error -> cleanupDone.tryEmitError(error),
                            () -> cleanupDone.tryEmitEmpty()
                        );
                }
                return cleanupDone.asMono();
            });
        }
    }

    /** Unlocks on the same connection, then closes it even if the unlock failed or was itself an error. */
    private static Mono<Void> unlockThenClose(Connection connection, long key, AtomicBoolean closed) {
        Mono<Void> unlock = Mono
            .defer(() -> Mono.from(connection.createStatement(RELEASE_SQL).bind(0, key).execute()))
            .flatMap(result -> Mono.from(result.map((row, metadata) -> Boolean.TRUE)))
            .then()
            .onErrorResume(unlockError -> closeConnection(connection, closed).then(Mono.error(unlockError)));
        return unlock.then(Mono.defer(() -> closeConnection(connection, closed)));
    }

    /** Closes at most once, marking closed only after the close completed so a cancelled close can be retried. */
    private static Mono<Void> closeConnection(Connection connection, AtomicBoolean closed) {
        return Mono.defer(() -> {
            if (closed.get()) {
                return Mono.empty();
            }
            return Mono.from(connection.close()).doOnSuccess(ignored -> closed.set(true));
        });
    }
}

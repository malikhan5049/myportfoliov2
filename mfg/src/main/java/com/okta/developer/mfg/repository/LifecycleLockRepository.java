package com.okta.developer.mfg.repository;

import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ConnectionFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * PostgreSQL session-level advisory locks used to serialize work that must not overlap across instances.
 *
 * <p>An advisory lock belongs to the database session that took it, so {@link #acquire(long)} and
 * {@link #tryAcquire(long)} keep the dedicated connection open inside the returned {@link LockHandle} until
 * {@link #release(LockHandle)} runs. Release always unlocks on that same connection before closing it: returning a
 * pooled connection with a session lock still held would hand a lock nobody asked for to the next borrower.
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
        return Mono.defer(() -> Mono.from(connectionFactory.create())).flatMap(connection ->
            Mono.from(connection.createStatement(ACQUIRE_SQL).bind(0, key).execute())
                .flatMap(result -> Mono.from(result.map((row, metadata) -> Boolean.TRUE)))
                .then(Mono.just(new LockHandle(key, connection)))
                .onErrorResume(error -> close(connection).then(Mono.error(error)))
        );
    }

    /** Takes the session lock only if it is free right now; an empty {@link Mono} means another session holds it. */
    public Mono<LockHandle> tryAcquire(long key) {
        return Mono.defer(() -> Mono.from(connectionFactory.create())).flatMap(connection ->
            Mono.from(connection.createStatement(TRY_ACQUIRE_SQL).bind(0, key).execute())
                .flatMap(result -> Mono.from(result.map((row, metadata) -> Boolean.TRUE.equals(row.get(0, Boolean.class)))))
                .flatMap(acquired -> {
                    if (acquired) {
                        return Mono.just(new LockHandle(key, connection));
                    }
                    return close(connection).then(Mono.empty());
                })
                .onErrorResume(error -> close(connection).then(Mono.error(error)))
        );
    }

    /**
     * Unlocks {@code handle}'s key on its own connection and only then closes that connection. The close runs on the
     * error path too, so a failed unlock cannot leak the connection (or its lock) back to the pool.
     */
    public Mono<Void> release(LockHandle handle) {
        Connection connection = handle.connection;
        AtomicBoolean closed = new AtomicBoolean();
        Mono<Void> closeOnce = Mono.defer(() -> {
            if (!closed.compareAndSet(false, true)) {
                return Mono.empty();
            }
            return Mono.from(connection.close());
        });
        Mono<Void> unlock = Mono.from(connection.createStatement(RELEASE_SQL).bind(0, handle.key).execute())
            .flatMap(result -> Mono.from(result.map((row, metadata) -> Boolean.TRUE)))
            .then();
        return unlock.then(closeOnce).onErrorResume(error -> closeOnce.onErrorResume(closeError -> Mono.empty()).then(Mono.error(error)));
    }

    private static Mono<Void> close(Connection connection) {
        return Mono.from(connection.close()).onErrorResume(error -> Mono.empty());
    }

    /** Opaque proof of a held session lock: it names the key and owns the connection the lock lives on. */
    public static final class LockHandle {

        private final long key;
        private final Connection connection;

        private LockHandle(long key, Connection connection) {
            this.key = key;
            this.connection = connection;
        }
    }
}

package com.okta.developer.mfg.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Stores only the SHA-256 hash of an anonymous identity token in {@code anonymous_key}; the raw token never reaches
 * the database. Rows move from {@code ACTIVE} to {@code TOMBSTONED} exactly once through the conditional update in
 * {@link #tombstoneIfActive(String, String, Instant)}, which lets concurrent merges pick a single winner.
 *
 * <p>Timestamps are naive UTC wall clocks, so every {@link Instant} is bound as a UTC {@link LocalDateTime} and read
 * back through {@link ZoneOffset#UTC}.
 */
@Repository
public class IdentityRepository {

    private final DatabaseClient db;

    public IdentityRepository(DatabaseClient db) {
        this.db = db;
    }

    public Mono<Void> insert(String keyHash, Instant now) {
        LocalDateTime timestamp = utc(now);
        return db
            .sql(
                "INSERT INTO anonymous_key (key_hash, status, created_at, last_seen_at) " +
                    "VALUES (:keyHash, 'ACTIVE', :createdAt, :lastSeenAt)"
            )
            .bind("keyHash", keyHash)
            .bind("createdAt", timestamp)
            .bind("lastSeenAt", timestamp)
            .fetch()
            .rowsUpdated()
            .then();
    }

    public Mono<AnonymousKeyState> findByHash(String keyHash) {
        return db
            .sql("SELECT key_hash, status, merged_to_user_key, tombstoned_at FROM anonymous_key WHERE key_hash = :keyHash")
            .bind("keyHash", keyHash)
            .map((row, metadata) ->
                new AnonymousKeyState(
                    row.get("key_hash", String.class),
                    row.get("status", String.class),
                    row.get("merged_to_user_key", String.class),
                    instantOrNull(row.get("tombstoned_at", LocalDateTime.class))
                )
            )
            .one();
    }

    /** Returns {@code true} only for the one caller that actually moved the row from ACTIVE to TOMBSTONED. */
    public Mono<Boolean> tombstoneIfActive(String keyHash, String subject, Instant now) {
        return db
            .sql(
                "UPDATE anonymous_key SET status = 'TOMBSTONED', merged_to_user_key = :subject, tombstoned_at = :now " +
                    "WHERE key_hash = :keyHash AND status = 'ACTIVE'"
            )
            .bind("keyHash", keyHash)
            .bind("subject", subject)
            .bind("now", utc(now))
            .fetch()
            .rowsUpdated()
            .map(updated -> updated > 0);
    }

    public Mono<Void> touch(String keyHash, Instant now) {
        return db
            .sql("UPDATE anonymous_key SET last_seen_at = :now WHERE key_hash = :keyHash")
            .bind("keyHash", keyHash)
            .bind("now", utc(now))
            .fetch()
            .rowsUpdated()
            .then();
    }

    private static Instant instantOrNull(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public record AnonymousKeyState(String keyHash, String status, String mergedToUserKey, Instant tombstonedAt) {}
}

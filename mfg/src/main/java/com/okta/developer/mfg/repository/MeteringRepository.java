package com.okta.developer.mfg.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Raw R2DBC queries over the existing {@code usage_event} table, keyed by the resolved {@code user_key}. Timestamps
 * are naive UTC wall clocks, so every {@link Instant} is bound as a UTC {@link LocalDateTime}.
 */
@Repository
public class MeteringRepository {

    private final DatabaseClient db;

    public MeteringRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Sums the recorded cost units for one feature of one user inside the half-open period {@code [from, to)}. */
    public Mono<Long> sumUsage(String userKey, String feature, Instant fromInclusive, Instant toExclusive) {
        return db
            .sql(
                "SELECT COALESCE(SUM(cost_units), 0) FROM usage_event " +
                    "WHERE user_key = :userKey AND feature = :feature " +
                    "AND occurred_at >= :from AND occurred_at < :to"
            )
            .bind("userKey", userKey)
            .bind("feature", feature)
            .bind("from", utc(fromInclusive))
            .bind("to", utc(toExclusive))
            .map((row, metadata) -> {
                Long total = row.get(0, Long.class);
                return total == null ? 0L : total;
            })
            .one();
    }

    /** Records one metered feature use with the server-configured cost units at {@code occurredAt}. */
    public Mono<Void> insertUsage(String userKey, String feature, int costUnits, Instant occurredAt) {
        return db
            .sql(
                "INSERT INTO usage_event (user_key, feature, cost_units, occurred_at) " +
                    "VALUES (:userKey, :feature, :costUnits, :occurredAt)"
            )
            .bind("userKey", userKey)
            .bind("feature", feature)
            .bind("costUnits", costUnits)
            .bind("occurredAt", utc(occurredAt))
            .then();
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

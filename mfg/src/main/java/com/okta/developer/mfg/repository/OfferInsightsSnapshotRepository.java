package com.okta.developer.mfg.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Persistence for the precomputed insights snapshots: one row per scope key ({@code ALL} or {@code COUNTRY:<CC>})
 * holding the serialized insights response and the instant it was generated. The row payload stays opaque here - the
 * service owns serialization - and the repository also lists the distinct countries currently present among the
 * servable-active offers so the snapshot refresh knows which country scopes to rebuild.
 */
@Repository
public class OfferInsightsSnapshotRepository {

    private static final String FIND_SQL = """
        SELECT scope_key, payload, generated_at
        FROM offer_insights_snapshot
        WHERE scope_key = :scope_key
        """;

    private static final String UPSERT_SQL = """
        INSERT INTO offer_insights_snapshot (scope_key, payload, generated_at)
        VALUES (:scope_key, :payload, :generated_at)
        ON CONFLICT (scope_key) DO UPDATE
        SET payload = EXCLUDED.payload,
            generated_at = EXCLUDED.generated_at
        """;

    private static final String ACTIVE_COUNTRY_SQL =
        "SELECT DISTINCT upper(btrim(o.country_code)) AS country_code\n" +
        "FROM offer o\n" +
        "WHERE o.status = 'ACTIVE'\n" +
        "  AND o.source_url IS NOT NULL\n" +
        "  AND o.country_code IS NOT NULL\n" +
        "  AND o.country_code ~ '^[A-Za-z]{2}$'\n" +
        "  " +
        BranchSpatialRepository.FRESHNESS_FILTER +
        "\n  " +
        BranchSpatialRepository.EXPIRY_FILTER +
        "\nORDER BY country_code ASC\n";

    private final DatabaseClient db;

    public OfferInsightsSnapshotRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Finds the snapshot row for {@code scopeKey}, or empty when none was ever written. */
    public Mono<SnapshotRow> findByScopeKey(String scopeKey) {
        return db
            .sql(FIND_SQL)
            .bind("scope_key", scopeKey)
            .map((row, metadata) -> {
                LocalDateTime generatedAt = row.get("generated_at", LocalDateTime.class);
                return new SnapshotRow(
                    row.get("scope_key", String.class),
                    row.get("payload", String.class),
                    generatedAt == null ? null : generatedAt.toInstant(ZoneOffset.UTC)
                );
            })
            .one();
    }

    /** Inserts or replaces the snapshot row for {@code scopeKey} with the payload and generation instant. */
    public Mono<Void> upsert(String scopeKey, String payload, Instant generatedAt) {
        return db
            .sql(UPSERT_SQL)
            .bind("scope_key", scopeKey)
            .bind("payload", payload)
            .bind("generated_at", LocalDateTime.ofInstant(generatedAt, ZoneOffset.UTC))
            .fetch()
            .rowsUpdated()
            .then();
    }

    /**
     * Lists the distinct uppercase country codes of servable-active offers (active, with a source URL, freshly
     * observed under {@code freshnessTtlDays} and inside their validity window) that carry a two-letter country code.
     */
    public Mono<List<String>> findActiveCountryCodes(int freshnessTtlDays) {
        return db
            .sql(ACTIVE_COUNTRY_SQL)
            .bind("freshness_ttl_days", freshnessTtlDays)
            .map((row, metadata) -> row.get("country_code", String.class))
            .all()
            .filter(code -> code != null && !code.isBlank())
            .collectList();
    }

    /** A persisted insights snapshot: the serialized payload and the instant it was generated. */
    public record SnapshotRow(String scopeKey, String payload, Instant generatedAt) {}
}

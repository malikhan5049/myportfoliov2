package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Writes the offer lifecycle record: the append-only {@code offer_status_history} transitions and the timestamped
 * withdrawal of offers missing from an accepted import source.
 *
 * <p>Lifecycle timestamps are naive UTC wall clocks, so every {@link Instant} is bound as
 * {@link LocalDateTime#ofInstant(Instant, ZoneOffset)}; binding an {@code Instant} directly would render it through
 * the JVM zone and store a different value on a +03 host than in a UTC container.
 */
@Repository
public class OfferLifecycleRepository {

    public static final String REASON_IMPORT = "IMPORT";
    public static final String REASON_WITHDRAWN_MISSING = "WITHDRAWN_MISSING";
    public static final String REASON_WINDOWS_EXPIRED = "WINDOWS_EXPIRED";

    /** One row whose status the withdrawal pass changed, carrying its tier for the per-tier report tally. */
    public record WithdrawnOffer(long id, SourceTier sourceTier) {}

    private final DatabaseClient db;

    public OfferLifecycleRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Appends one transition; {@code fromStatus} is {@code null} for an offer's first recorded status. */
    public Mono<Void> appendStatusHistory(
        long offerId,
        OfferStatus fromStatus,
        OfferStatus toStatus,
        String reason,
        Instant occurredAt
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_status_history (offer_id, from_status, to_status, reason, occurred_at) " +
                    "VALUES (:offerId, :fromStatus, :toStatus, :reason, :occurredAt)"
            )
            .bind("offerId", offerId);
        spec = fromStatus == null ? spec.bindNull("fromStatus", String.class) : spec.bind("fromStatus", fromStatus.name());
        return spec
            .bind("toStatus", toStatus.name())
            .bind("reason", reason)
            .bind("occurredAt", utc(occurredAt))
            .fetch()
            .rowsUpdated()
            .then();
    }

    /**
     * Withdraws every ACTIVE offer of {@code sourceId} whose key is not in {@code presentKeys}, stamping
     * {@code withdrawn_at} only when it is still empty, and returns the id and source tier of the rows it changed.
     * Scoping is by source identity, not source tier: two sources can publish the same tier and each keeps its
     * own lifecycle. The keys are bound one by one because R2DBC binds a scalar per parameter: an explicit
     * placeholder list cannot be misread as a Postgres array.
     */
    public Flux<WithdrawnOffer> markWithdrawnMissing(String sourceId, Set<String> presentKeys, Instant now) {
        StringBuilder sql = new StringBuilder(
            "UPDATE offer SET status = 'WITHDRAWN', withdrawn_at = COALESCE(withdrawn_at, :now) " +
                "WHERE source_id = :sourceId AND status = 'ACTIVE'"
        );
        Map<String, String> keyBinds = new LinkedHashMap<>();
        int position = 0;
        if (!presentKeys.isEmpty()) {
            sql.append(" AND offer_key NOT IN (");
            for (String key : presentKeys) {
                String name = "seenKey" + position;
                if (position > 0) {
                    sql.append(", ");
                }
                sql.append(':').append(name);
                keyBinds.put(name, key);
                position++;
            }
            sql.append(')');
        }
        sql.append(" RETURNING id, source_tier");
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(sql.toString())
            .bind("now", utc(now))
            .bind("sourceId", sourceId);
        for (Map.Entry<String, String> keyBind : keyBinds.entrySet()) {
            spec = spec.bind(keyBind.getKey(), keyBind.getValue());
        }
        return spec
            .map((row, metadata) ->
                new WithdrawnOffer(row.get(0, Long.class), SourceTier.valueOf(row.get(1, String.class)))
            )
            .all();
    }

    /**
     * Expires every ACTIVE offer that has at least one window and whose windows are all in the past at {@code now}
     * (no open-ended window and no {@code valid_to} at or after {@code now}), stamping {@code expired_at}, and
     * returns the ids of the rows it changed. Offers without any window are left alone.
     */
    public Flux<Long> expireOffersWithAllWindowsPast(Instant now) {
        return db
            .sql(
                "UPDATE offer o " +
                    "   SET status = 'EXPIRED', expired_at = :now " +
                    " WHERE o.status = 'ACTIVE' " +
                    "   AND EXISTS (SELECT 1 FROM offer_window w WHERE w.offer_id = o.id) " +
                    "   AND NOT EXISTS (" +
                    "       SELECT 1 FROM offer_window w " +
                    "        WHERE w.offer_id = o.id " +
                    "          AND (w.valid_to IS NULL OR w.valid_to >= :now)" +
                    "   ) " +
                    "RETURNING o.id"
            )
            .bind("now", utc(now))
            .map((row, metadata) -> row.get(0, Long.class))
            .all();
    }

    /** Stamps {@code withdrawn_at} on every WITHDRAWN offer that is still unstamped; returns the rows updated. */
    public Mono<Integer> stampWithdrawnAt(Instant now) {
        return db
            .sql("UPDATE offer SET withdrawn_at = :now WHERE status = 'WITHDRAWN' AND withdrawn_at IS NULL")
            .bind("now", utc(now))
            .fetch()
            .rowsUpdated()
            .map(Math::toIntExact);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

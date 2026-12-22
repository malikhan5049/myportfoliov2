package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.repository.MeCommitmentRepository.CommitmentItemRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Raw R2DBC queries for confirming commitment items and writing the user's savings ledger, keyed by the resolved
 * {@code user_key}. Timestamps are naive UTC wall clocks, so every {@link Instant} is bound as a UTC
 * {@link LocalDateTime} and read back through {@link ZoneOffset#UTC}.
 */
@Repository
public class LedgerRepository {

    private final DatabaseClient db;

    public LedgerRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Resolves an unresolved item owned by {@code userKey} in one conditional statement. Returns empty when the item
     * does not exist for that user or was already resolved.
     */
    public Mono<CommitmentItemRow> confirmItem(String userKey, Long itemId, String outcome, Instant now) {
        return db
            .sql(
                "UPDATE commitment_item ci SET outcome = :outcome, resolved_at = :now " +
                    "FROM commitment c " +
                    "WHERE c.id = ci.commitment_id AND ci.id = :itemId AND c.user_key = :userKey AND ci.outcome IS NULL " +
                    "RETURNING ci.id, ci.commitment_id, ci.offer_id, ci.planned_amount, ci.outcome, ci.resolved_at"
            )
            .bind("outcome", outcome)
            .bind("now", utc(now))
            .bind("itemId", itemId)
            .bind("userKey", userKey)
            .map((row, metadata) -> toItemRow(row))
            .one();
    }

    /** Reads an item only when it belongs to {@code userKey}; used to distinguish 404 from an already-resolved item. */
    public Mono<CommitmentItemRow> findItemForUser(String userKey, Long itemId) {
        return db
            .sql(
                "SELECT ci.id, ci.commitment_id, ci.offer_id, ci.planned_amount, ci.outcome, ci.resolved_at " +
                    "FROM commitment_item ci JOIN commitment c ON c.id = ci.commitment_id " +
                    "WHERE ci.id = :itemId AND c.user_key = :userKey"
            )
            .bind("itemId", itemId)
            .bind("userKey", userKey)
            .map((row, metadata) -> toItemRow(row))
            .one();
    }

    public Mono<SavingsEventRow> insertSavingsEvent(
        String userKey,
        Long commitmentItemId,
        Long offerId,
        BigDecimal amount,
        String grade,
        Instant occurredAt
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO savings_event (user_key, amount, grade, occurred_at, commitment_item_id, offer_id) " +
                    "VALUES (:userKey, :amount, :grade, :occurredAt, :commitmentItemId, :offerId) " +
                    "RETURNING id, commitment_item_id, offer_id, amount, grade, occurred_at"
            )
            .bind("userKey", userKey)
            .bind("amount", amount)
            .bind("grade", grade)
            .bind("occurredAt", utc(occurredAt))
            .bind("commitmentItemId", commitmentItemId);
        spec = offerId == null
            ? spec.bindNull("offerId", Long.class)
            : spec.bind("offerId", offerId);
        return spec.map((row, metadata) -> toSavingsEventRow(row)).one();
    }

    public Mono<SavingsEventRow> findSavingsEventByCommitmentItemId(Long commitmentItemId) {
        return db
            .sql(
                "SELECT id, commitment_item_id, offer_id, amount, grade, occurred_at " +
                    "FROM savings_event WHERE commitment_item_id = :commitmentItemId"
            )
            .bind("commitmentItemId", commitmentItemId)
            .map((row, metadata) -> toSavingsEventRow(row))
            .one();
    }

    public Flux<SavingsEventRow> listSavingsEvents(String userKey) {
        return db
            .sql(
                "SELECT id, commitment_item_id, offer_id, amount, grade, occurred_at FROM savings_event " +
                    "WHERE user_key = :userKey ORDER BY occurred_at DESC, id DESC"
            )
            .bind("userKey", userKey)
            .map((row, metadata) -> toSavingsEventRow(row))
            .all();
    }

    private static CommitmentItemRow toItemRow(io.r2dbc.spi.Row row) {
        return new CommitmentItemRow(
            row.get("id", Long.class),
            row.get("commitment_id", Long.class),
            row.get("offer_id", Long.class),
            row.get("planned_amount", BigDecimal.class),
            row.get("outcome", String.class),
            instantOrNull(row.get("resolved_at", LocalDateTime.class))
        );
    }

    private static SavingsEventRow toSavingsEventRow(io.r2dbc.spi.Row row) {
        return new SavingsEventRow(
            row.get("id", Long.class),
            row.get("commitment_item_id", Long.class),
            row.get("offer_id", Long.class),
            row.get("amount", BigDecimal.class),
            row.get("grade", String.class),
            instantOrNull(row.get("occurred_at", LocalDateTime.class))
        );
    }

    private static Instant instantOrNull(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public record SavingsEventRow(
        Long id,
        Long commitmentItemId,
        Long offerId,
        BigDecimal amount,
        String grade,
        Instant occurredAt
    ) {}
}

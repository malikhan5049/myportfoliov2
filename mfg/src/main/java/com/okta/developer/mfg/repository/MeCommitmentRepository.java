package com.okta.developer.mfg.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Raw R2DBC queries for the user-owned {@code commitment} and {@code commitment_item} tables, keyed by the resolved
 * {@code user_key}. Timestamps are naive UTC wall clocks, so every {@link Instant} is bound as a UTC
 * {@link LocalDateTime} and read back through {@link ZoneOffset#UTC}.
 */
@Repository
public class MeCommitmentRepository {

    private final DatabaseClient db;

    public MeCommitmentRepository(DatabaseClient db) {
        this.db = db;
    }

    public Mono<CommitmentRow> insertCommitment(
        String userKey,
        String kind,
        String title,
        String status,
        Instant startsAt,
        Instant deadline,
        String city,
        BigDecimal budgetAmount
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO commitment (user_key, kind, title, status, starts_at, deadline, city, budget_amount) " +
                    "VALUES (:userKey, :kind, :title, :status, :startsAt, :deadline, :city, :budgetAmount) " +
                    "RETURNING id, user_key, kind, title, status, city, budget_amount, starts_at, deadline"
            )
            .bind("userKey", userKey)
            .bind("kind", kind)
            .bind("status", status)
            .bind("startsAt", utc(startsAt));
        spec = bindNullable(spec, "title", title, String.class);
        spec = bindNullable(spec, "deadline", deadline == null ? null : utc(deadline), LocalDateTime.class);
        spec = bindNullable(spec, "city", city, String.class);
        spec = bindNullable(spec, "budgetAmount", budgetAmount, BigDecimal.class);
        return spec.map((row, metadata) -> toCommitmentRow(row)).one();
    }

    public Mono<CommitmentItemRow> insertItem(Long commitmentId, Long offerId, BigDecimal plannedAmount) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO commitment_item (commitment_id, offer_id, planned_amount) " +
                    "VALUES (:commitmentId, :offerId, :plannedAmount) " +
                    "RETURNING id, commitment_id, offer_id, planned_amount, outcome, resolved_at"
            )
            .bind("commitmentId", commitmentId)
            .bind("offerId", offerId);
        spec = bindNullable(spec, "plannedAmount", plannedAmount, BigDecimal.class);
        return spec.map((row, metadata) -> toItemRow(row)).one();
    }

    public Flux<CommitmentRow> listCommitments(String userKey) {
        return db
            .sql(
                "SELECT id, user_key, kind, title, status, city, budget_amount, starts_at, deadline FROM commitment " +
                    "WHERE user_key = :userKey ORDER BY id"
            )
            .bind("userKey", userKey)
            .map((row, metadata) -> toCommitmentRow(row))
            .all();
    }

    public Flux<CommitmentItemRow> listItems(String userKey) {
        return db
            .sql(
                "SELECT ci.id, ci.commitment_id, ci.offer_id, ci.planned_amount, ci.outcome, ci.resolved_at " +
                    "FROM commitment_item ci JOIN commitment c ON c.id = ci.commitment_id " +
                    "WHERE c.user_key = :userKey ORDER BY ci.id"
            )
            .bind("userKey", userKey)
            .map((row, metadata) -> toItemRow(row))
            .all();
    }

    public Mono<Boolean> offerExists(Long offerId) {
        return db
            .sql("SELECT 1 FROM offer WHERE id = :offerId")
            .bind("offerId", offerId)
            .map((row, metadata) -> row.get(0, Integer.class))
            .one()
            .map(found -> true)
            .defaultIfEmpty(false);
    }

    private static CommitmentRow toCommitmentRow(io.r2dbc.spi.Row row) {
        return new CommitmentRow(
            row.get("id", Long.class),
            row.get("user_key", String.class),
            row.get("kind", String.class),
            row.get("title", String.class),
            row.get("status", String.class),
            row.get("city", String.class),
            row.get("budget_amount", BigDecimal.class),
            instantOrNull(row.get("starts_at", LocalDateTime.class)),
            instantOrNull(row.get("deadline", LocalDateTime.class))
        );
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

    private static <T> DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        T value,
        Class<T> type
    ) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    private static Instant instantOrNull(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public record CommitmentRow(
        Long id,
        String userKey,
        String kind,
        String title,
        String status,
        String city,
        BigDecimal budgetAmount,
        Instant startsAt,
        Instant deadline
    ) {}

    public record CommitmentItemRow(
        Long id,
        Long commitmentId,
        Long offerId,
        BigDecimal plannedAmount,
        String outcome,
        Instant resolvedAt
    ) {}
}

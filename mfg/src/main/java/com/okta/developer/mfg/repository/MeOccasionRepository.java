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
 * Raw R2DBC queries for planned occasions stored as {@code commitment} rows with {@code kind = 'OCCASION'}.
 * Timestamps are naive UTC wall clocks, so every {@link Instant} is bound as a UTC {@link LocalDateTime} and read
 * back through {@link ZoneOffset#UTC}.
 */
@Repository
public class MeOccasionRepository {

    private static final String KIND_OCCASION = "OCCASION";

    private final DatabaseClient db;

    public MeOccasionRepository(DatabaseClient db) {
        this.db = db;
    }

    public Flux<OccasionRow> list(String userKey, Instant fromInclusive, Instant toExclusive) {
        StringBuilder sql = new StringBuilder(
            "SELECT id, title, deadline, city, budget_amount FROM commitment " + "WHERE kind = 'OCCASION' AND user_key = :userKey"
        );
        if (fromInclusive != null) {
            sql.append(" AND deadline >= :fromInclusive");
        }
        if (toExclusive != null) {
            sql.append(" AND deadline < :toExclusive");
        }
        // D4-6: occasions are ordered by date, then by insertion id.
        sql.append(" ORDER BY deadline, id");
        DatabaseClient.GenericExecuteSpec spec = db.sql(sql.toString()).bind("userKey", userKey);
        if (fromInclusive != null) {
            spec = spec.bind("fromInclusive", utc(fromInclusive));
        }
        if (toExclusive != null) {
            spec = spec.bind("toExclusive", utc(toExclusive));
        }
        return spec.map((row, metadata) -> toOccasionRow(row)).all();
    }

    public Mono<OccasionRow> insert(
        String userKey,
        String title,
        Instant startsAt,
        Instant deadline,
        String city,
        BigDecimal budgetAmount
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO commitment (user_key, kind, status, title, starts_at, deadline, city, budget_amount) " +
                    "VALUES (:userKey, :kind, 'ACTIVE', :title, :startsAt, :deadline, :city, :budgetAmount) " +
                    "RETURNING id, title, deadline, city, budget_amount"
            )
            .bind("userKey", userKey)
            .bind("kind", KIND_OCCASION)
            .bind("startsAt", utc(startsAt));
        spec = bindNullable(spec, "title", title, String.class);
        spec = bindNullable(spec, "deadline", utc(deadline), LocalDateTime.class);
        spec = bindNullable(spec, "city", city, String.class);
        spec = bindNullable(spec, "budgetAmount", budgetAmount, BigDecimal.class);
        return spec.map((row, metadata) -> toOccasionRow(row)).one();
    }

    public Mono<OccasionRow> update(Long id, String userKey, String title, Instant deadline, String city, BigDecimal budgetAmount) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "UPDATE commitment SET title = :title, deadline = :deadline, city = :city, " +
                    "budget_amount = :budgetAmount " +
                    "WHERE id = :id AND user_key = :userKey AND kind = 'OCCASION' " +
                    "RETURNING id, title, deadline, city, budget_amount"
            )
            .bind("id", id)
            .bind("userKey", userKey)
            .bind("deadline", utc(deadline));
        spec = bindNullable(spec, "title", title, String.class);
        spec = bindNullable(spec, "city", city, String.class);
        spec = bindNullable(spec, "budgetAmount", budgetAmount, BigDecimal.class);
        return spec.map((row, metadata) -> toOccasionRow(row)).one();
    }

    public Mono<Long> deleteItemsForOccasion(Long id, String userKey) {
        return db
            .sql(
                "DELETE FROM commitment_item WHERE commitment_id = :id AND EXISTS (" +
                    "SELECT 1 FROM commitment WHERE id = :id AND user_key = :userKey AND kind = 'OCCASION')"
            )
            .bind("id", id)
            .bind("userKey", userKey)
            .fetch()
            .rowsUpdated();
    }

    public Mono<Long> deleteOccasion(Long id, String userKey) {
        return db
            .sql("DELETE FROM commitment WHERE id = :id AND user_key = :userKey AND kind = 'OCCASION'")
            .bind("id", id)
            .bind("userKey", userKey)
            .fetch()
            .rowsUpdated();
    }

    private static OccasionRow toOccasionRow(io.r2dbc.spi.Row row) {
        return new OccasionRow(
            row.get("id", Long.class),
            row.get("title", String.class),
            instantOrNull(row.get("deadline", LocalDateTime.class)),
            row.get("city", String.class),
            row.get("budget_amount", BigDecimal.class)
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

    public record OccasionRow(Long id, String title, Instant deadline, String city, BigDecimal budgetAmount) {}
}

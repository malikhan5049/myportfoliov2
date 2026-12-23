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
 * Raw R2DBC queries for the user-owned profile tables ({@code user_card}, {@code preference_signal},
 * {@code budget_envelope}), all keyed by the resolved {@code user_key}. Timestamps are naive UTC wall clocks, so
 * every {@link Instant} is bound as a UTC {@link LocalDateTime} and read back through {@link ZoneOffset#UTC}.
 */
@Repository
public class MeProfileRepository {

    private final DatabaseClient db;

    public MeProfileRepository(DatabaseClient db) {
        this.db = db;
    }

    public Flux<UserCardRow> listCards(String userKey) {
        return db
            .sql("SELECT id, card_product_id, label FROM user_card WHERE user_key = :userKey ORDER BY id")
            .bind("userKey", userKey)
            .map((row, metadata) ->
                new UserCardRow(
                    row.get("id", Long.class),
                    row.get("card_product_id", Long.class),
                    row.get("label", String.class)
                )
            )
            .all();
    }

    public Mono<UserCardRow> insertCard(String userKey, Long cardProductId, String label) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO user_card (user_key, label, card_product_id) " +
                    "VALUES (:userKey, :label, :cardProductId) RETURNING id, card_product_id, label"
            )
            .bind("userKey", userKey)
            .bind("cardProductId", cardProductId);
        spec = bindNullable(spec, "label", label, String.class);
        return spec
            .map((row, metadata) ->
                new UserCardRow(
                    row.get("id", Long.class),
                    row.get("card_product_id", Long.class),
                    row.get("label", String.class)
                )
            )
            .one();
    }

    public Mono<Boolean> cardProductExists(Long cardProductId) {
        return db
            .sql("SELECT 1 FROM card_product WHERE id = :id")
            .bind("id", cardProductId)
            .map((row, metadata) -> row.get(0, Integer.class))
            .one()
            .map(found -> true)
            .defaultIfEmpty(false);
    }

    public Flux<PreferenceSignalRow> listPreferences(String userKey) {
        return db
            .sql(
                "SELECT id, category, merchant_id, attribute, weight, updated_at FROM preference_signal " +
                    "WHERE user_key = :userKey ORDER BY id"
            )
            .bind("userKey", userKey)
            .map((row, metadata) ->
                new PreferenceSignalRow(
                    row.get("id", Long.class),
                    row.get("category", String.class),
                    row.get("merchant_id", Long.class),
                    row.get("attribute", String.class),
                    row.get("weight", Double.class),
                    instantOrNull(row.get("updated_at", LocalDateTime.class))
                )
            )
            .all();
    }

    public Mono<PreferenceSignalRow> insertPreference(
        String userKey,
        String category,
        Long merchantId,
        String attribute,
        Double weight,
        Instant updatedAt
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO preference_signal (user_key, category, attribute, weight, updated_at, merchant_id) " +
                    "VALUES (:userKey, :category, :attribute, :weight, :updatedAt, :merchantId) " +
                    "RETURNING id, category, merchant_id, attribute, weight, updated_at"
            )
            .bind("userKey", userKey)
            .bind("updatedAt", utc(updatedAt));
        spec = bindNullable(spec, "category", category, String.class);
        spec = bindNullable(spec, "attribute", attribute, String.class);
        spec = bindNullable(spec, "weight", weight, Double.class);
        spec = bindNullable(spec, "merchantId", merchantId, Long.class);
        return spec
            .map((row, metadata) ->
                new PreferenceSignalRow(
                    row.get("id", Long.class),
                    row.get("category", String.class),
                    row.get("merchant_id", Long.class),
                    row.get("attribute", String.class),
                    row.get("weight", Double.class),
                    instantOrNull(row.get("updated_at", LocalDateTime.class))
                )
            )
            .one();
    }

    public Flux<BudgetEnvelopeRow> listEnvelopes(String userKey) {
        return db
            .sql(
                "SELECT id, category, period_start, period_end, amount FROM budget_envelope " +
                    "WHERE user_key = :userKey ORDER BY period_start DESC, id DESC"
            )
            .bind("userKey", userKey)
            .map((row, metadata) ->
                new BudgetEnvelopeRow(
                    row.get("id", Long.class),
                    row.get("category", String.class),
                    instantOrNull(row.get("period_start", LocalDateTime.class)),
                    instantOrNull(row.get("period_end", LocalDateTime.class)),
                    row.get("amount", BigDecimal.class)
                )
            )
            .all();
    }

    public Mono<BudgetEnvelopeRow> insertEnvelope(
        String userKey,
        String category,
        Instant periodStart,
        Instant periodEnd,
        BigDecimal amount
    ) {
        return db
            .sql(
                "INSERT INTO budget_envelope (user_key, category, period_start, period_end, amount) " +
                    "VALUES (:userKey, :category, :periodStart, :periodEnd, :amount) " +
                    "RETURNING id, category, period_start, period_end, amount"
            )
            .bind("userKey", userKey)
            .bind("category", category)
            .bind("periodStart", utc(periodStart))
            .bind("periodEnd", utc(periodEnd))
            .bind("amount", amount)
            .map((row, metadata) ->
                new BudgetEnvelopeRow(
                    row.get("id", Long.class),
                    row.get("category", String.class),
                    instantOrNull(row.get("period_start", LocalDateTime.class)),
                    instantOrNull(row.get("period_end", LocalDateTime.class)),
                    row.get("amount", BigDecimal.class)
                )
            )
            .one();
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

    public record UserCardRow(Long id, Long cardProductId, String label) {}

    public record PreferenceSignalRow(
        Long id,
        String category,
        Long merchantId,
        String attribute,
        Double weight,
        Instant updatedAt
    ) {}

    public record BudgetEnvelopeRow(
        Long id,
        String category,
        Instant periodStart,
        Instant periodEnd,
        BigDecimal amount
    ) {}
}

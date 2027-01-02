package com.okta.developer.mfg.repository;

import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Raw R2DBC queries for the user-owned favourites ({@code favourite_offer}) and interests
 * ({@code offer_interest}) tables plus their suggestion lookups ({@code offer_window},
 * {@code eligibility_rule}, {@code user_card}, {@code card_product}). Timestamps are naive UTC wall clocks, so every
 * {@link Instant} is bound as a UTC {@link LocalDateTime} and read back through {@link ZoneOffset#UTC}.
 */
@Repository
public class MeFavouriteRepository {

    private static final String OFFER_COLUMNS =
        "o.id AS offer_id, o.title_en, o.title_ar, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar, " +
        "o.price, o.original_price, o.currency, o.deep_link, o.status, o.benefit_type, o.benefit_value";

    private final DatabaseClient db;

    public MeFavouriteRepository(DatabaseClient db) {
        this.db = db;
    }

    public Flux<FavouriteOfferRow> listFavourites(String userKey) {
        return db
            .sql(
                "SELECT f.id, f.offer_id, f.created_at, " +
                    OFFER_COLUMNS +
                    " FROM favourite_offer f" +
                    " JOIN offer o ON o.id = f.offer_id" +
                    " LEFT JOIN merchant m ON m.id = o.merchant_id" +
                    " WHERE f.user_key = :userKey" +
                    " ORDER BY f.created_at DESC, f.id DESC"
            )
            .bind("userKey", userKey)
            .map((row, metadata) -> favouriteRow(row))
            .all();
    }

    public Mono<FavouriteOfferRow> findFavourite(String userKey, Long offerId) {
        return db
            .sql(
                "SELECT f.id, f.offer_id, f.created_at, " +
                    OFFER_COLUMNS +
                    " FROM favourite_offer f" +
                    " JOIN offer o ON o.id = f.offer_id" +
                    " LEFT JOIN merchant m ON m.id = o.merchant_id" +
                    " WHERE f.user_key = :userKey AND f.offer_id = :offerId"
            )
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .map((row, metadata) -> favouriteRow(row))
            .one();
    }

    public Mono<Long> insertFavourite(String userKey, Long offerId, Instant now) {
        return db
            .sql(
                "INSERT INTO favourite_offer (user_key, offer_id, created_at) " +
                    "VALUES (:userKey, :offerId, :createdAt) " +
                    "ON CONFLICT (user_key, offer_id) DO UPDATE SET user_key = EXCLUDED.user_key " +
                    "RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .bind("createdAt", utc(now))
            .map((row, metadata) -> row.get("id", Long.class))
            .one();
    }

    public Mono<Boolean> removeFavourite(String userKey, Long offerId) {
        return db
            .sql("DELETE FROM favourite_offer WHERE user_key = :userKey AND offer_id = :offerId")
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated()
            .map(count -> count > 0);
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

    public Flux<OfferInterestRow> listInterests(String userKey) {
        return db
            .sql(
                "SELECT i.id, i.offer_id, i.target_price, i.target_date, i.created_at, i.updated_at, " +
                    OFFER_COLUMNS +
                    " FROM offer_interest i" +
                    " JOIN offer o ON o.id = i.offer_id" +
                    " LEFT JOIN merchant m ON m.id = o.merchant_id" +
                    " WHERE i.user_key = :userKey" +
                    " ORDER BY i.updated_at DESC, i.id DESC"
            )
            .bind("userKey", userKey)
            .map((row, metadata) -> interestRow(row))
            .all();
    }

    public Mono<OfferInterestRow> findInterest(String userKey, Long offerId) {
        return db
            .sql(
                "SELECT i.id, i.offer_id, i.target_price, i.target_date, i.created_at, i.updated_at, " +
                    OFFER_COLUMNS +
                    " FROM offer_interest i" +
                    " JOIN offer o ON o.id = i.offer_id" +
                    " LEFT JOIN merchant m ON m.id = o.merchant_id" +
                    " WHERE i.user_key = :userKey AND i.offer_id = :offerId"
            )
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .map((row, metadata) -> interestRow(row))
            .one();
    }

    public Mono<Long> upsertInterest(String userKey, Long offerId, BigDecimal targetPrice, LocalDate targetDate, Instant now) {
        LocalDateTime timestamp = utc(now);
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_interest (user_key, offer_id, target_price, target_date, created_at, updated_at) " +
                    "VALUES (:userKey, :offerId, :targetPrice, :targetDate, :createdAt, :updatedAt) " +
                    "ON CONFLICT (user_key, offer_id) DO UPDATE SET " +
                    "target_price = EXCLUDED.target_price, target_date = EXCLUDED.target_date, " +
                    "updated_at = EXCLUDED.updated_at " +
                    "RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .bind("createdAt", timestamp)
            .bind("updatedAt", timestamp);
        spec = bindNullable(spec, "targetPrice", targetPrice, BigDecimal.class);
        spec = bindNullable(spec, "targetDate", targetDate, LocalDate.class);
        return spec.map((row, metadata) -> row.get("id", Long.class)).one();
    }

    public Mono<Boolean> removeInterest(String userKey, Long offerId) {
        return db
            .sql("DELETE FROM offer_interest WHERE user_key = :userKey AND offer_id = :offerId")
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated()
            .map(count -> count > 0);
    }

    public Mono<LocalDate> nearestUpcomingWindowEnd(Long offerId, LocalDate today) {
        return db
            .sql(
                "SELECT MIN(valid_to::date) AS window_end FROM offer_window " +
                    "WHERE offer_id = :offerId AND valid_to IS NOT NULL AND valid_to >= :today " +
                    "HAVING MIN(valid_to::date) IS NOT NULL"
            )
            .bind("offerId", offerId)
            .bind("today", today)
            .map((row, metadata) -> row.get("window_end", LocalDate.class))
            .one();
    }

    public Mono<CardMatchRow> findBestCardMatch(String userKey, Long offerId) {
        return db
            .sql(
                "SELECT cp.id AS card_product_id, cp.issuer, cp.name, cp.network, cp.type, cp.tier, uc.label, " +
                    "CASE " +
                    "WHEN er.card_product_id = cp.id THEN 'EXACT_CARD' " +
                    "WHEN er.card_network IS NOT NULL AND lower(er.card_network) = lower(cp.network) THEN 'NETWORK_MATCH' " +
                    "WHEN er.card_type IS NOT NULL AND lower(er.card_type) = lower(cp.type) THEN 'TYPE_MATCH' " +
                    "ELSE 'ISSUER_MATCH' END AS match_kind " +
                    "FROM eligibility_rule er " +
                    "JOIN user_card uc ON uc.user_key = :userKey " +
                    "JOIN card_product cp ON cp.id = uc.card_product_id " +
                    "WHERE er.offer_id = :offerId AND er.kind = 'CARD' AND (" +
                    "er.card_product_id = cp.id " +
                    "OR (er.card_network IS NOT NULL AND lower(er.card_network) = lower(cp.network)) " +
                    "OR (er.card_type IS NOT NULL AND lower(er.card_type) = lower(cp.type)) " +
                    "OR (er.card_issuer IS NOT NULL AND lower(er.card_issuer) = lower(cp.issuer))) " +
                    "ORDER BY CASE " +
                    "WHEN er.card_product_id = cp.id THEN 1 " +
                    "WHEN er.card_network IS NOT NULL AND lower(er.card_network) = lower(cp.network) THEN 2 " +
                    "WHEN er.card_type IS NOT NULL AND lower(er.card_type) = lower(cp.type) THEN 3 " +
                    "WHEN er.card_issuer IS NOT NULL AND lower(er.card_issuer) = lower(cp.issuer) THEN 4 " +
                    "ELSE 5 END ASC, uc.id ASC " +
                    "LIMIT 1"
            )
            .bind("userKey", userKey)
            .bind("offerId", offerId)
            .map((row, metadata) ->
                new CardMatchRow(
                    row.get("card_product_id", Long.class),
                    row.get("issuer", String.class),
                    row.get("name", String.class),
                    row.get("network", String.class),
                    row.get("type", String.class),
                    row.get("tier", String.class),
                    row.get("label", String.class),
                    row.get("match_kind", String.class)
                )
            )
            .one();
    }

    private static FavouriteOfferRow favouriteRow(Row row) {
        return new FavouriteOfferRow(
            row.get("id", Long.class),
            row.get("offer_id", Long.class),
            instantOrNull(row.get("created_at", LocalDateTime.class)),
            offerCardRow(row)
        );
    }

    private static OfferInterestRow interestRow(Row row) {
        return new OfferInterestRow(
            row.get("id", Long.class),
            row.get("offer_id", Long.class),
            row.get("target_price", BigDecimal.class),
            row.get("target_date", LocalDate.class),
            instantOrNull(row.get("created_at", LocalDateTime.class)),
            instantOrNull(row.get("updated_at", LocalDateTime.class)),
            offerCardRow(row)
        );
    }

    private static OfferCardRow offerCardRow(Row row) {
        return new OfferCardRow(
            row.get("offer_id", Long.class),
            row.get("title_en", String.class),
            row.get("title_ar", String.class),
            row.get("merchant_name_en", String.class),
            row.get("merchant_name_ar", String.class),
            row.get("price", BigDecimal.class),
            row.get("original_price", BigDecimal.class),
            row.get("currency", String.class),
            row.get("deep_link", String.class),
            row.get("status", String.class),
            row.get("benefit_type", String.class),
            row.get("benefit_value", BigDecimal.class)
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

    public record FavouriteOfferRow(Long id, Long offerId, Instant createdAt, OfferCardRow offer) {}

    public record OfferCardRow(
        Long id,
        String titleEn,
        String titleAr,
        String merchantNameEn,
        String merchantNameAr,
        BigDecimal price,
        BigDecimal originalPrice,
        String currency,
        String deepLink,
        String status,
        String benefitType,
        BigDecimal benefitValue
    ) {}

    public record OfferInterestRow(
        Long id,
        Long offerId,
        BigDecimal targetPrice,
        LocalDate targetDate,
        Instant createdAt,
        Instant updatedAt,
        OfferCardRow offer
    ) {}

    public record CardMatchRow(
        Long cardProductId,
        String issuer,
        String name,
        String network,
        String type,
        String tier,
        String label,
        String matchKind
    ) {}
}

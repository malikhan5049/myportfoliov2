package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Raw R2DBC queries for the calendar month view: servable offers with at least one window overlapping the month,
 * and the windows of those offers.
 *
 * <p>The spatial, freshness and card-matching predicates mirror {@link BranchSpatialRepository}:
 *
 * <ul>
 *   <li>the bounding-box prefilter is character-for-character the GiST index expression
 *       {@code ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) && ST_MakeEnvelope(...)} and
 *       {@code ST_DWithin} is the exact metre radius with {@code ::geography};</li>
 *   <li>only {@code ACTIVE} {@code CORE} offers whose {@code last_verified_at} is within the freshness TTL are
 *       returned;</li>
 *   <li>an {@code ONLINE} offer is included without distance; a branch offer resolves through its own branch when
 *       {@code branch_id} is set, otherwise through any of its merchant's branches inside the radius;</li>
 *   <li>with card products, offers without any eligibility rule and offers with a {@code NONE} rule stay visible,
 *       and a {@code CARD} rule matches by exact product id or by D22 scoped issuer/network/type matching.</li>
 * </ul>
 *
 * <p>The month overlap predicate treats {@code valid_from}/{@code valid_to} as naive UTC wall clocks and keeps a
 * window when {@code (valid_from IS NULL OR valid_from < :to_date) AND (valid_to IS NULL OR valid_to > :from_date)}.
 * Results are ordered by distance with nulls last, then offer id.
 */
@Repository
public class CalendarRepository {

    private static final String PRIMARY_RULE_JOIN = """
    LEFT JOIN LATERAL (
        SELECT er.text_en, er.text_ar
        FROM eligibility_rule er
        WHERE er.offer_id = o.id
        ORDER BY CASE er.kind WHEN 'CARD' THEN 0 WHEN 'PROGRAMME' THEN 1 ELSE 2 END, er.id
        LIMIT 1
    ) pe ON TRUE
    """;

    /**
     * Card filter for the calendar: offers with no rule or with a {@code NONE} rule stay visible, plus offers with a
     * {@code CARD} rule that matches one of the caller's card products exactly or through the D22 scoped match.
     */
    private static final String CARD_FILTER = """
      AND (
            NOT EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id)
            OR EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.kind = 'NONE')
            OR EXISTS (
                  SELECT 1
                  FROM eligibility_rule er
                  JOIN card_product cp ON cp.id = ANY(string_to_array(:card_ids, ',')::bigint[])
                  WHERE er.offer_id = o.id
                    AND er.kind = 'CARD'
                    AND (
                          er.card_product_id = cp.id
                          OR (
                                er.card_product_id IS NULL
                                AND (er.card_issuer IS NOT NULL OR er.card_network IS NOT NULL OR er.card_type IS NOT NULL)
                                AND (
                                      er.card_issuer IS NULL
                                      OR EXISTS (
                                           SELECT 1 FROM unnest(string_to_array(er.card_issuer, '|')) AS t(tok)
                                           WHERE lower(trim(t.tok)) = lower(trim(cp.issuer))
                                         )
                                    )
                                AND (
                                      er.card_network IS NULL
                                      OR EXISTS (
                                           SELECT 1 FROM unnest(string_to_array(er.card_network, '|')) AS t(tok)
                                           WHERE lower(trim(t.tok)) = lower(trim(cp.network))
                                         )
                                    )
                                AND (
                                      er.card_type IS NULL
                                      OR EXISTS (
                                           SELECT 1 FROM unnest(string_to_array(er.card_type, '|')) AS t(tok)
                                           WHERE lower(trim(t.tok)) = lower(trim(cp.type))
                                         )
                                    )
                              )
                        )
                )
          )
    """;

    private static final String OFFERS_TEMPLATE = """
    WITH near_branch AS (
        SELECT b.id AS branch_id,
               b.merchant_id,
               b.city,
               ST_Distance(
                   ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
                   ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography
               ) AS distance_m
        FROM branch b
        WHERE ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)
              && ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)
          AND ST_DWithin(
                  ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
                  ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
                  :radius_m
              )
    )
    SELECT o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
           o.category, o.channel, o.price, o.original_price, o.currency,
           m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
           nb.city AS branch_city,
           pe.text_en AS eligibility_text_en, pe.text_ar AS eligibility_text_ar,
           o.source_url, o.last_verified_at, o.confidence,
           nb.branch_id, nb.distance_m
    FROM offer o
    JOIN merchant m ON m.id = o.merchant_id
    LEFT JOIN LATERAL (
        SELECT b.branch_id, b.city, b.distance_m
        FROM near_branch b
        WHERE b.merchant_id = o.merchant_id
          AND (o.branch_id IS NULL OR o.branch_id = b.branch_id)
        ORDER BY b.distance_m, b.branch_id
        LIMIT 1
    ) nb ON o.channel <> 'ONLINE'
    %s
    WHERE o.status = 'ACTIVE'
      AND o.dataset_tier = 'CORE'
      AND (
            o.channel = 'ONLINE'
            OR nb.branch_id IS NOT NULL
          )
      AND EXISTS (
            SELECT 1 FROM offer_window w
            WHERE w.offer_id = o.id
              AND (w.valid_from IS NULL OR w.valid_from < :to_date)
              AND (w.valid_to IS NULL OR w.valid_to > :from_date)
          )
      %s
      %s
    ORDER BY nb.distance_m NULLS LAST, o.id
    """;

    private static final String WINDOWS_SQL = """
    SELECT offer_id, id, valid_from::date AS valid_from, valid_to::date AS valid_to,
           days_of_week, start_time, end_time, timezone
    FROM offer_window
    WHERE offer_id = ANY(string_to_array(:offer_ids, ',')::bigint[])
    ORDER BY offer_id, id
    """;

    private final DatabaseClient db;

    public CalendarRepository(DatabaseClient db) {
        this.db = db;
    }

    public Flux<CalendarOfferRow> findOffers(CalendarQuery query, int freshnessTtlDays) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        List<Long> cardIds = query.cardProductIds().stream().filter(Objects::nonNull).toList();
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                OFFERS_TEMPLATE.formatted(PRIMARY_RULE_JOIN, BranchSpatialRepository.FRESHNESS_FILTER, cardIds.isEmpty() ? "" : CARD_FILTER)
            )
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("from_date", query.fromDate().atStartOfDay())
            .bind("to_date", query.toDate().atStartOfDay())
            .bind("freshness_ttl_days", freshnessTtlDays);
        if (!cardIds.isEmpty()) {
            spec = spec.bind("card_ids", cardIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
        }
        return spec.map((row, metadata) -> offerRow(row)).all();
    }

    public Flux<CalendarWindowRow> findWindows(List<Long> offerIds) {
        if (offerIds == null || offerIds.isEmpty()) {
            return Flux.empty();
        }
        String ids = offerIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return db
            .sql(WINDOWS_SQL)
            .bind("offer_ids", ids)
            .map((row, metadata) -> windowRow(row))
            .all();
    }

    private static CalendarOfferRow offerRow(Row row) {
        String category = row.get("category", String.class);
        String channel = row.get("channel", String.class);
        String confidence = row.get("confidence", String.class);
        LocalDateTime verifiedAt = row.get("last_verified_at", LocalDateTime.class);
        return new CalendarOfferRow(
            row.get("id", Long.class),
            row.get("offer_key", String.class),
            row.get("title_en", String.class),
            row.get("title_ar", String.class),
            row.get("summary_en", String.class),
            row.get("summary_ar", String.class),
            category == null ? null : OfferCategory.valueOf(category),
            channel == null ? null : OfferChannel.valueOf(channel),
            row.get("price", BigDecimal.class),
            row.get("original_price", BigDecimal.class),
            row.get("currency", String.class),
            row.get("merchant_name_en", String.class),
            row.get("merchant_name_ar", String.class),
            row.get("branch_city", String.class),
            row.get("eligibility_text_en", String.class),
            row.get("eligibility_text_ar", String.class),
            row.get("source_url", String.class),
            verifiedAt == null ? null : verifiedAt.toInstant(ZoneOffset.UTC),
            confidence == null ? null : OfferConfidence.valueOf(confidence),
            row.get("branch_id", Long.class),
            row.get("distance_m", Double.class)
        );
    }

    private static CalendarWindowRow windowRow(Row row) {
        return new CalendarWindowRow(
            row.get("offer_id", Long.class),
            row.get("id", Long.class),
            row.get("valid_from", LocalDate.class),
            row.get("valid_to", LocalDate.class),
            row.get("days_of_week", String.class),
            row.get("start_time", LocalTime.class),
            row.get("end_time", LocalTime.class),
            row.get("timezone", String.class)
        );
    }
}

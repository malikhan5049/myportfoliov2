package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * The spatial side of the offer search: a bounding-box prefilter on {@code branch}, an exact metre radius with
 * {@code ST_DWithin}, then offer resolution through the merchant's branches. These are the legacy group queries used
 * when matching is off: every active, fresh, unexpired offer with a source URL is servable regardless of dataset tier
 * or eligibility kind, while channel keeps the group shape (branch-nearby, online, city-scoped non-online) and the
 * market restriction is applied to every group.
 *
 * <p>Three properties of the SQL are load-bearing and must not be "tidied":
 *
 * <ol>
 *   <li>The prefilter writes {@code ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) && ST_MakeEnvelope(...)},
 *       character-for-character the expression the GiST index in
 *       {@code 20261214090100_added_branch_location_gist.xml} is built on. A cast to {@code ::geography}, a swapped
 *       argument order or a missing {@code ST_SetSRID} makes the planner ignore the index, and the index becomes
 *       dead weight the schema test cannot catch on its own.</li>
 *   <li>{@code ::geography} appears only in the {@code ST_DWithin}/{@code ST_Distance} terms. Without it those
 *       functions measure degrees, where one "unit" is about 111 km, and the radius filter returns everything.</li>
 *   <li>{@code offer_window.valid_from}/{@code valid_to} are {@code timestamp without time zone} columns holding
 *       the UTC wall clock, so the expiry predicate compares them against {@code now() AT TIME ZONE 'UTC'}. An
 *       unqualified {@code now()} would shift by the host's offset and pass only on a UTC host.</li>
 * </ol>
 *
 * <p>Resolution is the rule that separates a correct result from a plausible one: an offer with a {@code branch_id}
 * matches only that branch, while a merchant-wide offer ({@code branch_id IS NULL}) matches any of its merchant's
 * branches inside the radius. Joining by {@code merchant_id} alone would place a branch-specific offer through a
 * sibling branch it does not belong to.
 *
 * <p>Card-product filtering implements D22: a rule matches a selected product by exact {@code card_product_id},
 * or - when the rule has no product link but at least one scope field - by AND across the rule's non-null scope
 * fields, each field a case-insensitive pipe-list OR. An unscoped CARD rule matches no my-cards filter.
 */
@Repository
public class BranchSpatialRepository {

    private static final String KIND_FILTER =
        "\n  AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.kind = :eligibility_kind)";

    /** Exact card_product_id OR D22 scoped match against one of the selected card products. */
    private static final String CARD_IDS_FILTER = """
        
          AND EXISTS (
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
        """;

    private static final String CATEGORY_FILTER =
        "\n  AND o.category = ANY(string_to_array(:categories, ','))";

    private static final String Q_FILTER = """
        
          AND (
                lower(o.title_en) LIKE :q_pattern ESCAPE '\\'
                OR lower(coalesce(o.title_ar, '')) LIKE :q_pattern ESCAPE '\\'
                OR lower(coalesce(o.summary_en, '')) LIKE :q_pattern ESCAPE '\\'
                OR lower(coalesce(o.summary_ar, '')) LIKE :q_pattern ESCAPE '\\'
                OR lower(coalesce(m.name_en, '')) LIKE :q_pattern ESCAPE '\\'
                OR lower(coalesce(m.name_ar, '')) LIKE :q_pattern ESCAPE '\\'
              )
        """;

    /**
     * Shared window block: no window at all means always valid, otherwise at least one window must be current -
     * started and not yet ended. A window with a future {@code valid_from} is stored but not yet servable, so both
     * bounds are consulted; checking {@code valid_to} alone would serve a 2027 offer today.
     *
     * <p>Package-private so the offer-detail and candidate repositories apply character-for-character the same
     * expiry semantics.
     */
    static final String EXPIRY_FILTER = """
          AND (
                NOT EXISTS (SELECT 1 FROM offer_window w WHERE w.offer_id = o.id)
                OR EXISTS (
                     SELECT 1 FROM offer_window w
                     WHERE w.offer_id = o.id
                       AND (w.valid_from IS NULL OR w.valid_from <= (now() AT TIME ZONE 'UTC'))
                       AND (w.valid_to IS NULL OR w.valid_to >= (now() AT TIME ZONE 'UTC'))
                   )
              )""";

    /**
     * Read-time freshness guard: the observation time ({@code last_observed_at}, with legacy rows falling back to
     * {@code last_verified_at}) is a naive UTC wall clock, so compare against
     * {@code now() AT TIME ZONE 'UTC'} minus the configured TTL in days. Package-private so the offer-detail and
     * candidate repositories apply character-for-character the same freshness semantics as the search.
     */
    static final String FRESHNESS_FILTER =
        "AND COALESCE(o.last_observed_at, o.last_verified_at) >= (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))";

    /**
     * Explicit market gate applied to every group: a {@code GLOBAL} (or missing) scope is visible in every market,
     * a {@code GCC} scope only when the query centre resolved to a GCC country, and a {@code COUNTRY} scope only
     * when the resolved country matches. An unresolved country (empty string) therefore sees only {@code GLOBAL}
     * offers.
     */
    private static final String MARKET_FILTER = """

          AND (
                o.market_scope IS NULL
                OR o.market_scope = 'GLOBAL'
                OR (o.market_scope = 'GCC' AND :country IN ('SA', 'AE', 'KW', 'QA', 'BH', 'OM'))
                OR (o.market_scope = 'COUNTRY' AND o.country_code = :country)
              )""";

    private static final String PRIMARY_RULE_JOIN = """
        LEFT JOIN LATERAL (
            SELECT er.kind, er.text_en, er.text_ar
            FROM eligibility_rule er
            WHERE er.offer_id = o.id
            ORDER BY CASE er.kind WHEN 'CARD' THEN 0 WHEN 'PROGRAMME' THEN 1 ELSE 2 END, er.id
            LIMIT 1
        ) pe ON TRUE
        LEFT JOIN LATERAL (
            SELECT MIN(w.valid_from)::date AS valid_from, MAX(w.valid_to)::date AS valid_to
            FROM offer_window w
            WHERE w.offer_id = o.id
        ) wr ON TRUE
        """;

    private static final String NEARBY_SQL = """
        WITH near_branch AS (
            SELECT b.id AS branch_id,
                   b.merchant_id,
                   b.address_en,
                   b.city,
                   b.latitude,
                   b.longitude,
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
        ),
        nearest AS (
            SELECT DISTINCT ON (o.id)
                   o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
                   o.category, o.channel, o.condition, o.price, o.original_price, o.currency,
                   o.flyer_url, o.flyer_pages,
                   o.source_url, o.last_verified_at, o.last_observed_at, o.confidence, o.deep_link,
                   o.promo_code, o.benefit_type, o.benefit_value, o.country_code, o.market_scope, o.city_key,
                   o.source_name, o.source_license, o.source_attribution_url, o.source_priority, o.source_id,
                   o.affiliate_program,
                   (o.affiliate_disclosure OR (o.affiliate_program IS NOT NULL AND btrim(o.affiliate_program) <> '') OR o.source_tier = 'AFFILIATE') AS affiliate_disclosure,
                   COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key,
                   m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
                   nb.branch_id, nb.address_en AS branch_address_en, nb.city AS branch_city,
                   nb.distance_m,
                   nb.latitude AS branch_latitude, nb.longitude AS branch_longitude,
                   pe.kind AS eligibility_kind, pe.text_en AS eligibility_text_en, pe.text_ar AS eligibility_text_ar,
                   wr.valid_from, wr.valid_to
            FROM near_branch nb
            JOIN offer o
              ON o.merchant_id = nb.merchant_id
             AND (o.branch_id IS NULL OR o.branch_id = nb.branch_id)
            JOIN merchant m ON m.id = o.merchant_id
            %s
            WHERE o.status = 'ACTIVE'
              AND o.source_url IS NOT NULL
              AND o.channel <> 'ONLINE'
            %s
            %s
            %s
            %s
            ORDER BY o.id, nb.distance_m
        )
        SELECT * FROM nearest
        ORDER BY distance_m, id
        LIMIT :limit
        """;

    private static final String ONLINE_SQL = """
        SELECT
               o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
               o.category, o.channel, o.condition, o.price, o.original_price, o.currency,
               o.flyer_url, o.flyer_pages,
               o.source_url, o.last_verified_at, o.last_observed_at, o.confidence, o.deep_link,
               o.promo_code, o.benefit_type, o.benefit_value, o.country_code, o.market_scope, o.city_key,
               o.source_name, o.source_license, o.source_attribution_url, o.source_priority, o.source_id,
               o.affiliate_program,
               (o.affiliate_disclosure OR (o.affiliate_program IS NOT NULL AND btrim(o.affiliate_program) <> '') OR o.source_tier = 'AFFILIATE') AS affiliate_disclosure,
               COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key,
               m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
               NULL::bigint AS branch_id, NULL::text AS branch_address_en, NULL::text AS branch_city,
               NULL::double precision AS distance_m,
               NULL::double precision AS branch_latitude, NULL::double precision AS branch_longitude,
               pe.kind AS eligibility_kind, pe.text_en AS eligibility_text_en, pe.text_ar AS eligibility_text_ar,
               wr.valid_from, wr.valid_to
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND o.channel = 'ONLINE'
        %s
        %s
        %s
        %s
        ORDER BY o.last_verified_at DESC, o.id
        LIMIT :limit
        """;

    /**
     * City-scoped fallback: a branch-less in-store offer tagged with a {@code city_key} within the query radius is
     * served to a nearby user even though it has no branch row to measure distance from. Proximity-gated and
     * market-gated like every other group.
     */
    private static final String CITY_SCOPED_SQL = """
        SELECT
               o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
               o.category, o.channel, o.condition, o.price, o.original_price, o.currency,
               o.flyer_url, o.flyer_pages,
               o.source_url, o.last_verified_at, o.last_observed_at, o.confidence, o.deep_link,
               o.promo_code, o.benefit_type, o.benefit_value, o.country_code, o.market_scope, o.city_key,
               o.source_name, o.source_license, o.source_attribution_url, o.source_priority, o.source_id,
               o.affiliate_program,
               (o.affiliate_disclosure OR (o.affiliate_program IS NOT NULL AND btrim(o.affiliate_program) <> '') OR o.source_tier = 'AFFILIATE') AS affiliate_disclosure,
               COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key,
               m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
               NULL::bigint AS branch_id, NULL::text AS branch_address_en, NULL::text AS branch_city,
               NULL::double precision AS distance_m,
               NULL::double precision AS branch_latitude, NULL::double precision AS branch_longitude,
               pe.kind AS eligibility_kind, pe.text_en AS eligibility_text_en, pe.text_ar AS eligibility_text_ar,
               wr.valid_from, wr.valid_to
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND o.channel <> 'ONLINE'
          AND o.branch_id IS NULL
          AND o.city_key = ANY(string_to_array(:city_keys, ','))
        %s
        %s
        %s
        %s
        ORDER BY o.id
        LIMIT :limit
        """;

    private final DatabaseClient db;

    public BranchSpatialRepository(R2dbcEntityTemplate template) {
        this.db = template.getDatabaseClient();
    }

    public Flux<OfferSummary> findNearby(NearbyQuery query, int freshnessTtlDays) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                NEARBY_SQL.formatted(
                    PRIMARY_RULE_JOIN,
                    EXPIRY_FILTER,
                    MARKET_FILTER,
                    filters(query),
                    FRESHNESS_FILTER
                )
            )
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("country", query.countryCode())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("limit", query.limit());
        spec = bindFilters(spec, query);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    public Flux<OfferSummary> findOnline(NearbyQuery query, int freshnessTtlDays) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                ONLINE_SQL.formatted(
                    PRIMARY_RULE_JOIN,
                    EXPIRY_FILTER,
                    MARKET_FILTER,
                    filters(query),
                    FRESHNESS_FILTER
                )
            )
            .bind("country", query.countryCode())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("limit", query.limit());
        spec = bindFilters(spec, query);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    public Flux<OfferSummary> findCityScoped(NearbyQuery query, int freshnessTtlDays) {
        if (query.cityKeys().isEmpty()) {
            return Flux.empty();
        }
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                CITY_SCOPED_SQL.formatted(
                    PRIMARY_RULE_JOIN,
                    EXPIRY_FILTER,
                    MARKET_FILTER,
                    filters(query),
                    FRESHNESS_FILTER
                )
            )
            .bind("city_keys", String.join(",", query.cityKeys()))
            .bind("country", query.countryCode())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("limit", query.limit());
        spec = bindFilters(spec, query);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    /**
     * Appends the fixed filter fragments that apply to this query. The fragments are constants, never built from a
     * parameter value, and an absent filter contributes no fragment at all.
     */
    private static String filters(NearbyQuery query) {
        StringBuilder sql = new StringBuilder();
        if (query.eligibilityKind() != null) {
            sql.append(KIND_FILTER);
        }
        if (!query.effectiveCardProductIds().isEmpty()) {
            sql.append(CARD_IDS_FILTER);
        }
        if (!query.categories().isEmpty()) {
            sql.append(CATEGORY_FILTER);
        }
        if (query.q() != null) {
            sql.append(Q_FILTER);
        }
        return sql.toString();
    }

    private static DatabaseClient.GenericExecuteSpec bindFilters(
        DatabaseClient.GenericExecuteSpec spec,
        NearbyQuery query
    ) {
        DatabaseClient.GenericExecuteSpec result = spec;
        if (query.eligibilityKind() != null) {
            result = result.bind("eligibility_kind", query.eligibilityKind().name());
        }
        List<Long> cardIds = query.effectiveCardProductIds();
        if (!cardIds.isEmpty()) {
            result = result.bind(
                "card_ids",
                cardIds.stream().map(String::valueOf).collect(Collectors.joining(","))
            );
        }
        if (!query.categories().isEmpty()) {
            result = result.bind(
                "categories",
                query.categories().stream().map(OfferCategory::name).collect(Collectors.joining(","))
            );
        }
        if (query.q() != null) {
            result = result.bind("q_pattern", "%" + escapeLike(query.q().toLowerCase(Locale.ROOT)) + "%");
        }
        return result;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static OfferSummary summary(Row row) {
        String category = row.get("category", String.class);
        String channel = row.get("channel", String.class);
        String condition = row.get("condition", String.class);
        String confidence = row.get("confidence", String.class);
        String eligibilityKind = row.get("eligibility_kind", String.class);
        String benefitType = row.get("benefit_type", String.class);
        LocalDateTime verifiedAt = row.get("last_verified_at", LocalDateTime.class);
        LocalDateTime observedAt = row.get("last_observed_at", LocalDateTime.class);
        return new OfferSummary(
            row.get("id", Long.class),
            row.get("offer_key", String.class),
            row.get("title_en", String.class),
            row.get("title_ar", String.class),
            row.get("summary_en", String.class),
            row.get("summary_ar", String.class),
            category == null ? null : OfferCategory.valueOf(category),
            channel == null ? null : OfferChannel.valueOf(channel),
            condition == null ? null : OfferCondition.valueOf(condition),
            row.get("price", BigDecimal.class),
            row.get("original_price", BigDecimal.class),
            row.get("currency", String.class),
            row.get("flyer_url", String.class),
            row.get("flyer_pages", Integer.class),
            row.get("merchant_slug", String.class),
            row.get("merchant_name_en", String.class),
            row.get("merchant_name_ar", String.class),
            row.get("branch_id", Long.class),
            row.get("branch_address_en", String.class),
            row.get("branch_city", String.class),
            row.get("distance_m", Double.class),
            row.get("source_url", String.class),
            verifiedAt == null ? null : verifiedAt.toInstant(ZoneOffset.UTC),
            confidence == null ? null : OfferConfidence.valueOf(confidence),
            row.get("deep_link", String.class),
            eligibilityKind == null ? null : EligibilityKind.valueOf(eligibilityKind),
            row.get("eligibility_text_en", String.class),
            row.get("eligibility_text_ar", String.class),
            row.get("valid_from", LocalDate.class),
            row.get("valid_to", LocalDate.class),
            row.get("branch_latitude", Double.class),
            row.get("branch_longitude", Double.class),
            row.get("promo_code", String.class),
            benefitType == null || benefitType.isBlank() ? null : OfferBenefitType.valueOf(benefitType.trim()),
            row.get("benefit_value", BigDecimal.class),
            row.get("country_code", String.class),
            row.get("market_scope", String.class),
            row.get("city_key", String.class),
            row.get("source_name", String.class),
            row.get("source_license", String.class),
            row.get("source_attribution_url", String.class),
            row.get("source_priority", Integer.class),
            row.get("dedupe_key", String.class),
            observedAt == null ? null : observedAt.toInstant(ZoneOffset.UTC),
            row.get("source_id", String.class),
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            "NONE",
            row.get("affiliate_program", String.class),
            Boolean.TRUE.equals(row.get("affiliate_disclosure", Boolean.class))
        );
    }
}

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
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Candidate query for the ranked offer pipeline: every active, fresh, unexpired offer with a source URL is a
 * candidate regardless of dataset tier, channel, category or eligibility kind, unless an explicit market restriction
 * or branch restriction excludes it.
 *
 * <p>Branch anchoring uses a lateral nearest branch of the same merchant inside the query radius. A branch-specific
 * offer ({@code offer.branch_id IS NOT NULL}) only matches that exact branch, so a sibling branch of the same brand
 * inside the radius cannot satisfy a branch-specific offer that belongs to a branch outside it. A merchant-wide or
 * branchless offer resolves through the nearest merchant branch inside the radius, or carries null branch fields when
 * none is in range.
 *
 * <p>{@code categoryCodes}, {@code offerTypeCodes} and {@code brandKeys} are accepted on the query but ignored here
 * until the taxonomy tables and filters land in later tasks.
 */
@Repository
public class OfferCandidateRepository {

    private static final String KIND_FILTER =
        "\n  AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.kind = :eligibility_kind)";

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

    private static final String CATEGORY_CODES_FILTER = """

      AND EXISTS (
            SELECT 1
            FROM offer_taxonomy_term ott
            WHERE ott.offer_id = o.id
              AND ott.term_code = ANY(string_to_array(:category_codes, ','))
          )
        """;

    private static final String OFFER_TYPE_CODES_FILTER = """

      AND EXISTS (
            SELECT 1
            FROM offer_taxonomy_term ott
            WHERE ott.offer_id = o.id
              AND ott.term_code = ANY(string_to_array(:offer_type_codes, ','))
          )
        """;

    private static final String MERCHANT_IDS_FILTER =
        "\n  AND o.merchant_id = ANY(string_to_array(:merchant_ids, ',')::bigint[])";

    private static final String MIN_PRICE_FILTER = "\n  AND o.price >= :min_price";

    private static final String MAX_PRICE_FILTER = "\n  AND o.price <= :max_price";

    private static final String BRAND_KEYS_FILTER = """

        AND (
              EXISTS (
                  SELECT 1
                  FROM offer_brand ob
                  WHERE ob.offer_id = o.id
                    AND ob.brand_key = ANY(string_to_array(:brand_keys, ','))
              )
              OR EXISTS (
                  SELECT 1
                  FROM merchant mb
                  WHERE mb.id = o.merchant_id
                    AND mb.brand_key = ANY(string_to_array(:brand_keys, ','))
              )
            )
        """;

    private static final String ISSUERS_FILTER = """
        
          AND EXISTS (
                SELECT 1
                FROM eligibility_rule er
                LEFT JOIN card_product cp ON cp.id = er.card_product_id
                WHERE er.offer_id = o.id
                  AND er.kind = 'CARD'
                  AND (
                        (
                              er.card_issuer IS NOT NULL
                              AND EXISTS (
                                    SELECT 1
                                    FROM unnest(string_to_array(er.card_issuer, '|')) AS t(tok)
                                    JOIN unnest(string_to_array(:issuers, ',')) AS q(tok)
                                      ON lower(trim(t.tok)) = lower(trim(q.tok))
                              )
                        )
                        OR (
                              cp.issuer IS NOT NULL
                              AND EXISTS (
                                    SELECT 1
                                    FROM unnest(string_to_array(:issuers, ',')) AS q(tok)
                                    WHERE lower(trim(q.tok)) = lower(trim(cp.issuer))
                              )
                        )
                  )
              )
        """;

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

    private static final String NEAREST_BRANCH = """
        LEFT JOIN LATERAL (
            SELECT b.id AS branch_id,
                   b.address_en AS branch_address_en,
                   b.city AS branch_city,
                   b.latitude AS branch_latitude,
                   b.longitude AS branch_longitude,
                   ST_Distance(
                       ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
                       ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography
                   ) AS distance_m
            FROM branch b
            WHERE b.merchant_id = o.merchant_id
              AND ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)
                  && ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)
              AND ST_DWithin(
                      ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
                      ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
                      :radius_m
                  )
              AND (o.branch_id IS NULL OR b.id = o.branch_id)
            ORDER BY distance_m
            LIMIT 1
        ) nb ON TRUE
        """;

    private static final String CANDIDATE_SQL = """
        SELECT
               o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
               o.category, o.channel, o.condition, o.price, o.original_price, o.currency,
               o.flyer_url, o.flyer_pages,
               o.source_url, o.last_verified_at, o.last_observed_at, o.confidence, o.deep_link,
               o.promo_code, o.benefit_type, o.benefit_value, o.country_code, o.market_scope, o.city_key,
               o.source_name, o.source_license, o.source_attribution_url, o.source_priority, o.source_id,
               COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key,
               m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
               %s, nb.branch_address_en, nb.branch_city,
               nb.distance_m,
               nb.branch_latitude, nb.branch_longitude,
               pe.kind AS eligibility_kind, pe.text_en AS eligibility_text_en, pe.text_ar AS eligibility_text_ar,
               wr.valid_from, wr.valid_to
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        %s
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
          %s
          %s
          %s
          %s
        ORDER BY nb.distance_m NULLS LAST, COALESCE(o.last_observed_at, o.last_verified_at) DESC NULLS LAST, o.id
        LIMIT :max_candidates
        """;

    /**
     * The serving dedupe identity, matching {@code OfferRankingService.servingDedupeKey}: the trimmed stored key when
     * present, otherwise a source-and-offer-id fallback unique to the row.
     */
    private static final String DEDUPE_KEY_EXPR =
        "COALESCE(NULLIF(TRIM(COALESCE(o.dedupe_key_v2, o.dedupe_key)), ''), " +
        "'source:' || COALESCE(o.source_id, 'null') || ':id:' || o.id::text)";

    /**
     * Uncapped count for the legacy flow (matching flag off): the legacy flow deduplicates the full candidate stream
     * first (picking the winner per serving dedupe key under {@code RANK_ORDER}) and then filters the winners by
     * eligibility, so the count mirrors that order. No limit or offset is applied.
     */
    private static final String LEGACY_COUNT_SQL = """
        SELECT COUNT(*) AS total
        FROM (
            SELECT DISTINCT ON (%s)
                   o.channel = 'ONLINE' AS is_online,
                   nb.branch_id AS branch_id,
                   o.city_key AS city_key
            FROM offer o
            JOIN merchant m ON m.id = o.merchant_id
            %s
            WHERE o.status = 'ACTIVE'
              AND o.source_url IS NOT NULL
              AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
              %s
              %s
              %s
              %s
            ORDER BY %s,
                     COALESCE(o.source_priority, 100) ASC,
                     o.last_verified_at DESC NULLS LAST,
                     nb.distance_m ASC NULLS LAST,
                     o.id ASC NULLS LAST
        ) winners
        WHERE winners.is_online OR winners.branch_id IS NOT NULL%s
        """;

    /**
     * Uncapped count for the matching flow (matching flag on): the matching flow evaluates eligibility first and then
     * deduplicates by serving dedupe key, so the count is the number of distinct dedupe keys among eligible rows. A
     * non-null {@code city_key} is eligible only when it is one of the resolved in-city keys bound by the service.
     */
    private static final String MATCHING_COUNT_SQL = """
        SELECT COUNT(DISTINCT %s) AS total
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
          %s
          %s
          %s
          %s
          %s
        """;

    /** Distinct non-blank city keys among the matching-flow candidate rows, used to resolve city eligibility. */
    private static final String MATCHING_CITY_KEYS_SQL = """
        SELECT DISTINCT o.city_key AS city_key
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
          AND o.city_key IS NOT NULL
          AND o.city_key <> ''
          %s
          %s
          %s
          %s
        ORDER BY o.city_key
        """;

    private static final String DOMAIN_FACET_SQL = """
        WITH RECURSIVE domain_terms AS (
            SELECT ott.offer_id, ott.term_code AS code
            FROM offer_taxonomy_term ott
            JOIN taxonomy_term t ON t.code = ott.term_code AND t.dimension = 'DOMAIN'
            UNION
            SELECT dt.offer_id, p.code
            FROM domain_terms dt
            JOIN taxonomy_term child ON child.code = dt.code
            JOIN taxonomy_term p ON p.code = child.parent_code
        )
        SELECT dt.code AS code, COUNT(DISTINCT dt.offer_id) AS offer_count
        FROM domain_terms dt
        JOIN offer o ON o.id = dt.offer_id
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
          %s
          %s
          %s
          %s
        GROUP BY dt.code
        """;

    private static final String OFFER_TYPE_FACET_SQL = """
        SELECT t.code AS code, COUNT(DISTINCT ott.offer_id) AS offer_count
        FROM offer_taxonomy_term ott
        JOIN taxonomy_term t ON t.code = ott.term_code AND t.dimension = 'OFFER_TYPE'
        JOIN offer o ON o.id = ott.offer_id
        JOIN merchant m ON m.id = o.merchant_id
        %s
        WHERE o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
          AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)
          %s
          %s
          %s
          %s
        GROUP BY t.code
        """;

    private final DatabaseClient db;

    public OfferCandidateRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Returns up to {@code maxCandidates} servable candidates for {@code query}. The query's taxonomy fields
     * ({@code categoryCodes}, {@code offerTypeCodes}, {@code brandKeys}) and offset are accepted but not applied in
     * this task.
     */
    public Flux<OfferSummary> findCandidates(NearbyQuery query, int freshnessTtlDays, int maxCandidates) {
        // Legacy grouping uses the lateral-resolved nearest branch (nb.branch_id) for branch-nearby rows.
        return candidateQuery(query, freshnessTtlDays, maxCandidates, "nb.branch_id");
    }

    /**
     * Matching-flow candidate read: identical SQL and filters to {@link #findCandidates}, except {@code branch_id}
     * is the offer's own explicit {@code offer.branch_id} rather than the lateral-resolved nearest merchant branch.
     * A merchant-wide or branchless offer therefore carries a null branch and is evaluated by brand/product/website/
     * category matching instead of being mistaken for an explicit branch restriction.
     */
    public Flux<OfferSummary> findMatchingCandidates(NearbyQuery query, int freshnessTtlDays, int maxCandidates) {
        return candidateQuery(query, freshnessTtlDays, maxCandidates, "o.branch_id AS branch_id");
    }

    private Flux<OfferSummary> candidateQuery(
        NearbyQuery query,
        int freshnessTtlDays,
        int maxCandidates,
        String branchIdSelect
    ) {
        if (maxCandidates <= 0) {
            return Flux.empty();
        }
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                CANDIDATE_SQL.formatted(
                    branchIdSelect,
                    PRIMARY_RULE_JOIN,
                    NEAREST_BRANCH,
                    BranchSpatialRepository.FRESHNESS_FILTER,
                    BranchSpatialRepository.EXPIRY_FILTER,
                    MARKET_FILTER,
                    filters(query, true, true)
                )
            )
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("country", query.countryCode())
            .bind("max_candidates", maxCandidates);
        spec = bindFilters(spec, query, true, true);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    /**
     * Uncapped count of deduplicated eligible offers for the legacy search (matching flag off). It applies the same
     * serving, market, freshness, expiry and query filters as {@link #findCandidates}, picks the legacy dedupe winner
     * per serving dedupe key and counts the winners that are eligible: ONLINE, branch-nearby, or city-scoped to one
     * of the query's {@code cityKeys}. Limit, offset and candidate-window bounds are never applied.
     */
    public Mono<Long> countLegacyEligibleCandidates(NearbyQuery query, int freshnessTtlDays) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        List<String> cityKeys = query
            .cityKeys()
            .stream()
            .filter(key -> key != null && !key.isBlank())
            .sorted()
            .toList();
        String citySuffix = cityKeys.isEmpty()
            ? ""
            : "\n       OR winners.city_key = ANY(string_to_array(:city_keys, ','))";
        String sql = LEGACY_COUNT_SQL.formatted(
            DEDUPE_KEY_EXPR,
            NEAREST_BRANCH,
            BranchSpatialRepository.FRESHNESS_FILTER,
            BranchSpatialRepository.EXPIRY_FILTER,
            MARKET_FILTER,
            filters(query, true, true),
            DEDUPE_KEY_EXPR,
            citySuffix
        );
        DatabaseClient.GenericExecuteSpec spec = candidateParams(sql, query, box, freshnessTtlDays);
        spec = bindFilters(spec, query, true, true);
        if (!cityKeys.isEmpty()) {
            spec = spec.bind("city_keys", String.join(",", cityKeys));
        }
        return count(spec);
    }

    /**
     * Uncapped count of distinct serving dedupe keys among eligible offers for the matching flow. It applies the same
     * serving, market, freshness, expiry and query filters as {@link #findMatchingCandidates}; in addition a row with
     * a non-null {@code city_key} is eligible only when that key is in {@code eligibleCityKeys} (resolved as inside
     * the city by the service). A null {@code city_key} is always eligible, and explicit branch restrictions are
     * already enforced by the candidate branch predicate. Limit, offset and candidate-window bounds are never applied.
     */
    public Mono<Long> countMatchingEligibleCandidates(
        NearbyQuery query,
        int freshnessTtlDays,
        Collection<String> eligibleCityKeys
    ) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        List<String> cityKeys = eligibleCityKeys == null
            ? List.of()
            : eligibleCityKeys.stream().filter(key -> key != null && !key.isBlank()).distinct().sorted().toList();
        String cityPredicate = cityKeys.isEmpty()
            ? "AND o.city_key IS NULL"
            : "AND (o.city_key IS NULL OR o.city_key = ANY(string_to_array(:eligible_city_keys, ',')))";
        String sql = MATCHING_COUNT_SQL.formatted(
            DEDUPE_KEY_EXPR,
            NEAREST_BRANCH,
            BranchSpatialRepository.FRESHNESS_FILTER,
            BranchSpatialRepository.EXPIRY_FILTER,
            MARKET_FILTER,
            filters(query, true, true),
            cityPredicate
        );
        DatabaseClient.GenericExecuteSpec spec = candidateParams(sql, query, box, freshnessTtlDays);
        spec = bindFilters(spec, query, true, true);
        if (!cityKeys.isEmpty()) {
            spec = spec.bind("eligible_city_keys", String.join(",", cityKeys));
        }
        return count(spec);
    }

    /**
     * Distinct non-blank city keys of the matching-flow candidate rows, before any window or matching eligibility
     * filter. The service resolves these keys to city eligibility and feeds the inside-city set back into
     * {@link #countMatchingEligibleCandidates}.
     */
    public Flux<String> findMatchingCityKeys(NearbyQuery query, int freshnessTtlDays) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        String sql = MATCHING_CITY_KEYS_SQL.formatted(
            NEAREST_BRANCH,
            BranchSpatialRepository.FRESHNESS_FILTER,
            BranchSpatialRepository.EXPIRY_FILTER,
            MARKET_FILTER,
            filters(query, true, true)
        );
        DatabaseClient.GenericExecuteSpec spec = candidateParams(sql, query, box, freshnessTtlDays);
        spec = bindFilters(spec, query, true, true);
        return spec.map((row, metadata) -> row.get("city_key", String.class)).all();
    }

    private DatabaseClient.GenericExecuteSpec candidateParams(
        String sql,
        NearbyQuery query,
        GeoBox box,
        int freshnessTtlDays
    ) {
        return db
            .sql(sql)
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("country", query.countryCode());
    }

    private static Mono<Long> count(DatabaseClient.GenericExecuteSpec spec) {
        return spec
            .map((row, metadata) -> {
                Long total = row.get("total", Long.class);
                return total == null ? 0L : total;
            })
            .one()
            .defaultIfEmpty(0L);
    }

    /**
     * Counts facet buckets over the same serving and filter predicate as {@link #findCandidates}: the domain facet
     * ignores the query's category selection (applying the offer-type filter when {@code includeOfferTypeFilter} is
     * true) and the offer-type facet ignores the query's offer-type selection (applying the category filter when
     * {@code includeCategoryFilter} is true). Counts are distinct offers per term and ancestor; limit and offset are
     * never applied.
     */
    public Mono<FacetCounts> computeFacets(
        NearbyQuery query,
        int freshnessTtlDays,
        boolean includeCategoryFilter,
        boolean includeOfferTypeFilter
    ) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        Flux<FacetEntry> domain = facetSpec(
            DOMAIN_FACET_SQL.formatted(
                NEAREST_BRANCH,
                BranchSpatialRepository.EXPIRY_FILTER,
                BranchSpatialRepository.FRESHNESS_FILTER,
                MARKET_FILTER,
                filters(query, false, includeOfferTypeFilter)
            ),
            query,
            box,
            freshnessTtlDays,
            false,
            includeOfferTypeFilter
        )
            .map((row, metadata) -> new FacetEntry(row.get("code", String.class), row.get("offer_count", Long.class)))
            .all();
        Flux<FacetEntry> offerType = facetSpec(
            OFFER_TYPE_FACET_SQL.formatted(
                NEAREST_BRANCH,
                BranchSpatialRepository.EXPIRY_FILTER,
                BranchSpatialRepository.FRESHNESS_FILTER,
                MARKET_FILTER,
                filters(query, includeCategoryFilter, false)
            ),
            query,
            box,
            freshnessTtlDays,
            includeCategoryFilter,
            false
        )
            .map((row, metadata) -> new FacetEntry(row.get("code", String.class), row.get("offer_count", Long.class)))
            .all();
        return Mono.zip(domain.collectList(), offerType.collectList()).map(tuple -> new FacetCounts(tuple.getT1(), tuple.getT2()));
    }

    /**
     * Counts active offers excluded by the serving freshness predicate, grouped by source. Uses the exact same
     * freshness expression as the serving query (the {@code last_observed_at} fallback to {@code last_verified_at}
     * compared against UTC now minus the TTL) and the same status, source-url and expiry context.
     */
    public Mono<Map<String, Long>> countFreshnessExcludedBySource(int freshnessTtlDays) {
        String sql =
            "SELECT o.source_id AS source_id, count(*) AS excluded " +
            "FROM offer o " +
            "WHERE o.status = 'ACTIVE' " +
            "  AND o.source_url IS NOT NULL " +
            "  AND o.source_id IS NOT NULL " +
            "  AND COALESCE(o.last_observed_at, o.last_verified_at) < (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))\n" +
            BranchSpatialRepository.EXPIRY_FILTER +
            "\nGROUP BY o.source_id";
        return db
            .sql(sql)
            .bind("freshness_ttl_days", freshnessTtlDays)
            .map((row, metadata) -> {
                String sourceId = row.get("source_id", String.class);
                Long excluded = row.get("excluded", Long.class);
                return sourceId == null ? null : Map.entry(sourceId, excluded == null ? 0L : excluded);
            })
            .all()
            .filter(Objects::nonNull)
            .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private DatabaseClient.GenericExecuteSpec facetSpec(
        String sql,
        NearbyQuery query,
        GeoBox box,
        int freshnessTtlDays,
        boolean includeCategoryFilter,
        boolean includeOfferTypeFilter
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(sql)
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("freshness_ttl_days", freshnessTtlDays)
            .bind("country", query.countryCode());
        return bindFilters(spec, query, includeCategoryFilter, includeOfferTypeFilter);
    }

    private static String filters(NearbyQuery query, boolean includeCategoryFilter, boolean includeOfferTypeFilter) {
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
        if (includeCategoryFilter && !query.categoryCodes().isEmpty()) {
            sql.append(CATEGORY_CODES_FILTER);
        }
        if (includeOfferTypeFilter && !query.offerTypeCodes().isEmpty()) {
            sql.append(OFFER_TYPE_CODES_FILTER);
        }
        if (!query.merchantIds().isEmpty()) {
            sql.append(MERCHANT_IDS_FILTER);
        }
        if (!query.brandKeys().isEmpty()) {
            sql.append(BRAND_KEYS_FILTER);
        }
        if (!query.issuers().isEmpty()) {
            sql.append(ISSUERS_FILTER);
        }
        if (query.q() != null) {
            sql.append(Q_FILTER);
        }
        if (query.minPrice() != null) {
            sql.append(MIN_PRICE_FILTER);
        }
        if (query.maxPrice() != null) {
            sql.append(MAX_PRICE_FILTER);
        }
        return sql.toString();
    }

    private static DatabaseClient.GenericExecuteSpec bindFilters(
        DatabaseClient.GenericExecuteSpec spec,
        NearbyQuery query,
        boolean includeCategoryFilter,
        boolean includeOfferTypeFilter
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
        if (includeCategoryFilter && !query.categoryCodes().isEmpty()) {
            result = result.bind("category_codes", String.join(",", query.categoryCodes()));
        }
        if (includeOfferTypeFilter && !query.offerTypeCodes().isEmpty()) {
            result = result.bind("offer_type_codes", String.join(",", query.offerTypeCodes()));
        }
        if (!query.merchantIds().isEmpty()) {
            result = result.bind(
                "merchant_ids",
                query.merchantIds().stream().map(String::valueOf).collect(Collectors.joining(","))
            );
        }
        if (!query.brandKeys().isEmpty()) {
            result = result.bind("brand_keys", String.join(",", query.brandKeys()));
        }
        if (!query.issuers().isEmpty()) {
            result = result.bind("issuers", String.join(",", query.issuers()));
        }
        if (query.q() != null) {
            result = result.bind("q_pattern", "%" + escapeLike(query.q().toLowerCase(Locale.ROOT)) + "%");
        }
        if (query.minPrice() != null) {
            result = result.bind("min_price", query.minPrice());
        }
        if (query.maxPrice() != null) {
            result = result.bind("max_price", query.maxPrice());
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
            "NONE"
        );
    }
}

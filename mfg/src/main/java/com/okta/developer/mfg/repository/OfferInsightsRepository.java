package com.okta.developer.mfg.repository;

import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Global offer insights aggregates. The canonical set is every servable-active offer - active, with a source URL,
 * freshly observed under the configured TTL and inside its validity window - with no location, channel, dataset-tier,
 * eligibility or market gate. Exact duplicates are collapsed by the serving dedupe key
 * ({@code COALESCE(dedupe_key_v2, dedupe_key)}, or the offer itself when both are null), keeping the winner by lowest
 * {@code source_priority}, then {@code source_id}, then {@code id}. An optional country code narrows the canonical
 * set to offers whose effective {@code offer.country_code} matches before deduplication.
 *
 * <p>All SQL lives here; the service only orchestrates caching, feature flags and response shaping.
 */
@Repository
public class OfferInsightsRepository {

    private static final String COUNTRY_FILTER = "\n  AND o.country_code = :country";

    private static final String TOTAL_SQL = "SELECT COUNT(*) AS total_offers FROM canonical";

    private static final String BANKS_SQL = """
    ,
    issuer_links AS (
        SELECT c.id AS offer_id, btrim(cp.issuer) AS issuer
        FROM canonical c
        JOIN eligibility_rule er ON er.offer_id = c.id AND er.kind = 'CARD'
        JOIN card_product cp ON cp.id = er.card_product_id
        WHERE cp.issuer IS NOT NULL
          AND btrim(cp.issuer) <> ''
        UNION
        SELECT c.id AS offer_id, btrim(tok) AS issuer
        FROM canonical c
        JOIN eligibility_rule er ON er.offer_id = c.id AND er.kind = 'CARD'
        CROSS JOIN LATERAL unnest(string_to_array(er.card_issuer, '|')) AS t(tok)
        WHERE tok IS NOT NULL
          AND btrim(tok) <> ''
    ),
    issuer_cards AS (
        SELECT DISTINCT btrim(cp.issuer) AS issuer, cp.id AS card_product_id
        FROM canonical c
        JOIN eligibility_rule er ON er.offer_id = c.id AND er.kind = 'CARD'
        JOIN card_product cp ON cp.id = er.card_product_id
        WHERE cp.issuer IS NOT NULL
          AND btrim(cp.issuer) <> ''
    ),
    bank_counts AS (
        SELECT issuer, COUNT(DISTINCT offer_id) AS offer_count
        FROM issuer_links
        GROUP BY issuer
    ),
    card_counts AS (
        SELECT issuer, COUNT(DISTINCT card_product_id) AS card_count
        FROM issuer_cards
        GROUP BY issuer
    )
    SELECT b.issuer AS issuer,
           b.offer_count AS offer_count,
           COALESCE(cc.card_count, 0) AS card_count
    FROM bank_counts b
    LEFT JOIN card_counts cc ON cc.issuer = b.issuer
    ORDER BY b.offer_count DESC, b.issuer ASC
    """;

    private static final String STORES_SQL = """
    ,
    merchant_offers AS (
        SELECT c.id AS offer_id,
               m.id AS merchant_id,
               m.slug AS merchant_slug,
               m.name_en AS name_en,
               m.name_ar AS name_ar,
               m.brand_key AS brand_key
        FROM canonical c
        JOIN merchant m ON m.id = c.merchant_id
    ),
    store_groups AS (
        SELECT COALESCE(mo.brand_key, 'merchant:' || mo.merchant_id::text) AS group_key,
               COUNT(DISTINCT mo.offer_id) AS offer_count
        FROM merchant_offers mo
        GROUP BY COALESCE(mo.brand_key, 'merchant:' || mo.merchant_id::text)
    ),
    store_primary AS (
        SELECT DISTINCT ON (COALESCE(mo.brand_key, 'merchant:' || mo.merchant_id::text))
               COALESCE(mo.brand_key, 'merchant:' || mo.merchant_id::text) AS group_key,
               mo.merchant_id AS merchant_id,
               mo.merchant_slug AS merchant_slug,
               mo.brand_key AS brand_key,
               mo.name_en AS name_en,
               mo.name_ar AS name_ar
        FROM merchant_offers mo
        ORDER BY COALESCE(mo.brand_key, 'merchant:' || mo.merchant_id::text), mo.merchant_id ASC
    )
    SELECT sp.merchant_id AS merchant_id,
           sp.merchant_slug AS merchant_slug,
           sp.brand_key AS brand_key,
           COALESCE(br.canonical_name_en, sp.name_en) AS name_en,
           COALESCE(br.canonical_name_ar, sp.name_ar) AS name_ar,
           sg.offer_count AS offer_count
    FROM store_groups sg
    JOIN store_primary sp ON sp.group_key = sg.group_key
    LEFT JOIN brand_registry br ON br.brand_key = sp.brand_key
    ORDER BY sg.offer_count DESC, COALESCE(br.canonical_name_en, sp.name_en) ASC NULLS LAST, sp.merchant_id ASC
    """;

    private static final String CATEGORIES_SQL = """
    ,
    domain_terms AS (
        SELECT c.id AS offer_id, ott.term_code AS code
        FROM canonical c
        JOIN offer_taxonomy_term ott ON ott.offer_id = c.id
        JOIN taxonomy_term t ON t.code = ott.term_code AND t.dimension = 'DOMAIN'
        UNION
        SELECT dt.offer_id AS offer_id, p.code AS code
        FROM domain_terms dt
        JOIN taxonomy_term child ON child.code = dt.code
        JOIN taxonomy_term p ON p.code = child.parent_code
    )
    SELECT dt.code AS code, COUNT(DISTINCT dt.offer_id) AS offer_count
    FROM domain_terms dt
    GROUP BY dt.code
    ORDER BY offer_count DESC, dt.code ASC
    """;

    private static final String OFFER_TYPES_SQL = """
    ,
    offer_type_terms AS (
        SELECT c.id AS offer_id, ott.term_code AS code
        FROM canonical c
        JOIN offer_taxonomy_term ott ON ott.offer_id = c.id
        JOIN taxonomy_term t ON t.code = ott.term_code AND t.dimension = 'OFFER_TYPE'
        UNION
        SELECT ott.offer_id AS offer_id, p.code AS code
        FROM offer_type_terms ott
        JOIN taxonomy_term child ON child.code = ott.code
        JOIN taxonomy_term p ON p.code = child.parent_code
    )
    SELECT ott.code AS code, COUNT(DISTINCT ott.offer_id) AS offer_count
    FROM offer_type_terms ott
    GROUP BY ott.code
    ORDER BY offer_count DESC, ott.code ASC
    """;

    private final DatabaseClient db;

    public OfferInsightsRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Aggregates the canonical servable-active offers, optionally narrowed to {@code countryCodeOrNull}, with a
     * freshness TTL of {@code freshnessTtlDays} days.
     */
    public Mono<OfferInsightsAggregate> aggregate(String countryCodeOrNull, int freshnessTtlDays) {
        String cte = canonicalCte(countryCodeOrNull != null ? COUNTRY_FILTER : "");
        Mono<Long> total = bind(db.sql(cte + TOTAL_SQL), countryCodeOrNull, freshnessTtlDays)
            .map((row, metadata) -> {
                Long count = row.get("total_offers", Long.class);
                return count == null ? 0L : count;
            })
            .one();
        Mono<List<BankInsightRow>> banks = bind(db.sql(cte + BANKS_SQL), countryCodeOrNull, freshnessTtlDays)
            .map((row, metadata) ->
                new BankInsightRow(
                    row.get("issuer", String.class),
                    longValue(row.get("offer_count", Long.class)),
                    longValue(row.get("card_count", Long.class))
                )
            )
            .all()
            .collectList();
        Mono<List<StoreInsightRow>> stores = bind(db.sql(cte + STORES_SQL), countryCodeOrNull, freshnessTtlDays)
            .map((row, metadata) ->
                new StoreInsightRow(
                    row.get("merchant_id", Long.class),
                    row.get("merchant_slug", String.class),
                    row.get("brand_key", String.class),
                    row.get("name_en", String.class),
                    row.get("name_ar", String.class),
                    longValue(row.get("offer_count", Long.class))
                )
            )
            .all()
            .collectList();
        Mono<List<FacetEntry>> categories = bind(db.sql(cte + CATEGORIES_SQL), countryCodeOrNull, freshnessTtlDays)
            .map((row, metadata) -> new FacetEntry(row.get("code", String.class), longValue(row.get("offer_count", Long.class))))
            .all()
            .collectList();
        Mono<List<FacetEntry>> offerTypes = bind(db.sql(cte + OFFER_TYPES_SQL), countryCodeOrNull, freshnessTtlDays)
            .map((row, metadata) -> new FacetEntry(row.get("code", String.class), longValue(row.get("offer_count", Long.class))))
            .all()
            .collectList();
        return Mono.zip(total, banks, stores, categories, offerTypes).map(tuple ->
            new OfferInsightsAggregate(tuple.getT1(), tuple.getT2(), tuple.getT3(), tuple.getT4(), tuple.getT5())
        );
    }

    private static String canonicalCte(String countryFilter) {
        return """
        WITH RECURSIVE servable AS (
            SELECT o.id,
                   o.merchant_id,
                   COALESCE(
                       NULLIF(btrim(o.dedupe_key_v2), ''),
                       NULLIF(btrim(o.dedupe_key), ''),
                       'offer:' || o.id::text
                   ) AS canonical_key,
                   o.source_priority,
                   o.source_id
            FROM offer o
            WHERE o.status = 'ACTIVE'
              AND o.source_url IS NOT NULL
              %s
              %s
              %s
        ),
        canonical AS (
            SELECT id, merchant_id
            FROM (
                SELECT s.id,
                       s.merchant_id,
                       ROW_NUMBER() OVER (
                           PARTITION BY s.canonical_key
                           ORDER BY s.source_priority ASC, s.source_id ASC, s.id ASC
                       ) AS rn
                FROM servable s
            ) ranked
            WHERE ranked.rn = 1
        )
        """.formatted(BranchSpatialRepository.FRESHNESS_FILTER, BranchSpatialRepository.EXPIRY_FILTER, countryFilter);
    }

    private static DatabaseClient.GenericExecuteSpec bind(
        DatabaseClient.GenericExecuteSpec spec,
        String countryCodeOrNull,
        int freshnessTtlDays
    ) {
        DatabaseClient.GenericExecuteSpec bound = spec.bind("freshness_ttl_days", freshnessTtlDays);
        return countryCodeOrNull == null ? bound : bound.bind("country", countryCodeOrNull);
    }

    private static long longValue(Long value) {
        return value == null ? 0L : value;
    }
}

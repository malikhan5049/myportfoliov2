package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import io.r2dbc.spi.Row;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * The spatial side of the offer search: a bounding-box prefilter on {@code branch}, an exact metre radius with
 * {@code ST_DWithin}, then offer resolution through the merchant's branches.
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
 */
@Repository
public class BranchSpatialRepository {

    private static final String KIND_FILTER =
        "AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.kind = :eligibility_kind)";

    private static final String CARD_FILTER =
        "AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.card_product_id = :card_product_id)";

    /**
     * Shared window block: no window at all means always valid, otherwise at least one window must be current -
     * started and not yet ended. A window with a future {@code valid_from} is stored but not yet servable, so both
     * bounds are consulted; checking {@code valid_to} alone would serve a 2027 offer today.
     */
    private static final String EXPIRY_FILTER = """
          AND (
                NOT EXISTS (SELECT 1 FROM offer_window w WHERE w.offer_id = o.id)
                OR EXISTS (
                     SELECT 1 FROM offer_window w
                     WHERE w.offer_id = o.id
                       AND (w.valid_from IS NULL OR w.valid_from <= (now() AT TIME ZONE 'UTC'))
                       AND (w.valid_to IS NULL OR w.valid_to >= (now() AT TIME ZONE 'UTC'))
                   )
              )""";

    private static final String NEARBY_SQL = """
        WITH near_branch AS (
            SELECT b.id AS branch_id,
                   b.merchant_id,
                   b.address_en,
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
        ),
        nearest AS (
            SELECT DISTINCT ON (o.id)
                   o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
                   o.category, o.channel, o.price, o.original_price, o.currency,
                   o.source_url, o.last_verified_at, o.confidence, o.deep_link,
                   m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
                   nb.branch_id, nb.address_en AS branch_address_en, nb.city AS branch_city,
                   nb.distance_m
            FROM near_branch nb
            JOIN offer o
              ON o.merchant_id = nb.merchant_id
             AND (o.branch_id IS NULL OR o.branch_id = nb.branch_id)
            JOIN merchant m ON m.id = o.merchant_id
            WHERE o.status = 'ACTIVE'
              AND o.channel <> 'ONLINE'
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
               o.category, o.channel, o.price, o.original_price, o.currency,
               o.source_url, o.last_verified_at, o.confidence, o.deep_link,
               m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
               NULL::bigint AS branch_id, NULL::text AS branch_address_en, NULL::text AS branch_city,
               NULL::double precision AS distance_m
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        WHERE o.status = 'ACTIVE'
          AND o.channel = 'ONLINE'
        %s
        %s
        ORDER BY o.last_verified_at DESC, o.id
        LIMIT :limit
        """;

    private final DatabaseClient db;

    public BranchSpatialRepository(R2dbcEntityTemplate template) {
        this.db = template.getDatabaseClient();
    }

    public Flux<OfferSummary> findNearby(NearbyQuery query) {
        GeoBox box = GeoBox.around(query.latitude(), query.longitude(), query.radiusMetres());
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(NEARBY_SQL.formatted(EXPIRY_FILTER, eligibilityFilter(query)))
            .bind("lat", query.latitude())
            .bind("lon", query.longitude())
            .bind("radius_m", query.radiusMetres())
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .bind("limit", query.limit());
        spec = bindEligibility(spec, query);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    public Flux<OfferSummary> findOnline(NearbyQuery query) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(ONLINE_SQL.formatted(EXPIRY_FILTER, eligibilityFilter(query)))
            .bind("limit", query.limit());
        spec = bindEligibility(spec, query);
        return spec.map((row, metadata) -> summary(row)).all();
    }

    /**
     * Appends one of four fixed fragments. The fragments are constants, never built from a parameter value, and a
     * null filter contributes no fragment at all.
     */
    private static String eligibilityFilter(NearbyQuery query) {
        boolean kind = query.eligibilityKind() != null;
        boolean card = query.cardProductId() != null;
        if (kind && card) {
            return KIND_FILTER + "\n  " + CARD_FILTER;
        }
        if (kind) {
            return KIND_FILTER;
        }
        return card ? CARD_FILTER : "";
    }

    private static DatabaseClient.GenericExecuteSpec bindEligibility(
        DatabaseClient.GenericExecuteSpec spec,
        NearbyQuery query
    ) {
        if (query.eligibilityKind() != null) {
            spec = spec.bind("eligibility_kind", query.eligibilityKind().name());
        }
        if (query.cardProductId() != null) {
            spec = spec.bind("card_product_id", query.cardProductId());
        }
        return spec;
    }

    private static OfferSummary summary(Row row) {
        String category = row.get("category", String.class);
        String channel = row.get("channel", String.class);
        String confidence = row.get("confidence", String.class);
        LocalDateTime verifiedAt = row.get("last_verified_at", LocalDateTime.class);
        return new OfferSummary(
            row.get("id", Long.class),
            row.get("offer_key", String.class),
            row.get("title_en", String.class),
            row.get("title_ar", String.class),
            row.get("summary_en", String.class),
            row.get("summary_ar", String.class),
            category == null ? null : OfferCategory.valueOf(category),
            channel == null ? null : OfferChannel.valueOf(channel),
            row.get("price", java.math.BigDecimal.class),
            row.get("original_price", java.math.BigDecimal.class),
            row.get("currency", String.class),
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
            row.get("deep_link", String.class)
        );
    }
}

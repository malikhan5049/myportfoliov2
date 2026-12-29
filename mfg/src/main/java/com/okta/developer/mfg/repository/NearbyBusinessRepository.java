package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.service.matching.BrandNormalizer;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Business places near a point: internal branches read straight from {@code branch}/{@code merchant} and, from Task
 * 13 on, cached OSM places stored in {@code business_place}. The internal query is the derived half of the nearby
 * matching catalogue - a branch row is never copied into {@code business_place}, it is joined at read time so its
 * brand, category and coordinates always reflect the live merchant record.
 *
 * <p>The radius predicate keeps the SRID-4326 geography idiom of {@link BranchSpatialRepository}: both points are
 * built with {@code ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography} and measured with
 * {@code ST_DWithin}, which is metres on geography. Dropping the {@code ::geography} cast measures degrees instead
 * (one unit is about 111 km at Riyadh), and swapping longitude/latitude places every branch at the mirrored point.
 * The OSM place timestamps are naive UTC wall clocks, so callers bind UTC {@link Instant}s converted to
 * {@link LocalDateTime} rather than zone-shifted local times; the freshness predicate compares
 * {@code expires_at >= :now}.
 */
@Repository
public class NearbyBusinessRepository {

    private static final String INTERNAL_BRANCHES_SQL = """
    SELECT b.id AS branch_id,
           m.name_en,
           m.name_ar,
           m.brand_key,
           br.category_code,
           m.website,
           b.address_en,
           b.latitude,
           b.longitude,
           ST_Distance(
               ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
               ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography
           ) AS distance_m
    FROM branch b
    JOIN merchant m ON m.id = b.merchant_id
    LEFT JOIN brand_registry br ON br.brand_key = m.brand_key
    WHERE ST_DWithin(
              ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
              ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
              :radius_m
          )
    ORDER BY distance_m, b.id
    """;

    private static final String OSM_PLACES_IN_BOX_SQL = """
    SELECT id, branch_id, osm_type, osm_id, name_en, name_ar, normalized_name, brand_key, category_code,
           website_host, address_text, city_key, latitude, longitude, source
    FROM business_place
    WHERE source = 'OSM'
      AND expires_at >= :now
      AND geom && ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)::geography
    ORDER BY id
    """;

    private static final String UPSERT_OSM_PLACE_SQL = """
    INSERT INTO business_place (
        branch_id, osm_type, osm_id, name_en, name_ar, normalized_name, brand_key, category_code,
        website_host, address_text, city_key, latitude, longitude, geom, source,
        first_seen_at, last_seen_at, expires_at
    ) VALUES (
        :branchId, :osmType, :osmId, :nameEn, :nameAr, :normalizedName, :brandKey, :categoryCode,
        :websiteHost, :addressText, :cityKey, :latitude, :longitude,
        ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
        'OSM', :firstSeenAt, :lastSeenAt, :expiresAt
    )
    ON CONFLICT (source, osm_type, osm_id) DO UPDATE SET
        branch_id = EXCLUDED.branch_id,
        name_en = EXCLUDED.name_en,
        name_ar = EXCLUDED.name_ar,
        normalized_name = EXCLUDED.normalized_name,
        brand_key = EXCLUDED.brand_key,
        category_code = EXCLUDED.category_code,
        website_host = EXCLUDED.website_host,
        address_text = EXCLUDED.address_text,
        city_key = EXCLUDED.city_key,
        latitude = EXCLUDED.latitude,
        longitude = EXCLUDED.longitude,
        geom = EXCLUDED.geom,
        last_seen_at = EXCLUDED.last_seen_at,
        expires_at = EXCLUDED.expires_at
    """;

    private final DatabaseClient db;

    public NearbyBusinessRepository(R2dbcEntityTemplate template) {
        this.db = template.getDatabaseClient();
    }

    /**
     * Internal branches within {@code radiusMetres} of the centre, nearest first. Each row is a derived place:
     * {@code id}, the OSM columns and {@code cityKey} are null, the brand category comes from the merchant's
     * {@code brand_registry} row when it has one, and the distance is measured on the SRID-4326 geography.
     */
    public Flux<BusinessPlace> findInternalBranches(double latitude, double longitude, int radiusMetres) {
        return db
            .sql(INTERNAL_BRANCHES_SQL)
            .bind("lat", latitude)
            .bind("lon", longitude)
            .bind("radius_m", radiusMetres)
            .map((row, metadata) -> internalPlace(row))
            .all();
    }

    /**
     * Cached OSM places inside the box whose cache entry (fresh or still within the stale retention window) has not
     * expired at {@code now}. An expired row is excluded here even if it has not been purged yet.
     */
    public Flux<BusinessPlace> findOsmPlacesInBox(GeoBox box, Instant now) {
        return db
            .sql(OSM_PLACES_IN_BOX_SQL)
            .bind("now", utc(now))
            .bind("minLon", box.minLon())
            .bind("minLat", box.minLat())
            .bind("maxLon", box.maxLon())
            .bind("maxLat", box.maxLat())
            .map((row, metadata) -> storedPlace(row))
            .all();
    }

    /**
     * Upserts OSM places keyed by {@code (source, osm_type, osm_id)}, binding {@code source = 'OSM'} and writing the
     * geometry as an SRID-4326 geography point. On conflict every field is refreshed except {@code first_seen_at},
     * which keeps the first time the place was ever observed. Places are written sequentially so two entries with the
     * same key in one batch cannot collide inside the same statement.
     */
    public Mono<Void> upsertOsmPlaces(Collection<BusinessPlace> places, Instant firstSeen, Instant lastSeen, Instant expiresAt) {
        if (places == null || places.isEmpty()) {
            return Mono.empty();
        }
        LocalDateTime firstSeenAt = utc(firstSeen);
        LocalDateTime lastSeenAt = utc(lastSeen);
        LocalDateTime expires = utc(expiresAt);
        return Flux.fromIterable(places)
            .concatMap(place -> upsertOsmPlace(place, firstSeenAt, lastSeenAt, expires))
            .then();
    }

    private Mono<Void> upsertOsmPlace(BusinessPlace place, LocalDateTime firstSeenAt, LocalDateTime lastSeenAt, LocalDateTime expiresAt) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(UPSERT_OSM_PLACE_SQL)
            .bind("firstSeenAt", firstSeenAt)
            .bind("lastSeenAt", lastSeenAt)
            .bind("expiresAt", expiresAt);
        spec = bindNullable(spec, "branchId", place.branchId(), Long.class);
        spec = bindNullable(spec, "osmType", place.osmType(), String.class);
        spec = bindNullable(spec, "osmId", place.osmId(), Long.class);
        spec = bindNullable(spec, "nameEn", place.nameEn(), String.class);
        spec = bindNullable(spec, "nameAr", place.nameAr(), String.class);
        spec = bindNullable(spec, "normalizedName", place.normalizedName(), String.class);
        spec = bindNullable(spec, "brandKey", place.brandKey(), String.class);
        spec = bindNullable(spec, "categoryCode", place.categoryCode(), String.class);
        spec = bindNullable(spec, "websiteHost", place.websiteHost(), String.class);
        spec = bindNullable(spec, "addressText", place.addressText(), String.class);
        spec = bindNullable(spec, "cityKey", place.cityKey(), String.class);
        spec = bindNullable(spec, "latitude", place.latitude(), Double.class);
        spec = bindNullable(spec, "longitude", place.longitude(), Double.class);
        return spec.then();
    }

    private static BusinessPlace internalPlace(Row row) {
        String nameEn = row.get("name_en", String.class);
        return new BusinessPlace(
            null,
            row.get("branch_id", Long.class),
            null,
            null,
            nameEn,
            row.get("name_ar", String.class),
            BrandNormalizer.normalize(nameEn),
            row.get("brand_key", String.class),
            row.get("category_code", String.class),
            BrandNormalizer.websiteHost(row.get("website", String.class)),
            row.get("address_en", String.class),
            null,
            row.get("latitude", Double.class),
            row.get("longitude", Double.class),
            "INTERNAL",
            row.get("distance_m", Double.class)
        );
    }

    private static BusinessPlace storedPlace(Row row) {
        return new BusinessPlace(
            row.get("id", Long.class),
            row.get("branch_id", Long.class),
            row.get("osm_type", String.class),
            row.get("osm_id", Long.class),
            row.get("name_en", String.class),
            row.get("name_ar", String.class),
            row.get("normalized_name", String.class),
            row.get("brand_key", String.class),
            row.get("category_code", String.class),
            row.get("website_host", String.class),
            row.get("address_text", String.class),
            row.get("city_key", String.class),
            row.get("latitude", Double.class),
            row.get("longitude", Double.class),
            row.get("source", String.class),
            null
        );
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        Object value,
        Class<?> type
    ) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    /** Naive UTC wall clock for {@code timestamp without time zone} columns. */
    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

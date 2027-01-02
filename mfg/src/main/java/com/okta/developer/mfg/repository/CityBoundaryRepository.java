package com.okta.developer.mfg.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Reads and upserts simplified city boundaries stored as PostGIS {@code geography(MultiPolygon, 4326)}. */
@Repository
public class CityBoundaryRepository {

    private final DatabaseClient db;

    public CityBoundaryRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * True when the point ({@code longitude}, {@code latitude}) lies inside the stored boundary of {@code cityKey}.
     * Returns false when the city has no boundary row.
     */
    public Mono<Boolean> isInsideCity(String cityKey, double latitude, double longitude) {
        return db
            .sql(
                "SELECT EXISTS (SELECT 1 FROM city_boundary cb WHERE cb.city_key = :cityKey " +
                    "AND ST_Contains(cb.boundary::geometry, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)))"
            )
            .bind("cityKey", cityKey)
            .bind("lon", longitude)
            .bind("lat", latitude)
            .map((row, metadata) -> Boolean.TRUE.equals(row.get(0, Boolean.class)))
            .one()
            .defaultIfEmpty(false);
    }

    /** Inserts or replaces the boundary of {@code cityKey}; {@code fetchedAt} is stored as a naive UTC timestamp. */
    public Mono<Void> upsertBoundary(String cityKey, String geoJsonGeometry, String source, Instant fetchedAt) {
        LocalDateTime naiveUtc = fetchedAt == null ? null : LocalDateTime.ofInstant(fetchedAt, ZoneOffset.UTC);
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO city_boundary (city_key, boundary, source, fetched_at) " +
                    "VALUES (:cityKey, ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326))::geography, :source, :fetchedAt) " +
                    "ON CONFLICT (city_key) DO UPDATE SET boundary = EXCLUDED.boundary, source = EXCLUDED.source, " +
                    "fetched_at = EXCLUDED.fetched_at"
            )
            .bind("cityKey", cityKey)
            .bind("geojson", geoJsonGeometry);
        spec = source == null ? spec.bindNull("source", String.class) : spec.bind("source", source);
        spec = naiveUtc == null ? spec.bindNull("fetchedAt", LocalDateTime.class) : spec.bind("fetchedAt", naiveUtc);
        return spec.fetch().rowsUpdated().then();
    }

    /** Keys of every city that currently has a boundary row, ordered by key. */
    public Flux<String> findCityKeysWithBoundary() {
        return db
            .sql("SELECT city_key FROM city_boundary ORDER BY city_key")
            .map((row, metadata) -> row.get("city_key", String.class))
            .all();
    }
}

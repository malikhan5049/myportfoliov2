package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.CityBoundaryRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import tools.jackson.databind.ObjectMapper;

@IntegrationTest
class CityBoundaryIT {

    private static final Instant FETCHED_AT = Instant.parse("2026-12-29T10:00:00Z");

    @Autowired
    CityBoundaryRepository boundaries;

    @Autowired
    CityBoundaryLoader loader;

    @Autowired
    CityRegistry cities;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    private CityBoundaryLoader fixtureLoader(String resourcePath) {
        return new CityBoundaryLoader(boundaries, cities, mapper, Clock.fixed(FETCHED_AT, ZoneOffset.UTC), resourcePath);
    }

    @Test
    void upserts_multipolygon_and_point_in_polygon_uses_srid_4326() {
        String multiPolygon =
            "{\"type\":\"MultiPolygon\",\"coordinates\":[[[[46.6553,24.6936],[46.6953,24.6936],[46.6953,24.7336],[46.6553,24.7336],[46.6553,24.6936]]]]}";

        boundaries.upsertBoundary("RIYADH", multiPolygon, "TEST", FETCHED_AT).block();

        assertThat(boundaries.findCityKeysWithBoundary().collectList().block()).containsExactly("RIYADH");
        assertThat(boundaries.isInsideCity("RIYADH", 24.7136, 46.6753).block()).isTrue();
        assertThat(boundaries.isInsideCity("RIYADH", 24.8000, 46.6753).block()).isFalse();
        assertThat(boundaries.isInsideCity("MECCA", 21.3891, 39.8579).block()).isFalse();

        Map<String, Object> stored = db
            .sql(
                "SELECT upper(ST_GeometryType(boundary::geometry)) AS geo_type, ST_SRID(boundary::geometry) AS srid, " +
                    "source, fetched_at FROM city_boundary WHERE city_key = 'RIYADH'"
            )
            .map((row, md) ->
                Map.<String, Object>of(
                    "type",
                    String.valueOf(row.get("geo_type", String.class)),
                    "srid",
                    row.get("srid", Integer.class),
                    "source",
                    String.valueOf(row.get("source", String.class)),
                    "fetchedAt",
                    row.get("fetched_at", LocalDateTime.class)
                )
            )
            .one()
            .block();
        assertThat(stored).isNotNull();
        assertThat(stored.get("type")).isEqualTo("ST_MULTIPOLYGON");
        assertThat(stored.get("srid")).isEqualTo(4326);
        assertThat(stored.get("source")).isEqualTo("TEST");
        assertThat(stored.get("fetchedAt")).isEqualTo(LocalDateTime.of(2026, 12, 29, 10, 0));

        String larger =
            "{\"type\":\"MultiPolygon\",\"coordinates\":[[[[46.50,24.50],[46.90,24.50],[46.90,24.95],[46.50,24.95],[46.50,24.50]]]]}";
        boundaries.upsertBoundary("RIYADH", larger, "TEST2", Instant.parse("2026-12-30T00:00:00Z")).block();

        assertThat(boundaries.findCityKeysWithBoundary().collectList().block()).containsExactly("RIYADH");
        assertThat(boundaries.isInsideCity("RIYADH", 24.8000, 46.6753).block()).isTrue();
    }

    @Test
    void load_bundled_upserts_boundaries_and_fixture_loader_skips_unknown_and_malformed_features() {
        Integer bundled = loader.loadBundled().block();
        assertThat(bundled).isNotNull().isGreaterThanOrEqualTo(1);
        assertThat(boundaries.findCityKeysWithBoundary().collectList().block()).contains("RIYADH");
        assertThat(boundaries.isInsideCity("RIYADH", 24.7136, 46.6753).block()).isTrue();
        String bundledSource = db
            .sql("SELECT source FROM city_boundary WHERE city_key = 'RIYADH'")
            .map((row, md) -> row.get("source", String.class))
            .one()
            .block();
        assertThat(bundledSource).isEqualTo("BUNDLED_PLACEHOLDER");

        cleaner.purgeAll().block();

        Integer fixtureLoaded = fixtureLoader("/fixtures/offers/city-boundaries-test.geojson").loadBundled().block();
        assertThat(fixtureLoaded).isEqualTo(1);
        assertThat(boundaries.findCityKeysWithBoundary().collectList().block()).containsExactly("RIYADH");
        assertThat(boundaries.isInsideCity("RIYADH", 24.7136, 46.6753).block()).isTrue();
        assertThat(boundaries.isInsideCity("RIYADH", 24.7600, 46.6753).block()).isFalse();

        Integer missing = fixtureLoader("/fixtures/offers/does-not-exist.geojson").loadBundled().block();
        assertThat(missing).isZero();
    }
}
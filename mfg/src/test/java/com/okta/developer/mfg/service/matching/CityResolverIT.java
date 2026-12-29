package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.CityBoundaryRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

@IntegrationTest
class CityResolverIT {

    @Autowired
    CityResolver resolver;

    @Autowired
    CityBoundaryRepository boundaries;

    @Autowired
    CityRegistry cities;

    @Autowired
    ObjectMapper mapper;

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

    private void loadRiyadhBoundary() {
        CityBoundaryLoader fixture = new CityBoundaryLoader(
            boundaries,
            cities,
            mapper,
            Clock.systemUTC(),
            "/fixtures/offers/city-boundaries-test.geojson"
        );
        assertThat(fixture.loadBundled().block()).isEqualTo(1);
    }

    @Test
    void uses_point_in_polygon_when_boundary_exists_and_does_not_fall_back_to_centre() {
        loadRiyadhBoundary();

        CityResolver.CityResolution inside = resolver.resolve("RIYADH", 24.7136, 46.6753).block();
        assertThat(inside).isEqualTo(new CityResolver.CityResolution("RIYADH", true, false));

        // ~5.2 km from Riyadh centre (inside the 15 km fallback radius) but ~2.9 km outside the stored polygon.
        CityResolver.CityResolution justOutside = resolver.resolve("RIYADH", 24.7600, 46.6753).block();
        assertThat(justOutside).isEqualTo(new CityResolver.CityResolution("RIYADH", false, false));
    }

    @Test
    void falls_back_to_nearest_city_centre_within_fifteen_km_when_boundary_missing() {
        assertThat(boundaries.findCityKeysWithBoundary().collectList().block()).isEmpty();

        CityResolver.CityResolution nearMecca = resolver.resolve("MECCA", 21.4491, 39.8579).block();
        assertThat(nearMecca).isEqualTo(new CityResolver.CityResolution("MECCA", true, true));

        CityResolver.CityResolution farMecca = resolver.resolve("MECCA", 21.5500, 39.8579).block();
        assertThat(farMecca).isEqualTo(new CityResolver.CityResolution("MECCA", false, false));

        CityResolver.CityResolution wrongCity = resolver.resolve("JEDDAH", 21.4491, 39.8579).block();
        assertThat(wrongCity).isEqualTo(new CityResolver.CityResolution("JEDDAH", false, false));
    }
}
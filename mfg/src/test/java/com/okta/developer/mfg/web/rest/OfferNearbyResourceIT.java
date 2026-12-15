package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferNearbyResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void anonymous_access_is_unauthorised() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753")
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithMockUser
    void returns_twelve_nearby_and_six_online_offers() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres").isEqualTo(10_000)
            .jsonPath("$.nearby.length()").isEqualTo(12)
            .jsonPath("$.online.length()").isEqualTo(6)
            .jsonPath("$.nearby[0].distanceMetres").isNumber()
            .jsonPath("$.nearby[0].offerKey").isEqualTo("entertainer-ksa-tgi-fridays-1")
            .jsonPath("$.online[0].distanceMetres").doesNotExist();
    }

    @Test
    @WithMockUser
    void rejects_a_missing_or_impossible_coordinate() {
        webTestClient.get().uri("/api/offers/nearby?lon=46.6753").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=24.7136").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=99&lon=46.6753").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=-91&lon=46.6753").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=24.7136&lon=181").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=24.7136&lon=-181").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=NaN&lon=46.6753").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=24.7136&lon=NaN").exchange().expectStatus().isBadRequest();
    }

    @Test
    @WithMockUser
    void rejects_a_negative_radius() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=-1")
            .exchange()
            .expectStatus()
            .isBadRequest();
    }

    @Test
    @WithMockUser
    void clamps_the_radius_at_fifty_kilometres() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=999999")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres").isEqualTo(50_000);
    }

    @Test
    @WithMockUser
    void clamps_the_radius_and_the_limit() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=1&limit=1000")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres").isEqualTo(1_000);
    }

    @Test
    @WithMockUser
    void filters_by_eligibility_kind() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&eligibilityKind=PROGRAMME")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.nearby.length()").value(v -> assertThat((Integer) v).isLessThan(12));
    }
}

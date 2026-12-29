package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferNearbyResourceIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private String getJson(String uri) {
        return webTestClient
            .get()
            .uri(uri)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    }

    private static List<String> strings(String json, String path) {
        List<?> raw = JsonPath.read(json, path);
        return raw == null ? List.of() : raw.stream().map(String::valueOf).toList();
    }

    private Long cardProductId(String issuer, String name) {
        return db
            .sql("SELECT id FROM card_product WHERE issuer = :issuer AND name = :name ORDER BY id LIMIT 1")
            .bind("issuer", issuer)
            .bind("name", name)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    @Test
    void anonymous_get_is_public() {
        webTestClient.get().uri(BASE).exchange().expectStatus().isOk();
    }

    @Test
    void returns_background_and_core_offers_with_defaults() {
        String json = getJson(BASE);
        assertThat(strings(json, "$.nearby[*].offerKey")).contains(
            "seed-tamimi-markets-weekly-flyer",
            "seed-tamimi-markets-sa-weekly-flyer",
            "seed-tamimi-markets-weekly-offers",
            "entertainer-ksa-roka-1",
            "entertainer-ksa-black-tap-1",
            "seed-stc-sulalat-coffee-sulalat-coffee",
            "entertainer-ksa-tgi-fridays-1",
            "seed-costa-coffee-20-off"
        );
        assertThat(strings(json, "$.online[*].offerKey")).contains(
            "seed-webook-riyad-15-off",
            "seed-tktah-up-to-70-off",
            "seed-stc-abla-roastery-alsalman",
            "seed-panda-tamara-sukkary-rutab-500g",
            "seed-panda-tamara-date-paste-1kg",
            "seed-panda-dates-palms-sabbakah-1kg",
            "seed-panda-tamaraa-dates-nabtat-ali-1kg",
            "seed-panda-tamara-dates-sukkary-rutab-1kg"
        );
        webTestClient
            .get()
            .uri(BASE)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres")
            .isEqualTo(10_000)
            .jsonPath("$.centreLatitude")
            .isEqualTo(24.7136)
            .jsonPath("$.centreLongitude")
            .isEqualTo(46.6753)
            .jsonPath("$.nearby[0].distanceMetres")
            .isNumber()
            .jsonPath("$.online[0].eligibilityKind")
            .isEqualTo("CARD")
            .jsonPath("$.online[0].validTo")
            .isEqualTo("2027-01-01");
    }

    @Test
    void returns_the_fresh_core_nearby_offers_for_khobar_centre() {
        String json = getJson("/api/offers/nearby?lat=26.2172&lon=50.1971");
        assertThat(strings(json, "$.nearby[*].offerKey")).contains(
            "seed-tamimi-markets-weekly-flyer",
            "seed-tamimi-markets-sa-weekly-flyer",
            "seed-tamimi-markets-weekly-offers"
        );
    }

    @Test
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
    void rejects_a_negative_radius() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=-1")
            .exchange()
            .expectStatus()
            .isBadRequest();
    }

    @Test
    void clamps_the_radius_at_fifty_kilometres() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=999999")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres")
            .isEqualTo(50_000);
    }

    @Test
    void clamps_the_radius_and_the_limit() {
        // radius=1 clamps to 1000 m (online results ignore the radius); limit=1000 clamps to 200.
        webTestClient
            .get()
            .uri(BASE + "&radius=1&limit=1000")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres")
            .isEqualTo(1_000)
            .jsonPath("$.nearby.length()")
            .isEqualTo(0)
            .jsonPath("$.online.length()")
            .value(v -> assertThat(((Number) v).intValue()).isGreaterThanOrEqualTo(8));
        // Default 10 km radius with limit=0 clamped to 1 returns the single nearest entry in each group.
        webTestClient
            .get()
            .uri(BASE + "&limit=0")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres")
            .isEqualTo(10_000)
            .jsonPath("$.nearby.length()")
            .isEqualTo(1)
            .jsonPath("$.online.length()")
            .isEqualTo(1);
    }

    @Test
    void filters_by_eligibility_kind() {
        String json = getJson(BASE + "&eligibilityKind=PROGRAMME");
        assertThat(strings(json, "$.nearby[*].offerKey"))
            .contains("entertainer-ksa-roka-1", "entertainer-ksa-black-tap-1")
            .doesNotContain(
                "seed-stc-sulalat-coffee-sulalat-coffee",
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(strings(json, "$.nearby[*].eligibilityKind")).isNotEmpty().allMatch("PROGRAMME"::equals);
        assertThat(strings(json, "$.online[*].eligibilityKind")).allMatch("PROGRAMME"::equals);
        assertThat(strings(json, "$.online[*].offerKey")).doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman");
    }

    @Test
    void new_browse_params_work_through_the_controller() {
        String grocery = getJson(BASE + "&categories=GROCERY");
        assertThat(strings(grocery, "$.nearby[*].offerKey")).hasSize(3);
        assertThat(strings(grocery, "$.online[*].offerKey")).hasSize(5);

        String q = getJson(BASE + "&q=weekly");
        assertThat(strings(q, "$.nearby[*].offerKey"))
            .containsExactly(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(strings(q, "$.online[*].offerKey")).isEmpty();

        Long stc = cardProductId("STC Bank", "Platinum Credit Card");
        Long alRajhi = cardProductId("Al Rajhi Bank", "Platinum Credit Card");
        String comma = getJson(BASE + "&cardProductIds=" + stc + "," + alRajhi);
        assertThat(strings(comma, "$.nearby[*].offerKey")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(comma, "$.online[*].offerKey")).doesNotContain("seed-stc-grintahub-grintahub", "seed-tamimi-markets-weekly-flyer");

        String repeated = getJson(BASE + "&cardProductIds=" + stc + "&cardProductIds=" + alRajhi);
        assertThat(strings(repeated, "$.nearby[*].offerKey")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(repeated, "$.online[*].offerKey")).doesNotContain("seed-stc-grintahub-grintahub", "seed-tamimi-markets-weekly-flyer");

        String legacy = getJson(BASE + "&cardProductId=" + stc);
        assertThat(strings(legacy, "$.nearby[*].offerKey")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(legacy, "$.online[*].offerKey")).doesNotContain("seed-stc-grintahub-grintahub", "seed-tamimi-markets-weekly-flyer");
    }

    @Test
    void rejects_invalid_browse_filters() {
        webTestClient.get().uri(BASE + "&categories=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&categories=DINING,INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&eligibilityKind=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=abc").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=1,abc").exchange().expectStatus().isBadRequest();
    }
}

package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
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
    BrandReferenceImportService brands;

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

    private Long merchantIdForOffer(String offerKey) {
        return db
            .sql("SELECT merchant_id FROM offer WHERE offer_key = :offerKey ORDER BY id LIMIT 1")
            .bind("offerKey", offerKey)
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
        List<String> nearby = strings(json, "$.nearby[*].offerKey");
        List<String> online = strings(json, "$.online[*].offerKey");
        assertThat(nearby).contains(
            "seed-tamimi-markets-weekly-flyer",
            "seed-tamimi-markets-sa-weekly-flyer",
            "seed-tamimi-markets-weekly-offers",
            "entertainer-ksa-roka-1",
            "entertainer-ksa-black-tap-1",
            "seed-stc-sulalat-coffee-sulalat-coffee",
            "entertainer-ksa-tgi-fridays-1",
            "seed-costa-coffee-20-off"
        );
        assertThat(online).contains(
            "seed-webook-riyad-15-off",
            "seed-tktah-up-to-70-off",
            "seed-stc-abla-roastery-alsalman",
            "seed-panda-tamara-sukkary-rutab-500g",
            "seed-panda-tamara-date-paste-1kg",
            "seed-panda-dates-palms-sabbakah-1kg",
            "seed-panda-tamaraa-dates-nabtat-ali-1kg",
            "seed-panda-tamara-dates-sukkary-rutab-1kg"
        );
        assertThat(strings(json, "$.unmatched[*].offerKey")).isEmpty();
        int returned = JsonPath.read(json, "$.returned");
        int total = JsonPath.read(json, "$.total");
        assertThat(returned).isEqualTo(nearby.size() + online.size());
        assertThat(total).isEqualTo(returned);
        assertThat(JsonPath.<Boolean>read(json, "$.hasMore")).isFalse();
        assertThat(JsonPath.<Integer>read(json, "$.nextOffset")).isEqualTo(returned);
        assertThat(JsonPath.<Integer>read(json, "$.taxonomyVersion")).isZero();
        assertThat(JsonPath.<Boolean>read(json, "$.marketResolved")).isTrue();
        assertThat(JsonPath.<String>read(json, "$.resolvedCountry")).isEqualTo("SA");
        assertThat(strings(json, "$.facets.domain[*]")).isEmpty();
        assertThat(strings(json, "$.facets.offerType[*]")).isEmpty();
        assertThat(strings(json, "$.applied.category[*]")).isEmpty();
        assertThat(strings(json, "$.online[*].validTo")).contains("2028-01-01");
        assertThat(strings(json, "$.online[*].eligibilityKind")).isNotEmpty();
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
            .jsonPath("$.nearby[0].categoryPaths.length()")
            .isEqualTo(0)
            .jsonPath("$.nearby[0].categoryTerms.length()")
            .isEqualTo(0)
            .jsonPath("$.nearby[0].offerTypes.length()")
            .isEqualTo(0)
            .jsonPath("$.nearby[0].brandKey")
            .doesNotExist();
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
        String small = getJson(BASE + "&radius=1&limit=1000");
        List<String> smallNearby = strings(small, "$.nearby[*].offerKey");
        List<String> smallOnline = strings(small, "$.online[*].offerKey");
        assertThat(JsonPath.<Integer>read(small, "$.radiusMetres")).isEqualTo(1_000);
        assertThat(smallNearby).isEmpty();
        assertThat(smallOnline.size()).isGreaterThanOrEqualTo(8);
        assertThat(JsonPath.<Integer>read(small, "$.returned")).isEqualTo(smallNearby.size() + smallOnline.size());
        assertThat(JsonPath.<Integer>read(small, "$.total")).isEqualTo(JsonPath.<Integer>read(small, "$.returned"));
        assertThat(JsonPath.<Boolean>read(small, "$.hasMore")).isFalse();

        // Default 10 km radius with limit=0 clamped to 1 returns the single best entry of the global stream.
        String limited = getJson(BASE + "&limit=0");
        int limitedReturned = JsonPath.read(limited, "$.returned");
        assertThat(JsonPath.<Integer>read(limited, "$.radiusMetres")).isEqualTo(10_000);
        assertThat(limitedReturned).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(limited, "$.total")).isGreaterThan(1);
        assertThat(JsonPath.<Boolean>read(limited, "$.hasMore")).isTrue();
        assertThat(JsonPath.<Integer>read(limited, "$.nextOffset")).isEqualTo(1);
        assertThat(
            strings(limited, "$.nearby[*].offerKey").size() + strings(limited, "$.online[*].offerKey").size()
        ).isEqualTo(1);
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
        assertThat(JsonPath.<Integer>read(grocery, "$.total")).isEqualTo(8);
        // The legacy `categories` enum filter is mirrored on rows only; `applied.category` echoes taxonomy codes.
        assertThat(strings(grocery, "$.applied.category[*]")).isEmpty();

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
        assertThat(strings(comma, "$.online[*].offerKey"))
            .contains("seed-stc-grintahub-grintahub")
            .doesNotContain("seed-tamimi-markets-weekly-flyer");

        String repeated = getJson(BASE + "&cardProductIds=" + stc + "&cardProductIds=" + alRajhi);
        assertThat(strings(repeated, "$.nearby[*].offerKey")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(repeated, "$.online[*].offerKey"))
            .contains("seed-stc-grintahub-grintahub")
            .doesNotContain("seed-tamimi-markets-weekly-flyer");

        String legacy = getJson(BASE + "&cardProductId=" + stc);
        assertThat(strings(legacy, "$.nearby[*].offerKey")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(legacy, "$.online[*].offerKey"))
            .contains("seed-stc-grintahub-grintahub")
            .doesNotContain("seed-tamimi-markets-weekly-flyer");
    }

    @Test
    void clamps_offset_and_accepts_merchant_ids_and_issuers_filters() {
        String full = getJson(BASE);
        List<String> fullNearby = strings(full, "$.nearby[*].offerKey");
        List<String> fullOnline = strings(full, "$.online[*].offerKey");

        String negativeOffset = getJson(BASE + "&offset=-25");
        assertThat(strings(negativeOffset, "$.nearby[*].offerKey")).containsExactlyElementsOf(fullNearby);
        assertThat(strings(negativeOffset, "$.online[*].offerKey")).containsExactlyElementsOf(fullOnline);
        assertThat(JsonPath.<Integer>read(negativeOffset, "$.nextOffset")).isEqualTo(JsonPath.<Integer>read(full, "$.nextOffset"));

        String clampedHigh = getJson(BASE + "&offset=99999&limit=10");
        assertThat(strings(clampedHigh, "$.nearby[*].offerKey")).isEmpty();
        assertThat(strings(clampedHigh, "$.online[*].offerKey")).isEmpty();
        assertThat(JsonPath.<Integer>read(clampedHigh, "$.returned")).isZero();
        assertThat(JsonPath.<Integer>read(clampedHigh, "$.nextOffset")).isEqualTo(2_000);
        assertThat(JsonPath.<Boolean>read(clampedHigh, "$.hasMore")).isFalse();

        Long tamimiId = merchantIdForOffer("seed-tamimi-markets-weekly-flyer");
        String byMerchant = getJson(BASE + "&merchantIds=" + tamimiId);
        assertThat(strings(byMerchant, "$.nearby[*].offerKey"))
            .contains("seed-tamimi-markets-weekly-flyer")
            .doesNotContain("entertainer-ksa-roka-1", "seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(strings(byMerchant, "$.online[*].offerKey"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-panda-tamara-sukkary-rutab-500g");
        assertThat(strings(byMerchant, "$.applied.merchantIds[*]")).containsExactly(String.valueOf(tamimiId));

        String byIssuer = webTestClient
            .get()
            .uri(builder ->
                builder
                    .path("/api/offers/nearby")
                    .queryParam("lat", 24.7136)
                    .queryParam("lon", 46.6753)
                    .queryParam("issuers", "STC Bank")
                    .build()
            )
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(strings(byIssuer, "$.nearby[*].offerKey"))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1");
        assertThat(strings(byIssuer, "$.online[*].offerKey")).doesNotContain("seed-webook-riyad-15-off");
        assertThat(strings(byIssuer, "$.applied.issuers[*]")).containsExactly("STC Bank");
    }

    @Test
    void rejects_invalid_browse_filters() {
        webTestClient.get().uri(BASE + "&categories=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&categories=DINING,INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&eligibilityKind=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=abc").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=1,abc").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&merchantIds=abc").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&countryCode=SAU").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&countryCode=1").exchange().expectStatus().isBadRequest();
    }

    @Test
    void brand_keys_filter_returns_only_offers_for_that_brand() {
        brands.importBundled().block();
        SeedFixture.ensureImported(registry, offers).block();

        String tamimi = getJson(BASE + "&brandKeys=tamimi");
        assertThat(strings(tamimi, "$.nearby[*].offerKey"))
            .containsExactlyInAnyOrder(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(strings(tamimi, "$.online[*].offerKey")).isEmpty();

        String both = getJson(BASE + "&brandKeys=PANDA,tamimi");
        assertThat(strings(both, "$.nearby[*].offerKey"))
            .containsExactlyInAnyOrder(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(strings(both, "$.online[*].offerKey")).hasSize(5).allMatch(key -> key.startsWith("seed-panda-"));

        String unknown = getJson(BASE + "&brandKeys=not-a-brand");
        assertThat(strings(unknown, "$.nearby[*].offerKey")).isEmpty();
        assertThat(strings(unknown, "$.online[*].offerKey")).isEmpty();
        assertThat(JsonPath.<Integer>read(unknown, "$.total")).isZero();

        String blankAndKnown = getJson(BASE + "&brandKeys=,tamimi");
        assertThat(strings(blankAndKnown, "$.nearby[*].offerKey")).hasSize(3);
    }
}

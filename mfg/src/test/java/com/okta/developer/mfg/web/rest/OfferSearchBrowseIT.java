package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferSearchBrowseIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    private static final Set<String> CORE_KEYS = Set.of(
        "seed-webook-riyad-15-off",
        "seed-tktah-up-to-70-off",
        "seed-stc-sulalat-coffee-sulalat-coffee",
        "seed-stc-abla-roastery-alsalman",
        "seed-stc-grintahub-grintahub",
        "entertainer-ksa-roka-1",
        "entertainer-ksa-black-tap-1",
        "seed-tamimi-markets-weekly-flyer",
        "seed-tamimi-markets-sa-weekly-flyer",
        "seed-tamimi-markets-weekly-offers",
        "seed-panda-tamara-sukkary-rutab-500g",
        "seed-panda-tamara-date-paste-1kg",
        "seed-panda-dates-palms-sabbakah-1kg",
        "seed-panda-tamaraa-dates-nabtat-ali-1kg",
        "seed-panda-tamara-dates-sukkary-rutab-1kg"
    );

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

    private String getWithQ(String q) {
        return webTestClient
            .get()
            .uri(builder ->
                builder
                    .path("/api/offers/nearby")
                    .queryParam("lat", 24.7136)
                    .queryParam("lon", 46.6753)
                    .queryParam("q", q)
                    .build()
            )
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    }

    private static List<String> keys(String json, String group) {
        return strings(json, "$." + group + "[*].offerKey");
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
    void anonymous_nearby_serves_background_and_core_offers() {
        String json = getJson(BASE);
        List<String> nearby = keys(json, "nearby");
        List<String> online = keys(json, "online");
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
        // Expired and unplaceable seed rows stay excluded by the serving predicate and group shape.
        assertThat(nearby).doesNotContain("seed-stc-grintahub-grintahub", "seed-equal-cafe-10-off", "seed-bed-quarter-30-off");
        assertThat(online).doesNotContain("seed-stc-grintahub-grintahub", "seed-equal-cafe-10-off", "seed-bed-quarter-30-off");
        assertThat(nearby).doesNotContainAnyElementsOf(online);
        assertThat(strings(json, "$.nearby[*].sourceUrl")).allMatch(url -> url != null && !url.isBlank());
        assertThat(strings(json, "$.online[*].sourceUrl")).allMatch(url -> url != null && !url.isBlank());
        assertThat(nearby).allMatch(key -> key.startsWith("seed-") || key.startsWith("entertainer-"));
    }

    @Test
    void categories_filter_returns_only_the_selected_categories() {
        String grocery = getJson(BASE + "&categories=GROCERY");
        assertThat(keys(grocery, "nearby")).contains(
            "seed-tamimi-markets-weekly-flyer",
            "seed-tamimi-markets-sa-weekly-flyer",
            "seed-tamimi-markets-weekly-offers"
        );
        assertThat(keys(grocery, "online")).contains(
            "seed-panda-tamara-sukkary-rutab-500g",
            "seed-panda-tamara-date-paste-1kg",
            "seed-panda-dates-palms-sabbakah-1kg",
            "seed-panda-tamaraa-dates-nabtat-ali-1kg",
            "seed-panda-tamara-dates-sukkary-rutab-1kg"
        );
        assertThat(strings(grocery, "$.nearby[*].category")).containsOnly("GROCERY");
        assertThat(strings(grocery, "$.online[*].category")).containsOnly("GROCERY");

        String dining = getJson(BASE + "&categories=DINING");
        assertThat(keys(dining, "nearby"))
            .contains("entertainer-ksa-roka-1", "entertainer-ksa-black-tap-1", "seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(keys(dining, "online")).contains("seed-stc-abla-roastery-alsalman");
        assertThat(strings(dining, "$.nearby[*].category")).containsOnly("DINING");
        assertThat(strings(dining, "$.online[*].category")).containsOnly("DINING");

        String repeated = getJson(BASE + "&categories=DINING&categories=GROCERY");
        assertThat(keys(repeated, "nearby")).contains(
            "seed-tamimi-markets-weekly-flyer",
            "entertainer-ksa-roka-1",
            "seed-stc-sulalat-coffee-sulalat-coffee"
        );
        assertThat(keys(repeated, "online")).contains(
            "seed-panda-tamara-sukkary-rutab-500g",
            "seed-stc-abla-roastery-alsalman"
        );
        assertThat(strings(repeated, "$.nearby[*].category")).allMatch(c -> c.equals("DINING") || c.equals("GROCERY"));

        String entertainment = getJson(BASE + "&categories=ENTERTAINMENT");
        assertThat(keys(entertainment, "online"))
            .contains("seed-webook-riyad-15-off", "seed-tktah-up-to-70-off")
            .doesNotContain("seed-panda-tamara-sukkary-rutab-500g", "seed-stc-abla-roastery-alsalman");
        assertThat(keys(entertainment, "nearby"))
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1");
        assertThat(strings(entertainment, "$.nearby[*].category")).allMatch("ENTERTAINMENT"::equals);
        assertThat(strings(entertainment, "$.online[*].category")).isNotEmpty().allMatch("ENTERTAINMENT"::equals);
    }

    @Test
    void q_matches_case_insensitively_in_english_and_arabic_and_escapes_like_wildcards() {
        assertThat(keys(getWithQ("weekly"), "nearby"))
            .containsExactly(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(keys(getWithQ("WEEKLY"), "nearby")).hasSize(3);
        assertThat(keys(getWithQ("weekly"), "online")).isEmpty();

        String webook = getWithQ("WEBOOK");
        assertThat(keys(webook, "online")).containsExactly("seed-webook-riyad-15-off");
        assertThat(keys(webook, "nearby")).isEmpty();

        // Arabic title/summary/merchant matching through a controlled CORE ONLINE fixture.
        Long merchantId = Fixtures.insertMerchant(db, "q-probe-ar", "Q Probe", "هلهل", "DINING", null, null, null, null);
        Long arOffer = Fixtures.insertOffer(
            db,
            "q-probe-ar-offer",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Q Probe Ar",
            "زقزق",
            "plain summary",
            "قنقن",
            OfferCategory.DINING,
            OfferChannel.ONLINE,
            null,
            null,
            null,
            null,
            "https://example.test/offers/q-probe-ar-offer",
            LocalDateTime.of(2026, 12, 18, 0, 0),
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            null
        );
        Fixtures.insertRule(db, arOffer, com.okta.developer.mfg.domain.enumeration.EligibilityKind.NONE, null, null, null, null, null, null, null);
        Long otherMerchantId = Fixtures.insertMerchant(db, "q-probe-en", "Q Probe Other", null, "DINING", null, null, null, null);
        Long otherOffer = Fixtures.insertOffer(
            db,
            "q-probe-other-offer",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Other probe",
            null,
            "no match here",
            null,
            OfferCategory.DINING,
            OfferChannel.ONLINE,
            null,
            null,
            null,
            null,
            "https://example.test/offers/q-probe-other-offer",
            LocalDateTime.of(2026, 12, 18, 0, 0),
            "MEDIUM",
            null,
            null,
            null,
            otherMerchantId,
            null
        );
        Fixtures.insertRule(db, otherOffer, com.okta.developer.mfg.domain.enumeration.EligibilityKind.NONE, null, null, null, null, null, null, null);

        assertThat(keys(getWithQ("زقزق"), "online")).containsExactly("q-probe-ar-offer");
        assertThat(keys(getWithQ("قنقن"), "online")).containsExactly("q-probe-ar-offer");
        assertThat(keys(getWithQ("هلهل"), "online")).containsExactly("q-probe-ar-offer");

        // Blank q is ignored; underscore/percent are escaped literals, not wildcards.
        assertThat(keys(getWithQ("  "), "nearby")).contains(
            "seed-tamimi-markets-weekly-flyer",
            "seed-tamimi-markets-sa-weekly-flyer",
            "seed-tamimi-markets-weekly-offers",
            "entertainer-ksa-roka-1",
            "entertainer-ksa-black-tap-1",
            "seed-stc-sulalat-coffee-sulalat-coffee"
        );
        assertThat(keys(getWithQ("_"), "nearby")).isEmpty();
        assertThat(keys(getWithQ("_"), "online")).isEmpty();
        assertThat(keys(getWithQ("%"), "nearby")).contains("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(keys(getWithQ("%"), "online"))
            .contains(
                "seed-webook-riyad-15-off",
                "seed-tktah-up-to-70-off",
                "seed-stc-abla-roastery-alsalman"
            );
        assertThat(nearbyNotFound(getWithQ("zzzz-no-match"))).isTrue();
    }

    private static boolean nearbyNotFound(String json) {
        return strings(json, "$.nearby[*].offerKey").isEmpty() && strings(json, "$.online[*].offerKey").isEmpty();
    }

    @Test
    void card_product_ids_filter_matches_exact_or_scope_and_excludes_none_and_programme() {
        Long stc = cardProductId("STC Bank", "Platinum Credit Card");
        Long alRajhi = cardProductId("Al Rajhi Bank", "Platinum Credit Card");

        String stcOnly = getJson(BASE + "&cardProductIds=" + stc);
        assertThat(keys(stcOnly, "nearby"))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1", "entertainer-ksa-tgi-fridays-1");
        assertThat(keys(stcOnly, "online"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman", "seed-panda-tamara-sukkary-rutab-500g");

        String comma = getJson(BASE + "&cardProductIds=" + stc + "," + alRajhi);
        assertThat(keys(comma, "nearby"))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1");
        assertThat(keys(comma, "online"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman", "seed-panda-tamara-sukkary-rutab-500g");

        String repeated = getJson(BASE + "&cardProductIds=" + stc + "&cardProductIds=" + alRajhi);
        assertThat(keys(repeated, "nearby"))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1");
        assertThat(keys(repeated, "online"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman", "seed-panda-tamara-sukkary-rutab-500g");

        String unrelated = getJson(BASE + "&cardProductIds=" + alRajhi);
        assertThat(keys(unrelated, "nearby"))
            .doesNotContain("seed-stc-sulalat-coffee-sulalat-coffee", "seed-tamimi-markets-weekly-flyer");
        assertThat(keys(unrelated, "online"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman", "seed-panda-tamara-sukkary-rutab-500g");

        String legacy = getJson(BASE + "&cardProductId=" + stc);
        assertThat(keys(legacy, "nearby"))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain("seed-tamimi-markets-weekly-flyer", "entertainer-ksa-roka-1");
        assertThat(keys(legacy, "online"))
            .doesNotContain("seed-webook-riyad-15-off", "seed-stc-abla-roastery-alsalman", "seed-panda-tamara-sukkary-rutab-500g");
    }

    @Test
    void invalid_category_enum_or_card_product_ids_are_400() {
        webTestClient.get().uri(BASE + "&categories=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&categories=DINING,INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&eligibilityKind=INVALID").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=abc").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&cardProductIds=abc,1").exchange().expectStatus().isBadRequest();
    }
}

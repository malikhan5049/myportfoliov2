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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")
class OfferTaxonomyFilterIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    private Long grocery;
    private Long dining;
    private Long fashion;
    private Long shoppingGeneral;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        Long merchant = Fixtures.insertMerchant(db, "tax-filter-merchant", "Tax Filter Merchant", null, "GROCERY", null, null, null, null);
        Long branch = Fixtures.insertBranch(db, merchant, "Riyadh", "1 Taxonomy St", null, null, 24.7136, 46.6753);
        grocery = insertOffer(merchant, branch, "tax-filter-grocery", OfferCategory.GROCERY);
        dining = insertOffer(merchant, branch, "tax-filter-dining", OfferCategory.DINING);
        fashion = insertOffer(merchant, branch, "tax-filter-fashion", OfferCategory.SHOPPING);
        shoppingGeneral = insertOffer(merchant, branch, "tax-filter-shopping-general", OfferCategory.SHOPPING);

        tag(grocery, "food_drink.grocery", true);
        tag(grocery, "coupon_code", false);
        tag(dining, "food_drink.dining", true);
        tag(dining, "discount", false);
        tag(fashion, "shopping.fashion", true);
        tag(fashion, "card_offer", false);
        tag(shoppingGeneral, "shopping.general", true);
        tag(shoppingGeneral, "card_offer", false);
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private Long insertOffer(Long merchant, Long branch, String key, OfferCategory category) {
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Taxonomy filter " + key,
            null,
            "Taxonomy filter probe",
            null,
            category,
            OfferChannel.IN_STORE,
            null,
            null,
            null,
            "SAR",
            "https://example.test/offers/" + key,
            LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5),
            "HIGH",
            null,
            null,
            null,
            merchant,
            branch
        );
    }

    private void tag(Long offerId, String code, boolean primary) {
        db.sql(
            "INSERT INTO offer_taxonomy_term (offer_id, term_code, confidence, derived_by, taxonomy_version, is_primary) " +
                "VALUES (:offerId, :code, 0.900, 'RULES', 1, :primary)"
        )
            .bind("offerId", offerId)
            .bind("code", code)
            .bind("primary", primary)
            .fetch()
            .rowsUpdated()
            .block();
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

    private static List<String> offerKeys(String json) {
        List<String> keys = new ArrayList<>();
        List<?> nearby = JsonPath.read(json, "$.nearby[*].offerKey");
        List<?> online = JsonPath.read(json, "$.online[*].offerKey");
        if (nearby != null) {
            nearby.forEach(value -> keys.add(String.valueOf(value)));
        }
        if (online != null) {
            online.forEach(value -> keys.add(String.valueOf(value)));
        }
        return keys;
    }

    private static List<String> strings(String json, String path) {
        List<?> raw = JsonPath.read(json, path);
        return raw == null ? List.of() : raw.stream().map(String::valueOf).toList();
    }

    @Test
    void parent_category_includes_descendant_terms() {
        String json = getJson(BASE + "&category=food_drink");
        assertThat(offerKeys(json))
            .contains("tax-filter-grocery", "tax-filter-dining")
            .doesNotContain("tax-filter-fashion", "tax-filter-shopping-general");
        assertThat(strings(json, "$.applied.category[*]")).containsExactly("food_drink");
        assertThat(JsonPath.<Integer>read(json, "$.taxonomyVersion")).isEqualTo(1);
    }

    @Test
    void leaf_category_excludes_siblings_and_or_within_dimension_and_across_dimensions() {
        String either = getJson(BASE + "&category=food_drink.grocery,shopping.fashion");
        assertThat(offerKeys(either))
            .contains("tax-filter-grocery", "tax-filter-fashion")
            .doesNotContain("tax-filter-dining", "tax-filter-shopping-general");
        assertThat(strings(either, "$.applied.category[*]")).containsExactlyInAnyOrder("food_drink.grocery", "shopping.fashion");

        String both = getJson(BASE + "&category=food_drink.grocery,shopping.fashion&offerTypes=coupon_code");
        assertThat(offerKeys(both)).containsExactly("tax-filter-grocery");
        assertThat(strings(both, "$.applied.offerTypes[*]")).containsExactly("coupon_code");
    }

    @Test
    void deprecated_categories_enum_maps_to_v1_default_terms_when_taxonomy_enabled() {
        String json = getJson(BASE + "&categories=SHOPPING");
        assertThat(offerKeys(json)).containsExactly("tax-filter-shopping-general");
        assertThat(strings(json, "$.applied.category[*]")).isEmpty();
    }

    @Test
    void unknown_category_or_offer_type_code_is_400() {
        webTestClient
            .get()
            .uri(BASE + "&category=not_a_term")
            .exchange()
            .expectStatus()
            .isBadRequest();
        webTestClient
            .get()
            .uri(BASE + "&offerTypes=not_a_type")
            .exchange()
            .expectStatus()
            .isBadRequest();
        webTestClient
            .get()
            .uri(BASE + "&offerTypes=not_a_type")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(400);
    }

    @Test
    void summary_carries_category_paths_terms_offer_types_and_brand_key() {
        String json = getJson(BASE + "&category=food_drink.grocery");
        assertThat(JsonPath.<Integer>read(json, "$.taxonomyVersion")).isEqualTo(1);
        assertThat(JsonPath.<Boolean>read(json, "$.nearby[0].categoryTerms[0].isPrimary")).isTrue();
        assertThat(JsonPath.<String>read(json, "$.nearby[0].categoryTerms[0].code")).isEqualTo("food_drink.grocery");
        assertThat(strings(json, "$.nearby[0].categoryPaths[0][*]")).containsExactly("food_drink", "food_drink.grocery");
        assertThat(strings(json, "$.nearby[0].offerTypes[*]")).contains("coupon_code");
        assertThat((Object) JsonPath.read(json, "$.nearby[0].brandKey")).isNull();
    }

    @Test
    void detail_carries_taxonomy_terms_paths_and_offer_types_when_flag_on() {
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", grocery)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.categoryTerms[0].code")
            .isEqualTo("food_drink.grocery")
            .jsonPath("$.categoryTerms[0].isPrimary")
            .isEqualTo(true)
            .jsonPath("$.categoryPaths[0][0]")
            .isEqualTo("food_drink")
            .jsonPath("$.categoryPaths[0][1]")
            .isEqualTo("food_drink.grocery")
            .jsonPath("$.offerTypes[0]")
            .isEqualTo("coupon_code")
            .jsonPath("$.brandKey")
            .doesNotExist();
    }
}

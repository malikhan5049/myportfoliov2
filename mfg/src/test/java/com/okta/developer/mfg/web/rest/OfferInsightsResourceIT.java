package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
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
@TestPropertySource(properties = { "mfg.features.insights.enabled=true", "mfg.features.taxonomy.enabled=true" })
class OfferInsightsResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    private Long luluMerchant;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        db.sql("DELETE FROM offer_insights_snapshot").fetch().rowsUpdated().block();
        db.sql("INSERT INTO brand_registry (brand_key, canonical_name_en, canonical_name_ar) VALUES ('lulu', 'LuLu', 'LuLu AR')")
            .fetch()
            .rowsUpdated()
            .block();
        luluMerchant = Fixtures.insertMerchant(db, "insights-res-lulu", "LuLu Riyadh", "LuLu Riyadh AR", "GROCERY", null, null, null, null);
        db.sql("UPDATE merchant SET brand_key = 'lulu' WHERE id = :id").bind("id", luluMerchant).fetch().rowsUpdated().block();
        Long aeMerchant = Fixtures.insertMerchant(db, "insights-res-ae", "AE Market", "AE Market AR", "SHOPPING", null, null, null, null);
        Long card = Fixtures.insertCardProduct(db, "SAIB", "SAIB Insights Card", "VISA", "credit", "PLATINUM", null);

        Long saOffer = insertFreshOffer("insights-res-offer-sa", luluMerchant, "SA");
        Fixtures.insertRule(db, saOffer, EligibilityKind.CARD, card, null, null, null, null, "Card required", null);
        tag(saOffer, "food_drink.grocery", true);
        tag(saOffer, "coupon_code", false);

        Long aeOffer = insertFreshOffer("insights-res-offer-ae", aeMerchant, "AE");
        tag(aeOffer, "shopping.fashion", true);
        tag(aeOffer, "discount", false);
    }

    @AfterEach
    void purge() {
        db.sql("DELETE FROM offer_insights_snapshot").fetch().rowsUpdated().block();
        cleaner.purgeAll().block();
    }

    private Long insertFreshOffer(String key, Long merchantId, String countryCode) {
        Long id = Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Insights " + key,
            null,
            "Insights probe",
            null,
            OfferCategory.GROCERY,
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
            merchantId,
            null
        );
        db.sql("UPDATE offer SET country_code = :countryCode WHERE id = :id")
            .bind("countryCode", countryCode)
            .bind("id", id)
            .fetch()
            .rowsUpdated()
            .block();
        return id;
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
        return webTestClient.get().uri(uri).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    private static Map<String, Object> entryByCode(List<Map<String, Object>> entries, String code) {
        return entries
            .stream()
            .filter(entry -> code.equals(entry.get("code")))
            .findFirst()
            .orElseThrow();
    }

    private static long longValue(Object value) {
        return ((Number) value).longValue();
    }

    @Test
    void anonymous_get_returns_all_active_insights_shape_and_ignores_location_params() {
        String json = getJson("/api/offers/insights");

        assertThat(JsonPath.<String>read(json, "$.scope")).isEqualTo("ALL_ACTIVE");
        assertThat(JsonPath.<Object>read(json, "$.asOf")).isNotNull();
        assertThat(longValue(JsonPath.read(json, "$.totalOffers"))).isEqualTo(2L);
        assertThat(longValue(JsonPath.read(json, "$.totalStores"))).isEqualTo(2L);
        assertThat(longValue(JsonPath.read(json, "$.totalIssuers"))).isEqualTo(1L);

        List<Map<String, Object>> banks = JsonPath.read(json, "$.banks");
        assertThat(banks).hasSize(1);
        assertThat(banks.get(0)).containsKeys("issuer", "offerCount", "cardCount");
        assertThat(banks.get(0).get("issuer")).isEqualTo("SAIB");
        assertThat(longValue(banks.get(0).get("offerCount"))).isEqualTo(1L);
        assertThat(longValue(banks.get(0).get("cardCount"))).isEqualTo(1L);

        List<Map<String, Object>> stores = JsonPath.read(json, "$.stores");
        assertThat(stores).hasSize(2);
        stores.forEach(store -> assertThat(store).containsKeys("merchantId", "merchantSlug", "nameEn", "nameAr", "offerCount"));
        Map<String, Object> lulu = stores
            .stream()
            .filter(store -> "lulu".equals(store.get("brandKey")))
            .findFirst()
            .orElseThrow();
        assertThat(longValue(lulu.get("merchantId"))).isEqualTo(luluMerchant);
        assertThat(lulu.get("merchantSlug")).isEqualTo("insights-res-lulu");
        assertThat(lulu.get("brandKey")).isEqualTo("lulu");
        assertThat(lulu.get("nameEn")).isEqualTo("LuLu");
        assertThat(lulu.get("nameAr")).isEqualTo("LuLu AR");
        assertThat(longValue(lulu.get("offerCount"))).isEqualTo(1L);
        Map<String, Object> aeStore = stores
            .stream()
            .filter(store -> "insights-res-ae".equals(store.get("merchantSlug")))
            .findFirst()
            .orElseThrow();
        assertThat(aeStore.get("nameEn")).isEqualTo("AE Market");
        assertThat(aeStore.get("nameAr")).isEqualTo("AE Market AR");

        List<Map<String, Object>> categories = JsonPath.read(json, "$.categories");
        assertThat(categories).isNotEmpty();
        categories.forEach(entry -> assertThat(entry).containsKeys("code", "offerCount"));
        assertThat(longValue(entryByCode(categories, "food_drink").get("offerCount"))).isEqualTo(1L);
        assertThat(longValue(entryByCode(categories, "food_drink.grocery").get("offerCount"))).isEqualTo(1L);
        assertThat(longValue(entryByCode(categories, "shopping.fashion").get("offerCount"))).isEqualTo(1L);

        List<Map<String, Object>> offerTypes = JsonPath.read(json, "$.offerTypes");
        assertThat(offerTypes).isNotEmpty();
        offerTypes.forEach(entry -> assertThat(entry).containsKeys("code", "offerCount"));
        assertThat(longValue(entryByCode(offerTypes, "coupon_code").get("offerCount"))).isEqualTo(1L);
        assertThat(longValue(entryByCode(offerTypes, "discount").get("offerCount"))).isEqualTo(1L);

        String withLocation = getJson("/api/offers/insights?lat=24.7136&lon=46.6753&radius=10000");
        assertThat(JsonPath.<String>read(withLocation, "$.scope")).isEqualTo("ALL_ACTIVE");
        assertThat(longValue(JsonPath.read(withLocation, "$.totalOffers"))).isEqualTo(2L);
    }

    @Test
    void invalid_country_code_is_400_and_country_code_narrows() {
        webTestClient
            .get()
            .uri("/api/offers/insights?countryCode=SAU")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(400);

        String saJson = getJson("/api/offers/insights?countryCode=SA");
        assertThat(longValue(JsonPath.read(saJson, "$.totalOffers"))).isEqualTo(1L);
        assertThat(longValue(JsonPath.read(saJson, "$.totalStores"))).isEqualTo(1L);
        assertThat(longValue(JsonPath.read(saJson, "$.totalIssuers"))).isEqualTo(1L);

        List<Map<String, Object>> stores = JsonPath.read(saJson, "$.stores");
        assertThat(stores).hasSize(1);
        assertThat(stores.get(0).get("merchantSlug")).isEqualTo("insights-res-lulu");
        assertThat(stores.get(0).get("brandKey")).isEqualTo("lulu");

        List<Map<String, Object>> categories = JsonPath.read(saJson, "$.categories");
        assertThat(categories)
            .extracting(entry -> entry.get("code"))
            .contains("food_drink.grocery")
            .doesNotContain("shopping.fashion");
        List<Map<String, Object>> offerTypes = JsonPath.read(saJson, "$.offerTypes");
        assertThat(offerTypes)
            .extracting(entry -> entry.get("code"))
            .contains("coupon_code")
            .doesNotContain("discount");

        String lowercaseJson = getJson("/api/offers/insights?countryCode=sa");
        assertThat(longValue(JsonPath.read(lowercaseJson, "$.totalOffers"))).isEqualTo(1L);
    }
}

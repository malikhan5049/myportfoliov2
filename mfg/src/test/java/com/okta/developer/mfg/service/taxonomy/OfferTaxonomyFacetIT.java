package com.okta.developer.mfg.service.taxonomy;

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
import java.util.LinkedHashMap;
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
@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")
class OfferTaxonomyFacetIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        Long merchant = Fixtures.insertMerchant(db, "tax-facet-merchant", "Tax Facet Merchant", null, "GROCERY", null, null, null, null);
        Long branch = Fixtures.insertBranch(db, merchant, "Riyadh", "3 Taxonomy St", null, null, 24.7136, 46.6753);
        // Offer A: two DOMAIN leaves under food_drink plus shopping.general; coupon_code + discount.
        Long offerA = insertOffer(merchant, branch, "facet-grocery-a", OfferCategory.GROCERY);
        tag(offerA, "food_drink.grocery", true);
        tag(offerA, "food_drink.cafe", false);
        tag(offerA, "shopping.general", false);
        tag(offerA, "coupon_code", false);
        tag(offerA, "discount", false);
        // Offer B: grocery + shopping.general; coupon_code.
        Long offerB = insertOffer(merchant, branch, "facet-grocery-b", OfferCategory.GROCERY);
        tag(offerB, "food_drink.grocery", true);
        tag(offerB, "shopping.general", false);
        tag(offerB, "coupon_code", false);
        // Offer E: outside grocery on purpose, coupon_code only.
        Long offerE = insertOffer(merchant, branch, "facet-health-e", OfferCategory.HEALTH);
        tag(offerE, "health_beauty.general", true);
        tag(offerE, "coupon_code", false);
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
            "Taxonomy facet " + key,
            null,
            "Taxonomy facet probe",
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

    private static Map<String, Long> facetCounts(String json, String dimension) {
        List<Map<String, Object>> entries = JsonPath.read(json, "$.facets." + dimension);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map<String, Object> entry : entries) {
            counts.put(String.valueOf(entry.get("code")), ((Number) entry.get("count")).longValue());
        }
        return counts;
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

    private long activeTermCount(String dimension) {
        Long count = db
            .sql("SELECT COUNT(*) FROM taxonomy_term WHERE dimension = :dimension AND active = true")
            .bind("dimension", dimension)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        return count == null ? 0 : count;
    }

    @Test
    void facets_count_distinct_offers_including_ancestors_and_zero_count_terms() {
        String json = getJson(BASE);
        Map<String, Long> domain = facetCounts(json, "domain");
        // Offer A has two leaves under food_drink (grocery + cafe) and must count once under food_drink.
        assertThat(domain)
            .containsEntry("food_drink", 2L)
            .containsEntry("food_drink.grocery", 2L)
            .containsEntry("food_drink.cafe", 1L)
            .containsEntry("shopping.general", 2L)
            .containsEntry("health_beauty.general", 1L)
            .containsEntry("travel.flights", 0L);
        assertThat(domain).hasSize((int) activeTermCount("DOMAIN"));
        Map<String, Long> offerType = facetCounts(json, "offerType");
        assertThat(offerType)
            .containsEntry("coupon_code", 3L)
            .containsEntry("discount", 1L)
            .containsEntry("card_offer", 0L)
            .containsEntry("other_offer", 0L);
        assertThat(offerType).hasSize((int) activeTermCount("OFFER_TYPE"));
        // Zero-count travel.flights is present in the raw JSON entries.
        List<String> zeroCodes = JsonPath.read(json, "$.facets.domain[?(@.count == 0)].code");
        assertThat(zeroCodes).contains("travel.flights");
    }

    @Test
    void facets_apply_the_other_dimension_filter_but_not_their_own() {
        String json = getJson(BASE + "&category=food_drink.grocery&offerTypes=coupon_code");
        assertThat(offerKeys(json)).containsExactlyInAnyOrder("facet-grocery-a", "facet-grocery-b");

        // Domain facet ignores the category selection (offer E outside grocery still counts via coupon_code)
        // and applies the offerTypes filter.
        assertThat(facetCounts(json, "domain"))
            .containsEntry("food_drink.grocery", 2L)
            .containsEntry("food_drink", 2L)
            .containsEntry("shopping.general", 2L)
            .containsEntry("health_beauty.general", 1L)
            .containsEntry("travel.flights", 0L);

        // Offer-type facet ignores the offerTypes selection (discount only on offer A still counts)
        // and applies the category filter (offer E's coupon_code is excluded).
        assertThat(facetCounts(json, "offerType"))
            .containsEntry("coupon_code", 2L)
            .containsEntry("discount", 1L)
            .containsEntry("card_offer", 0L);
    }

    @Test
    void facets_are_independent_of_limit_and_offset() {
        String one = getJson(BASE + "&limit=1");
        String fifty = getJson(BASE + "&limit=50");
        String shifted = getJson(BASE + "&limit=1&offset=2");
        assertThat(JsonPath.<Integer>read(one, "$.returned")).isEqualTo(1);
        assertThat((Object) JsonPath.read(one, "$.facets")).isEqualTo(JsonPath.read(fifty, "$.facets"));
        assertThat((Object) JsonPath.read(shifted, "$.facets")).isEqualTo(JsonPath.read(fifty, "$.facets"));
    }
}

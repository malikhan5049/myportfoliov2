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
class OfferTaxonomyFlagOffIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    private Long offerId;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        Long merchant = Fixtures.insertMerchant(db, "tax-off-merchant", "Tax Off Merchant", null, "GROCERY", null, null, null, null);
        Long branch = Fixtures.insertBranch(db, merchant, "Riyadh", "2 Taxonomy St", null, null, 24.7136, 46.6753);
        offerId = Fixtures.insertOffer(
            db,
            "tax-off-offer",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Taxonomy flag off offer",
            null,
            "Taxonomy flag off probe",
            null,
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            null,
            null,
            null,
            "SAR",
            "https://example.test/offers/tax-off-offer",
            LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5),
            "HIGH",
            null,
            null,
            null,
            merchant,
            branch
        );
        // Rows exist even though the flag is off; the API must not expose them.
        tag("food_drink.grocery", true);
        tag("coupon_code", false);
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private void tag(String code, boolean primary) {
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

    @Test
    void taxonomy_flag_off_rejects_category_and_offer_types_with_error_key() {
        webTestClient
            .get()
            .uri(BASE + "&category=food_drink")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody()
            .jsonPath("$.errorKey")
            .isEqualTo("taxonomy_disabled")
            .jsonPath("$.detail")
            .isEqualTo("taxonomy_disabled");
        webTestClient
            .get()
            .uri(BASE + "&offerTypes=coupon_code")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody()
            .jsonPath("$.errorKey")
            .isEqualTo("taxonomy_disabled");
    }

    @Test
    void taxonomy_flag_off_returns_empty_taxonomy_fields_and_empty_facets() {
        String json = webTestClient
            .get()
            .uri(BASE)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(JsonPath.<Integer>read(json, "$.taxonomyVersion")).isZero();
        assertThat(JsonPath.<List<?>>read(json, "$.facets.domain")).isEmpty();
        assertThat(JsonPath.<List<?>>read(json, "$.facets.offerType")).isEmpty();
        assertThat(JsonPath.<List<?>>read(json, "$.nearby[0].categoryPaths")).isEmpty();
        assertThat(JsonPath.<List<?>>read(json, "$.nearby[0].categoryTerms")).isEmpty();
        assertThat(JsonPath.<List<?>>read(json, "$.nearby[0].offerTypes")).isEmpty();
        assertThat((Object) JsonPath.read(json, "$.nearby[0].brandKey")).isNull();
        // The legacy enum filter still applies when the taxonomy flag is off.
        String legacy = webTestClient
            .get()
            .uri(BASE + "&categories=GROCERY")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(JsonPath.<List<String>>read(legacy, "$.nearby[*].offerKey")).containsExactly("tax-off-offer");
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", offerId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.categoryPaths.length()")
            .isEqualTo(0)
            .jsonPath("$.categoryTerms.length()")
            .isEqualTo(0)
            .jsonPath("$.offerTypes.length()")
            .isEqualTo(0)
            .jsonPath("$.brandKey")
            .doesNotExist();
    }
}

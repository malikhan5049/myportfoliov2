package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
class PublicCatalogueResourceIT {

    private static final Set<String> CARD_VIEW_FIELDS = Set.of("id", "issuer", "nameEn", "nameAr", "network", "type", "tier", "imageUrl");
    private static final Set<String> FORBIDDEN_CARD_FIELDS = Set.of(
        "pan",
        "cardNumber",
        "cvv",
        "secret",
        "holder",
        "userId",
        "userCardses",
        "eligibilityRuleses"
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

    @Autowired
    SaleSeasonRepository saleSeasons;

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
        return webTestClient.get().uri(uri).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    @Test
    @SuppressWarnings("unchecked")
    void anonymous_card_products_catalogue_returns_all_products_with_view_fields_only() {
        String json = getJson("/api/public/card-products");
        List<?> raw = JsonPath.read(json, "$");
        assertThat(raw).hasSize(12);
        List<Long> ids = new ArrayList<>();
        for (Object item : raw) {
            assertThat(item).isInstanceOf(java.util.Map.class);
            java.util.Map<String, Object> row = (java.util.Map<String, Object>) item;
            assertThat(CARD_VIEW_FIELDS).containsAll(row.keySet());
            assertThat(row.keySet()).doesNotContainAnyElementsOf(FORBIDDEN_CARD_FIELDS);
            assertThat(row.get("id")).isNotNull();
            assertThat(row.get("issuer")).isNotNull();
            assertThat(row.get("nameEn")).isNotNull();
            ids.add(Long.valueOf(String.valueOf(row.get("id"))));
        }
        assertThat(ids).isSorted();

        java.util.Map<String, Object> stc = raw
            .stream()
            .map(item -> (java.util.Map<String, Object>) item)
            .filter(row -> "STC Bank".equals(row.get("issuer")) && "Platinum Credit Card".equals(row.get("nameEn")))
            .findFirst()
            .orElseThrow();
        assertThat(stc.get("type")).isEqualTo("credit");
        assertThat(stc.get("tier")).isEqualTo("platinum");

        Long stcId = Fixtures.cardProductId(db, "STC Bank", "Platinum Credit Card");
        webTestClient
            .get()
            .uri("/api/public/card-products/{id}", stcId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.id")
            .isEqualTo(stcId)
            .jsonPath("$.issuer")
            .isEqualTo("STC Bank")
            .jsonPath("$.nameEn")
            .isEqualTo("Platinum Credit Card")
            .jsonPath("$.type")
            .isEqualTo("credit")
            .jsonPath("$.tier")
            .isEqualTo("platinum");

        webTestClient.get().uri("/api/public/card-products/999999999").exchange().expectStatus().isNotFound();
    }

    @Test
    void anonymous_sale_seasons_catalogue_lists_inserted_rows_and_get_by_id() {
        SaleSeason first = saleSeasons
            .save(
                new SaleSeason()
                    .key("probe-season-one")
                    .nameEn("Probe Season One")
                    .nameAr("موسم أول")
                    .startDate(LocalDate.of(2027, 2, 8))
                    .endDate(LocalDate.of(2027, 3, 8))
                    .region("KSA")
                    .confidence(OfferConfidence.HIGH)
                    .sourceUrl("https://example.org/seasons/probe")
                    .lastVerifiedAt(Instant.parse("2026-12-25T00:00:00Z"))
                    .notes("probe note")
            )
            .block();
        SaleSeason second = saleSeasons
            .save(
                new SaleSeason()
                    .key("probe-season-two")
                    .nameEn("Probe Season Two")
                    .nameAr("موسم ثاني")
                    .startDate(LocalDate.of(2027, 9, 23))
                    .endDate(LocalDate.of(2027, 9, 23))
                    .region("KSA")
            )
            .block();
        assertThat(first).isNotNull();
        assertThat(second).isNotNull();

        String json = getJson("/api/public/sale-seasons");
        List<?> raw = JsonPath.read(json, "$");
        assertThat(raw).hasSize(2);
        List<String> keys = ((List<?>) JsonPath.read(json, "$[*].key")).stream().map(String::valueOf).toList();
        assertThat(keys).containsExactly("probe-season-one", "probe-season-two");

        webTestClient
            .get()
            .uri("/api/public/sale-seasons/{id}", first.getId())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.id")
            .isEqualTo(first.getId())
            .jsonPath("$.key")
            .isEqualTo("probe-season-one")
            .jsonPath("$.nameEn")
            .isEqualTo("Probe Season One")
            .jsonPath("$.nameAr")
            .isEqualTo("موسم أول")
            .jsonPath("$.startDate")
            .isEqualTo("2027-02-08")
            .jsonPath("$.endDate")
            .isEqualTo("2027-03-08")
            .jsonPath("$.region")
            .isEqualTo("KSA")
            .jsonPath("$.confidence")
            .isEqualTo("HIGH")
            .jsonPath("$.sourceUrl")
            .isEqualTo("https://example.org/seasons/probe")
            .jsonPath("$.lastVerifiedAt")
            .isEqualTo("2026-12-25T00:00:00Z");

        webTestClient.get().uri("/api/public/sale-seasons/999999999").exchange().expectStatus().isNotFound();
    }
}

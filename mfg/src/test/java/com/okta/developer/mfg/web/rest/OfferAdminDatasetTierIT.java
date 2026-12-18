package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import tools.jackson.databind.ObjectMapper;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.OfferDTO;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.SeedPaths;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * HTTP-level proof that generated admin CRUD round-trips {@code dataset_tier}: omitted JSON property defaults on
 * create, preserves the existing tier on PUT/PATCH, an explicit tier (CORE or BACKGROUND) persists, and GET exposes it.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class OfferAdminDatasetTierIT {

    private static final String API = "/api/offers";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    ObjectMapper om;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    BranchRegistryImportService registry;

    private Long merchantId;

    @BeforeEach
    void setUp() {
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
        merchantId = db
            .sql("SELECT id FROM merchant WHERE slug = 'barbar'")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @AfterEach
    void tearDown() {
        cleaner.purgeAll().block();
    }

    private Map<String, Object> offerBody(String offerKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offerKey", offerKey);
        body.put("titleEn", "Admin tier probe");
        body.put("channel", "IN_STORE");
        body.put("category", "DINING");
        body.put("status", "ACTIVE");
        body.put("sourceTier", "SEED");
        body.put("sourceUrl", "https://example.test/offers/" + offerKey);
        body.put("lastVerifiedAt", "2026-12-13T00:00:00Z");
        body.put("currency", "SAR");
        body.put("merchant", Map.of("id", merchantId));
        return body;
    }

    private OfferDTO postOffer(String offerKey, DatasetTier datasetTier) throws Exception {
        Map<String, Object> body = offerBody(offerKey);
        if (datasetTier != null) {
            body.put("datasetTier", datasetTier.name());
        }
        return webTestClient
            .post()
            .uri(API)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(body))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();
    }

    private String storedTier(String offerKey) {
        return db
            .sql("SELECT dataset_tier FROM offer WHERE offer_key = :key")
            .bind("key", offerKey)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    @Test
    void post_without_dataset_tier_defaults_to_background_and_get_exposes_it() throws Exception {
        String key = "tier-admin-probe-post-default";
        OfferDTO created = postOffer(key, null);
        assertThat(created.getId()).isNotNull();
        assertThat(created.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(storedTier(key)).isEqualTo("BACKGROUND");

        OfferDTO fetched = webTestClient
            .get()
            .uri(API + "/{id}", created.getId())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();
        assertThat(fetched.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
    }

    @Test
    void post_with_core_persists_and_get_exposes_core() throws Exception {
        String key = "tier-admin-probe-post-core";
        OfferDTO created = postOffer(key, DatasetTier.CORE);
        assertThat(created.getDatasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(storedTier(key)).isEqualTo("CORE");

        OfferDTO fetched = webTestClient
            .get()
            .uri(API + "/{id}", created.getId())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();
        assertThat(fetched.getDatasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void patch_with_a_body_omitting_dataset_tier_preserves_core() throws Exception {
        String key = "tier-admin-probe-patch-omitted";
        OfferDTO created = postOffer(key, DatasetTier.CORE);
        assertThat(created.getDatasetTier()).isEqualTo(DatasetTier.CORE);

        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("id", created.getId());
        patch.put("titleEn", "Patched title");
        OfferDTO patched = webTestClient
            .patch()
            .uri(API + "/{id}", created.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(patch))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();

        assertThat(patched.getDatasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(patched.getTitleEn()).isEqualTo("Patched title");
        assertThat(storedTier(key)).isEqualTo("CORE");
    }

    @Test
    void patch_with_an_explicit_background_changes_the_tier() throws Exception {
        String key = "tier-admin-probe-patch-background";
        OfferDTO created = postOffer(key, DatasetTier.CORE);

        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("id", created.getId());
        patch.put("datasetTier", "BACKGROUND");
        OfferDTO patched = webTestClient
            .patch()
            .uri(API + "/{id}", created.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(patch))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();

        assertThat(patched.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(storedTier(key)).isEqualTo("BACKGROUND");
    }

    @Test
    void put_with_core_preserves_core_and_put_without_tier_also_preserves_core() throws Exception {
        String key = "tier-admin-probe-put";
        OfferDTO created = postOffer(key, DatasetTier.CORE);

        Map<String, Object> putWithCore = offerBody(key);
        putWithCore.put("id", created.getId());
        putWithCore.put("titleEn", "Updated via PUT");
        putWithCore.put("datasetTier", "CORE");
        OfferDTO put = webTestClient
            .put()
            .uri(API + "/{id}", created.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(putWithCore))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();
        assertThat(put.getDatasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(storedTier(key)).isEqualTo("CORE");

        Map<String, Object> putWithoutTier = offerBody(key);
        putWithoutTier.put("id", created.getId());
        putWithoutTier.put("titleEn", "Updated again via PUT");
        OfferDTO putDefault = webTestClient
            .put()
            .uri(API + "/{id}", created.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(putWithoutTier))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();
        assertThat(putDefault.getDatasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(putDefault.getTitleEn()).isEqualTo("Updated again via PUT");
        assertThat(storedTier(key)).isEqualTo("CORE");
    }

    @Test
    void put_with_an_explicit_background_changes_the_tier() throws Exception {
        String key = "tier-admin-probe-put-background";
        OfferDTO created = postOffer(key, DatasetTier.CORE);

        Map<String, Object> putWithBackground = offerBody(key);
        putWithBackground.put("id", created.getId());
        putWithBackground.put("datasetTier", "BACKGROUND");
        OfferDTO put = webTestClient
            .put()
            .uri(API + "/{id}", created.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(putWithBackground))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();

        assertThat(put.getDatasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(storedTier(key)).isEqualTo("BACKGROUND");
    }
}

package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.SeedPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * The admin-only CSV import endpoint.
 *
 * <p>Three access outcomes are pinned here: an anonymous request is a 401 before the method runs, an authenticated
 * non-admin is a 403 from the {@code /api/admin/**} rule, and an admin's upload is a 200 carrying the
 * {@link com.okta.developer.mfg.service.importer.ImportReport}.
 *
 * <p>Probe rows are removed before every test so the counts below never depend on test order, and the registry is
 * imported first: the probe rows are {@code PROGRAMME} rows pointing at {@code entertainer-ksa}, and a programme key
 * that resolves to nothing is a rejection - the behaviour under test elsewhere.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class AdminOfferImportResourceIT {

    private static final String URI = "/api/admin/offers/import";

    private static final List<String> COLUMNS = List.of(
        "offer_key",
        "source_tier",
        "dataset_tier",
        "source_url",
        "last_verified_at",
        "merchant_slug",
        "merchant_name_en",
        "merchant_name_ar",
        "category",
        "channel",
        "title_en",
        "title_ar",
        "summary_en",
        "summary_ar",
        "condition",
        "price_sar",
        "original_price_sar",
        "flyer_url",
        "flyer_pages",
        "city",
        "address_en",
        "address_ar",
        "latitude",
        "longitude",
        "phone",
        "website",
        "app_url",
        "deep_link",
        "eligibility_kind",
        "card_keys",
        "card_issuers",
        "card_networks",
        "card_types",
        "programme_key",
        "eligibility_text_en",
        "eligibility_text_ar",
        "valid_from",
        "valid_to",
        "days_of_week",
        "start_time",
        "end_time",
        "timezone",
        "confidence",
        "notes"
    );

    private static final String HEADER = String.join(",", COLUMNS) + "\n";

    private static String csvRow(String offerKey, String titleEn) {
        Map<String, String> cells = new LinkedHashMap<>();
        cells.put("offer_key", offerKey);
        cells.put("source_tier", "SEED");
        cells.put("source_url", "https://example.test/" + offerKey);
        cells.put("last_verified_at", "2026-12-13");
        cells.put("merchant_slug", "probe-merchant");
        cells.put("merchant_name_en", "Probe");
        cells.put("category", "DINING");
        cells.put("channel", "BOTH");
        cells.put("title_en", titleEn);
        cells.put("condition", "SERVICE");
        cells.put("eligibility_kind", "PROGRAMME");
        cells.put("programme_key", "entertainer-ksa");
        cells.put("timezone", "Asia/Riyadh");
        cells.put("confidence", "HIGH");
        return COLUMNS.stream().map(column -> cells.getOrDefault(column, "")).reduce((a, b) -> a + "," + b).orElse("") + "\n";
    }

    private static final String TWO_ROWS = HEADER + csvRow("admin-probe-a", "A") + csvRow("admin-probe-b", "B");

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void resetProbeRows() {
        // Every table this feature owns is emptied, so the probe rows and their merchant cannot collide with a
        // previous class's fixtures. The registry is imported directly: SeedFixture's registry-only form is a
        // once-per-JVM flag, and after a purge that flag would wrongly claim the programmes are already present.
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void anonymous_is_unauthorized() {
        webTestClient
            .post()
            .uri(URI)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .bodyValue(uploadBody(TWO_ROWS))
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithMockUser(username = "plain-user", authorities = AuthoritiesConstants.USER)
    void a_plain_user_is_forbidden() {
        webTestClient
            .post()
            .uri(URI)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .bodyValue(uploadBody(TWO_ROWS))
            .exchange()
            .expectStatus()
            .isForbidden();
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void an_admin_imports_two_rows_and_gets_the_report() {
        upload(TWO_ROWS)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(2)
            .jsonPath("$.created")
            .isEqualTo(2)
            .jsonPath("$.updated")
            .isEqualTo(0)
            .jsonPath("$.rejected")
            .isEqualTo(0)
            .jsonPath("$.rejections.length()")
            .isEqualTo(0)
            .jsonPath("$.warnings.MISSING_ARABIC")
            .isEqualTo(2);
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void a_second_upload_updates_instead_of_creating() {
        upload(TWO_ROWS).expectStatus().isOk();
        upload(TWO_ROWS)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.created")
            .isEqualTo(0)
            .jsonPath("$.updated")
            .isEqualTo(2)
            .jsonPath("$.rowsRead")
            .isEqualTo(2);
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void a_csv_without_the_required_columns_is_a_bad_request() {
        upload("wrong,headers\n1,2\n").expectStatus().isBadRequest();
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void the_shipped_file_imports_63_offers_and_a_second_upload_reports_63_updates() throws IOException {
        String seedCsv = Files.readString(SeedPaths.DIR.resolve("offers.csv"), StandardCharsets.UTF_8);

        upload(seedCsv)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(64)
            .jsonPath("$.created")
            .isEqualTo(63)
            .jsonPath("$.rejected")
            .isEqualTo(1)
            .jsonPath("$.rejections[0].offerKey")
            .isEqualTo("entertainer-ksa-princes-coffee-1")
            .jsonPath("$.warnings.MISSING_ARABIC")
            .isEqualTo(62)
            .jsonPath("$.warnings.CARD_WITHOUT_CARD_KEYS")
            .isEqualTo(41)
            .jsonPath("$.warnings.NON_SPECIFIC_SOURCE_URL")
            .isEqualTo(23);

        long offersAfterFirstUpload = offerCount();

        upload(seedCsv)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(64)
            .jsonPath("$.created")
            .isEqualTo(0)
            .jsonPath("$.updated")
            .isEqualTo(63)
            .jsonPath("$.rejected")
            .isEqualTo(1);

        assertThat(offerCount()).isEqualTo(offersAfterFirstUpload);
    }

    private WebTestClient.ResponseSpec upload(String csv) {
        return webTestClient.post().uri(URI).contentType(MediaType.MULTIPART_FORM_DATA).bodyValue(uploadBody(csv)).exchange();
    }

    private static org.springframework.util.MultiValueMap<String, org.springframework.http.HttpEntity<?>> uploadBody(String csv) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8))).filename("offers.csv");
        return body.build();
    }

    private long offerCount() {
        Long count = db
            .sql("SELECT count(*) FROM offer")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(count).isNotNull();
        return count;
    }
}

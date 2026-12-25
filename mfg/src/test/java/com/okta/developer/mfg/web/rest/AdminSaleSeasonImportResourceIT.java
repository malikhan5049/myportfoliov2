package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.importer.SeedPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.util.MultiValueMap;

/**
 * The admin-only sale-season import endpoint.
 *
 * <p>Pins the access outcomes and the report shape: an anonymous request is a 401 before the method runs, an
 * authenticated non-admin is a 403 from the {@code /api/admin/**} rule, an admin's upload is a 200 carrying the
 * {@link com.okta.developer.mfg.service.importer.SaleSeasonImportReport}, and a file whose header is not the
 * sale-season contract is a 400 rather than a 500.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class AdminSaleSeasonImportResourceIT {

    private static final String URI = "/api/admin/sale-seasons/import";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void clean() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void anonymous_is_unauthorized() {
        upload("wrong,headers\n1,2\n").expectStatus().isUnauthorized();
    }

    @Test
    @WithMockUser(username = "plain-user", authorities = AuthoritiesConstants.USER)
    void a_plain_user_is_forbidden() {
        upload("wrong,headers\n1,2\n").expectStatus().isForbidden();
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void an_admin_imports_the_shipped_seasons_and_gets_the_report() throws IOException {
        String seedCsv = Files.readString(SeedPaths.DIR.resolve("sale-seasons.csv"), StandardCharsets.UTF_8);

        upload(seedCsv)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(7)
            .jsonPath("$.created")
            .isEqualTo(7)
            .jsonPath("$.updated")
            .isEqualTo(0)
            .jsonPath("$.rejected")
            .isEqualTo(0)
            .jsonPath("$.rejections.length()")
            .isEqualTo(0)
            .jsonPath("$.warnings.length()")
            .isEqualTo(0);

        upload(seedCsv)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(7)
            .jsonPath("$.created")
            .isEqualTo(0)
            .jsonPath("$.updated")
            .isEqualTo(7)
            .jsonPath("$.rejected")
            .isEqualTo(0)
            .jsonPath("$.warnings.length()")
            .isEqualTo(0);
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void a_season_without_name_ar_is_imported_and_reports_the_missing_arabic_warning() {
        String csv =
            "season_key,name_en,name_ar,start_date,end_date,region,confidence,source_url,last_verified_at,notes\n" +
            "no-arabic,No Arabic,,2027-06-01,2027-06-05,KSA,HIGH,https://example.test/no-arabic,2026-12-25,\n";

        upload(csv)
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.rowsRead")
            .isEqualTo(1)
            .jsonPath("$.created")
            .isEqualTo(1)
            .jsonPath("$.rejected")
            .isEqualTo(0)
            .jsonPath("$.warnings.MISSING_ARABIC")
            .isEqualTo(1);
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void a_csv_without_the_required_columns_is_a_bad_request() {
        upload("wrong,headers\n1,2\n").expectStatus().isBadRequest();
    }

    private WebTestClient.ResponseSpec upload(String csv) {
        return webTestClient.post().uri(URI).contentType(MediaType.MULTIPART_FORM_DATA).bodyValue(uploadBody(csv)).exchange();
    }

    private static MultiValueMap<String, HttpEntity<?>> uploadBody(String csv) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8))).filename("sale-seasons.csv");
        return body.build();
    }
}

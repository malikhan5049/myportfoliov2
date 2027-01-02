package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(
    properties = {
        "mfg.affiliate.enabled=true",
        "mfg.affiliate.click-salt=integration-test-salt",
        "mfg.affiliate.programs.amazon-sa.enabled=true",
        "mfg.affiliate.programs.amazon-sa.merchant=amazon-sa",
        "mfg.affiliate.programs.amazon-sa.program=amazon-associates",
        "mfg.affiliate.programs.amazon-sa.tag=example-tag-20",
        "mfg.affiliate.programs.amazon-sa.tag-param=tag"
    }
)
class AffiliateRedirectResourceIT {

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

    private Long affiliateOfferId;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
        Long merchantId = Fixtures.insertMerchant(
            db,
            "affiliate-probe-merchant",
            "Affiliate Probe",
            null,
            "DINING",
            null,
            null,
            null,
            null
        );
        affiliateOfferId = Fixtures.insertOffer(
            db,
            "affiliate-probe-offer",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "10% off affiliate probe",
            null,
            "Probe summary",
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.SERVICE,
            new BigDecimal("40.00"),
            new BigDecimal("50.00"),
            "SAR",
            "https://example.test/source",
            LocalDateTime.now(ZoneOffset.UTC),
            "HIGH",
            "https://example.test/deep",
            null,
            null,
            merchantId,
            null
        );
        db.sql(
            "UPDATE offer SET affiliate_merchant = 'amazon-sa', affiliate_program = 'amazon-sa', " +
                "affiliate_destination_url = 'https://example.test/affiliate-destination' WHERE id = :id"
        )
            .bind("id", affiliateOfferId)
            .fetch()
            .rowsUpdated()
            .block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void public_out_redirects_with_configured_tag_and_records_anonymous_click() {
        webTestClient
            .get()
            .uri("/api/public/offers/{id}/out", affiliateOfferId)
            .header("X-Anonymous-Id", "anon-integration-id")
            .header(HttpHeaders.USER_AGENT, "JUnit")
            .exchange()
            .expectStatus()
            .isFound()
            .expectHeader()
            .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
            .expectHeader()
            .location("https://example.test/affiliate-destination?tag=example-tag-20");

        Map<String, Object> click = db.sql(
            "SELECT offer_id, offer_key, merchant, program, session_hash, clicked_at FROM affiliate_click WHERE offer_id = :id"
        )
            .bind("id", affiliateOfferId)
            .map((row, md) -> {
                Map<String, Object> values = new LinkedHashMap<>();
                values.put("offer_id", row.get("offer_id", Long.class));
                values.put("offer_key", row.get("offer_key", String.class));
                values.put("merchant", row.get("merchant", String.class));
                values.put("program", row.get("program", String.class));
                values.put("session_hash", row.get("session_hash", String.class));
                values.put("clicked_at", row.get("clicked_at", LocalDateTime.class));
                return values;
            })
            .one()
            .block();

        assertThat(click).isNotNull();
        assertThat(click.get("offer_id")).isEqualTo(affiliateOfferId);
        assertThat(click.get("offer_key")).isEqualTo("affiliate-probe-offer");
        assertThat(click.get("merchant")).isEqualTo("amazon-sa");
        assertThat(click.get("program")).isEqualTo("amazon-sa");
        assertThat((String) click.get("session_hash")).matches("[0-9a-f]{64}");
        assertThat(click.get("clicked_at")).isNotNull();
    }

    @Test
    void public_out_unknown_offer_is_404_and_records_no_click() {
        webTestClient
            .get()
            .uri("/api/public/offers/{id}/out", 999999999L)
            .exchange()
            .expectStatus()
            .isNotFound();

        Long clicks = db.sql("SELECT count(*) FROM affiliate_click")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(clicks).isZero();
    }
}

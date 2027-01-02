package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Public offer social proof: distinct savers inside the configured window, hidden until the configured k-threshold
 * is reached, with a demo-data flag for SEED offers. All requests are anonymous (no JWT).
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class SocialProofResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purgeBefore() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purgeAfter() {
        cleaner.purgeAll().block();
    }

    private Long insertOffer(String offerKey, String sourceTier) {
        Long merchantId = db
            .sql("INSERT INTO merchant (name_en, slug, category) VALUES (:nameEn, :slug, :category) RETURNING id")
            .bind("nameEn", "Merchant " + offerKey)
            .bind("slug", "slug-" + offerKey)
            .bind("category", "RETAIL")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        return db
            .sql(
                "INSERT INTO offer (offer_key, title_en, title_ar, summary_en, summary_ar, channel, category, " +
                    "condition, price, original_price, currency, status, source_tier, source_id, dataset_tier, source_url, " +
                    "last_verified_at, confidence, deep_link, flyer_url, flyer_pages, merchant_id, branch_id) " +
                    "VALUES (:offerKey, 'Social Proof Offer', 'عرض', 'Summary', 'ملخص', 'ONLINE', 'GROCERY', " +
                    "'NEW', 10.00, 15.00, 'SAR', 'ACTIVE', :sourceTier, :sourceId, 'CORE', :sourceUrl, " +
                    ":lastVerifiedAt, 'HIGH', 'https://example.test/deep', 'https://example.test/flyer', 4, " +
                    ":merchantId, NULL) RETURNING id"
            )
            .bind("offerKey", offerKey)
            .bind("sourceTier", sourceTier)
            .bind("sourceId", "LEGACY_" + sourceTier)
            .bind("sourceUrl", "https://example.test/offers/" + offerKey)
            .bind("lastVerifiedAt", LocalDateTime.now(ZoneOffset.UTC))
            .bind("merchantId", merchantId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private void insertSavingsEvent(Long offerId, String userKey, LocalDateTime occurredAt) {
        db
            .sql(
                "INSERT INTO savings_event (user_key, amount, grade, occurred_at, offer_id) " +
                    "VALUES (:userKey, :amount, :grade, :occurredAt, :offerId)"
            )
            .bind("userKey", userKey)
            .bind("amount", new BigDecimal("25.00"))
            .bind("grade", "VERIFIED")
            .bind("occurredAt", occurredAt)
            .bind("offerId", offerId)
            .then()
            .block();
    }

    private void insertDistinctSavers(Long offerId, int users, LocalDateTime occurredAt) {
        for (int i = 0; i < users; i++) {
            insertSavingsEvent(offerId, "user-" + i, occurredAt);
        }
    }

    @Test
    void below_threshold_hides_saver_count_and_is_anonymous() {
        Long offerId = insertOffer("sp-below-threshold", "SEED");
        insertDistinctSavers(offerId, 9, LocalDateTime.now(ZoneOffset.UTC));

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", offerId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offerId)
            .jsonPath("$.distinctSavers")
            .isEmpty()
            .jsonPath("$.threshold")
            .isEqualTo(10)
            .jsonPath("$.visible")
            .isEqualTo(false)
            .jsonPath("$.demoData")
            .isEqualTo(true);
    }

    @Test
    void threshold_reached_exposes_distinct_saver_count() {
        Long offerId = insertOffer("sp-at-threshold", "SEED");
        insertDistinctSavers(offerId, 10, LocalDateTime.now(ZoneOffset.UTC));

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", offerId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offerId)
            .jsonPath("$.distinctSavers")
            .isEqualTo(10)
            .jsonPath("$.threshold")
            .isEqualTo(10)
            .jsonPath("$.visible")
            .isEqualTo(true)
            .jsonPath("$.demoData")
            .isEqualTo(true);
    }

    @Test
    void repeated_events_from_same_user_count_once() {
        Long offerId = insertOffer("sp-duplicate-saver", "SEED");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        insertDistinctSavers(offerId, 10, now);
        insertSavingsEvent(offerId, "user-0", now.minusMinutes(5));

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", offerId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.distinctSavers")
            .isEqualTo(10)
            .jsonPath("$.visible")
            .isEqualTo(true);
    }

    @Test
    void events_older_than_window_are_excluded() {
        Long offerId = insertOffer("sp-old-events", "SEED");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        insertDistinctSavers(offerId, 9, now);
        insertSavingsEvent(offerId, "user-old", now.minusDays(8));

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", offerId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.distinctSavers")
            .isEmpty()
            .jsonPath("$.threshold")
            .isEqualTo(10)
            .jsonPath("$.visible")
            .isEqualTo(false);
    }

    @Test
    void missing_offer_returns_404_problem_details() {
        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", 999999999L)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void seed_offer_is_demo_data_and_affiliate_offer_is_not() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Long seedOfferId = insertOffer("sp-demo-seed", "SEED");
        insertDistinctSavers(seedOfferId, 10, now);
        Long affiliateOfferId = insertOffer("sp-demo-affiliate", "AFFILIATE");
        insertDistinctSavers(affiliateOfferId, 10, now);

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", seedOfferId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.visible")
            .isEqualTo(true)
            .jsonPath("$.demoData")
            .isEqualTo(true);

        webTestClient
            .get()
            .uri("/api/public/offers/{offerId}/social-proof", affiliateOfferId)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.visible")
            .isEqualTo(true)
            .jsonPath("$.distinctSavers")
            .isEqualTo(10)
            .jsonPath("$.demoData")
            .isEqualTo(false);
    }
}

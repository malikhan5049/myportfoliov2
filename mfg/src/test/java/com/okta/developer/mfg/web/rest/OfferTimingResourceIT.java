package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferTimingResourceIT {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @Autowired
    SaleSeasonRepository saleSeasons;

    private Long merchantId;
    private Long branchId;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        merchantId = Fixtures.insertMerchant(db, "timing-probe-merchant", "Timing Probe Merchant", null, "DINING", null, null, null, null);
        branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "10 Probe St", null, null, 24.70, 46.70);
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void anonymous_timing_returns_active_sourced_season_answer() {
        LocalDate today = LocalDate.now(RIYADH);
        Long offer = insertCoreOffer("timing-active-season");
        Fixtures.insertWindow(
            db,
            offer,
            LocalDateTime.now(ZoneOffset.UTC).minusDays(2),
            LocalDateTime.now(ZoneOffset.UTC).plusDays(2),
            null,
            null,
            null,
            "Asia/Riyadh"
        );
        saveSeason(
            "timing-active-season",
            "Timing Active Season",
            "Timing Active Season AR",
            today.minusDays(2),
            today.plusDays(2),
            OfferConfidence.HIGH,
            "https://example.test/seasons/timing-active"
        );

        webTestClient
            .get()
            .uri("/api/public/offers/{id}/timing", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offer)
            .jsonPath("$.answer")
            .isEqualTo("BUY_NOW")
            .jsonPath("$.reasonCode")
            .isEqualTo("SALE_SEASON_ACTIVE")
            .jsonPath("$.confidence")
            .isEqualTo("HIGH")
            .jsonPath("$.evaluatedOn")
            .isEqualTo(today.toString())
            .jsonPath("$.seasonKey")
            .isEqualTo("timing-active-season")
            .jsonPath("$.seasonNameEn")
            .isEqualTo("Timing Active Season")
            .jsonPath("$.seasonNameAr")
            .isEqualTo("Timing Active Season AR")
            .jsonPath("$.waitUntil")
            .doesNotExist();
    }

    @Test
    void anonymous_timing_returns_upcoming_sourced_season_answer() {
        LocalDate today = LocalDate.now(RIYADH);
        LocalDate start = today.plusDays(10);
        Long offer = insertCoreOffer("timing-upcoming-season");
        saveSeason(
            "timing-upcoming-season",
            "Timing Upcoming Season",
            "Timing Upcoming Season AR",
            start,
            start.plusDays(5),
            OfferConfidence.MEDIUM,
            "https://example.test/seasons/timing-upcoming"
        );

        webTestClient
            .get()
            .uri("/api/public/offers/{id}/timing", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offer)
            .jsonPath("$.answer")
            .isEqualTo("WAIT_UNTIL")
            .jsonPath("$.reasonCode")
            .isEqualTo("SALE_SEASON_UPCOMING")
            .jsonPath("$.confidence")
            .isEqualTo("MEDIUM")
            .jsonPath("$.evaluatedOn")
            .isEqualTo(today.toString())
            .jsonPath("$.waitUntil")
            .isEqualTo(start.toString())
            .jsonPath("$.seasonKey")
            .isEqualTo("timing-upcoming-season")
            .jsonPath("$.seasonNameEn")
            .isEqualTo("Timing Upcoming Season")
            .jsonPath("$.seasonNameAr")
            .isEqualTo("Timing Upcoming Season AR");
    }

    @Test
    void anonymous_timing_uses_window_recurrence_when_no_sourced_season_applies() {
        LocalDate today = LocalDate.now(RIYADH);
        LocalDate tomorrow = today.plusDays(1);
        String tomorrowToken = tomorrow.getDayOfWeek().name().substring(0, 3);
        Long offer = insertCoreOffer("timing-window-next");
        Fixtures.insertWindow(
            db,
            offer,
            LocalDateTime.now(ZoneOffset.UTC).minusDays(2),
            LocalDateTime.now(ZoneOffset.UTC).plusDays(7),
            tomorrowToken,
            LocalTime.of(10, 0),
            LocalTime.of(12, 0),
            "Asia/Riyadh"
        );
        saveSeason(
            "timing-unsourced-season",
            "Timing Unsourced Season",
            "Timing Unsourced Season AR",
            today.minusDays(2),
            today.plusDays(2),
            OfferConfidence.HIGH,
            ""
        );

        webTestClient
            .get()
            .uri("/api/public/offers/{id}/timing", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offer)
            .jsonPath("$.answer")
            .isEqualTo("WAIT_UNTIL")
            .jsonPath("$.reasonCode")
            .isEqualTo("OFFER_WINDOW_NEXT")
            .jsonPath("$.confidence")
            .isEqualTo("HIGH")
            .jsonPath("$.evaluatedOn")
            .isEqualTo(today.toString())
            .jsonPath("$.waitUntil")
            .isEqualTo(tomorrow.toString())
            .jsonPath("$.seasonKey")
            .doesNotExist();
    }

    @Test
    void anonymous_timing_returns_unknown_when_no_signal_applies() {
        LocalDate today = LocalDate.now(RIYADH);
        Long offer = insertCoreOffer("timing-no-signal");

        webTestClient
            .get()
            .uri("/api/public/offers/{id}/timing", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerId")
            .isEqualTo(offer)
            .jsonPath("$.answer")
            .isEqualTo("UNKNOWN")
            .jsonPath("$.reasonCode")
            .isEqualTo("NO_SIGNAL")
            .jsonPath("$.confidence")
            .isEqualTo("LOW")
            .jsonPath("$.evaluatedOn")
            .isEqualTo(today.toString())
            .jsonPath("$.waitUntil")
            .doesNotExist()
            .jsonPath("$.seasonKey")
            .doesNotExist();
    }

    @Test
    void unknown_withdrawn_and_expired_offers_return_404() {
        webTestClient.get().uri("/api/public/offers/{id}/timing", 999_999_999L).exchange().expectStatus().isNotFound();

        Long withdrawn = insertCoreOffer("timing-withdrawn");
        db.sql("UPDATE offer SET status = 'WITHDRAWN' WHERE id = :id").bind("id", withdrawn).fetch().rowsUpdated().block();
        webTestClient.get().uri("/api/public/offers/{id}/timing", withdrawn).exchange().expectStatus().isNotFound();

        Long expired = insertCoreOffer("timing-expired");
        Fixtures.insertWindow(
            db,
            expired,
            LocalDateTime.now(ZoneOffset.UTC).minusDays(10),
            LocalDateTime.now(ZoneOffset.UTC).minusDays(1),
            null,
            null,
            null,
            "Asia/Riyadh"
        );
        webTestClient.get().uri("/api/public/offers/{id}/timing", expired).exchange().expectStatus().isNotFound();
    }

    private Long insertCoreOffer(String key) {
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Timing probe offer",
            null,
            "Timing probe summary",
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.NEW,
            new BigDecimal("10.00"),
            new BigDecimal("20.00"),
            "SAR",
            "https://example.test/offers/" + key,
            LocalDateTime.now(ZoneOffset.UTC).minusHours(1),
            "HIGH",
            "https://example.test/deep/" + key,
            null,
            null,
            merchantId,
            branchId
        );
    }

    private void saveSeason(
        String key,
        String nameEn,
        String nameAr,
        LocalDate startDate,
        LocalDate endDate,
        OfferConfidence confidence,
        String sourceUrl
    ) {
        saleSeasons
            .save(
                new SaleSeason()
                    .key(key)
                    .nameEn(nameEn)
                    .nameAr(nameAr)
                    .startDate(startDate)
                    .endDate(endDate)
                    .region("KSA")
                    .confidence(confidence)
                    .sourceUrl(sourceUrl)
                    .lastVerifiedAt(Instant.parse("2026-12-25T00:00:00Z"))
                    .notes("timing probe season")
            )
            .block();
    }
}

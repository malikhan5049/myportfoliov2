package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;

@IntegrationTest
@TestPropertySource(properties = "mfg.lifecycle.enabled=false")
class OfferLifecycleServiceIT {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final LocalDateTime AT = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Autowired
    OfferLifecycleService lifecycle;

    @Autowired
    LifecycleLockRepository locks;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    private Long insertOffer(Long merchantId, String offerKey, OfferStatus status) {
        return Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            status,
            "Lifecycle probe",
            null,
            null,
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/" + offerKey,
            AT.minusDays(1),
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            null
        );
    }

    private OfferStatus statusOf(String offerKey) {
        String status = db
            .sql("SELECT status FROM offer WHERE offer_key = :key")
            .bind("key", offerKey)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
        return status == null ? null : OfferStatus.valueOf(status);
    }

    @Test
    void run_without_a_source_still_reconciles_and_releases_the_lock() {
        Long merchantId = Fixtures.insertMerchant(db, "lifecycle-merchant", "Lifecycle Merchant", null, "DINING", null, null, null, null);
        Long offerId = insertOffer(merchantId, "lifecycle-expired", OfferStatus.ACTIVE);
        Fixtures.insertWindow(db, offerId, null, AT.minusDays(1), null, null, null, null);

        LifecycleRunSummary first = lifecycle.runOnce(NOW).block();

        assertThat(first).isNotNull();
        assertThat(first.acquiredLock()).isTrue();
        assertThat(first.ingestionRan()).isFalse();
        assertThat(first.ingestion()).isNull();
        assertThat(first.reconciliation()).isNotNull();
        assertThat(first.reconciliation().expired()).isEqualTo(1);
        assertThat(statusOf("lifecycle-expired")).isEqualTo(OfferStatus.EXPIRED);

        LifecycleRunSummary second = lifecycle.runOnce(NOW).block();

        assertThat(second).isNotNull();
        assertThat(second.acquiredLock()).isTrue();
        assertThat(second.ingestionRan()).isFalse();
        assertThat(second.reconciliation().expired()).isZero();
    }

    @Test
    void run_is_skipped_while_the_scheduler_lock_is_held() {
        Long merchantId = Fixtures.insertMerchant(
            db,
            "lifecycle-held-merchant",
            "Lifecycle Held Merchant",
            null,
            "DINING",
            null,
            null,
            null,
            null
        );
        Long offerId = insertOffer(merchantId, "lifecycle-held", OfferStatus.ACTIVE);
        Fixtures.insertWindow(db, offerId, null, AT.minusDays(1), null, null, null, null);

        LifecycleLockRepository.LockHandle held = locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY).block();
        assertThat(held).isNotNull();
        try {
            LifecycleRunSummary summary = lifecycle.runOnce(NOW).block();

            assertThat(summary).isNotNull();
            assertThat(summary.acquiredLock()).isFalse();
            assertThat(summary.ingestionRan()).isFalse();
            assertThat(summary.ingestion()).isNull();
            assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(0, 0));
            assertThat(statusOf("lifecycle-held")).isEqualTo(OfferStatus.ACTIVE);
        } finally {
            locks.release(held).block();
        }

        LifecycleRunSummary afterRelease = lifecycle.runOnce(NOW).block();

        assertThat(afterRelease).isNotNull();
        assertThat(afterRelease.acquiredLock()).isTrue();
        assertThat(afterRelease.reconciliation().expired()).isEqualTo(1);
        assertThat(statusOf("lifecycle-held")).isEqualTo(OfferStatus.EXPIRED);
    }
}

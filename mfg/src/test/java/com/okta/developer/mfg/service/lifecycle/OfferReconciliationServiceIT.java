package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferReconciliationServiceIT {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final LocalDateTime AT = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Autowired
    OfferReconciliationService reconciliation;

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
            "Reconciliation probe",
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

    private void insertWindow(Long offerId, LocalDateTime validFrom, LocalDateTime validTo) {
        Fixtures.insertWindow(db, offerId, validFrom, validTo, null, null, null, null);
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

    private long count(String sql, String offerKey) {
        return db
            .sql(sql)
            .bind("key", offerKey)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    @Test
    void reconcile_expires_past_windows_stamps_withdrawals_and_is_idempotent() {
        Long merchantId = Fixtures.insertMerchant(db, "recon-merchant", "Recon Merchant", null, "DINING", null, null, null, null);

        Long expiredId = insertOffer(merchantId, "recon-expired", OfferStatus.ACTIVE);
        insertWindow(expiredId, null, AT.minusDays(1));

        Long currentId = insertOffer(merchantId, "recon-current", OfferStatus.ACTIVE);
        insertWindow(currentId, AT.minusHours(1), AT.plusHours(1));

        Long futureId = insertOffer(merchantId, "recon-future", OfferStatus.ACTIVE);
        insertWindow(futureId, AT.plusDays(1), AT.plusDays(2));

        Long openId = insertOffer(merchantId, "recon-open", OfferStatus.ACTIVE);
        insertWindow(openId, AT.minusDays(1), null);

        insertOffer(merchantId, "recon-none", OfferStatus.ACTIVE);

        insertOffer(merchantId, "recon-withdrawn", OfferStatus.WITHDRAWN);

        ReconciliationReport report = reconciliation.reconcile(NOW).block();

        assertThat(report).isNotNull();
        assertThat(report.expired()).isEqualTo(1);
        assertThat(report.withdrawnStamped()).isEqualTo(1);

        assertThat(statusOf("recon-expired")).isEqualTo(OfferStatus.EXPIRED);
        assertThat(statusOf("recon-current")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("recon-future")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("recon-open")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("recon-none")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("recon-withdrawn")).isEqualTo(OfferStatus.WITHDRAWN);

        assertThat(
            count("SELECT count(*) FROM offer WHERE offer_key = :key AND expired_at IS NOT NULL", "recon-expired")
        ).isEqualTo(1);
        assertThat(
            count(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id " +
                    "WHERE o.offer_key = :key AND h.from_status = 'ACTIVE' AND h.to_status = 'EXPIRED' " +
                    "AND h.reason = 'WINDOWS_EXPIRED'",
                "recon-expired"
            )
        ).isEqualTo(1);
        assertThat(
            count("SELECT count(*) FROM offer WHERE offer_key = :key AND withdrawn_at IS NOT NULL", "recon-withdrawn")
        ).isEqualTo(1);

        ReconciliationReport second = reconciliation.reconcile(NOW).block();

        assertThat(second).isNotNull();
        assertThat(second.expired()).isZero();
        assertThat(second.withdrawnStamped()).isZero();
        assertThat(
            count("SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key", "recon-expired")
        ).isEqualTo(1);
    }

    @Test
    void reconcile_waits_for_the_import_lock_and_releases_it() throws Exception {
        LifecycleLockRepository.LockHandle held = locks.acquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block();
        assertThat(held).isNotNull();
        CompletableFuture<ReconciliationReport> future = null;
        try {
            future = reconciliation.reconcile(NOW).toFuture();
            CompletableFuture<ReconciliationReport> waiting = future;
            assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        } finally {
            locks.release(held).block();
        }
        assertThat(future).isNotNull();
        ReconciliationReport report = future.get(10, TimeUnit.SECONDS);
        assertThat(report).isNotNull();

        LifecycleLockRepository.LockHandle reacquired = locks
            .tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY)
            .block(Duration.ofSeconds(5));
        assertThat(reacquired).isNotNull();
        locks.release(reacquired).block();
    }
}

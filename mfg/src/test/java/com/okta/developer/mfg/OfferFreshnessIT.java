package com.okta.developer.mfg;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.BranchSpatialRepository;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferSummary;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(properties = "mfg.lifecycle.freshness-ttl-days=7")
class OfferFreshnessIT {

    private static final double PROBE_LAT = 25.06;
    private static final double PROBE_LON = 46.06;
    private static final int TTL_DAYS = 7;
    private static final int LARGE_TTL_DAYS = 3650;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchSpatialRepository spatial;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    private Long merchantId;
    private Long freshId;
    private Long staleId;
    private Long freshOpenEndedId;
    private Long staleNoWindowId;
    private Long freshOnlineId;
    private Long staleOnlineId;

    @BeforeEach
    void insertProbeOffers() {
        cleaner.purgeAll().block();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        merchantId = Fixtures.insertMerchant(
            db,
            "freshness-probe-merchant",
            "Freshness Probe",
            null,
            "DINING",
            null,
            null,
            null,
            null
        );
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);

        freshId = insertOffer("freshness-fresh", OfferChannel.IN_STORE, merchantId, branchId, now.minusDays(1));
        staleId = insertOffer("freshness-stale", OfferChannel.IN_STORE, merchantId, branchId, now.minusDays(8));
        freshOpenEndedId = insertOffer(
            "freshness-fresh-open-ended",
            OfferChannel.IN_STORE,
            merchantId,
            branchId,
            now.minusDays(1)
        );
        staleNoWindowId = insertOffer("freshness-stale-no-window", OfferChannel.IN_STORE, merchantId, branchId, now.minusDays(8));
        freshOnlineId = insertOffer("freshness-fresh-online", OfferChannel.ONLINE, merchantId, null, now.minusDays(1));
        staleOnlineId = insertOffer("freshness-stale-online", OfferChannel.ONLINE, merchantId, null, now.minusDays(8));

        Fixtures.insertWindow(db, freshId, null, now.plusDays(30), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, staleId, null, now.plusDays(30), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, freshOpenEndedId, null, null, null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, freshOnlineId, null, now.plusDays(30), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, staleOnlineId, null, now.plusDays(30), null, null, null, "Asia/Riyadh");
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private Long insertOffer(String offerKey, OfferChannel channel, Long merchantId, Long branchId, LocalDateTime verifiedAt) {
        Long id = Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Probe " + offerKey,
            null,
            null,
            null,
            OfferCategory.DINING,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/" + offerKey,
            verifiedAt,
            "HIGH",
            null,
            null,
            null,
            merchantId,
            branchId
        );
        Fixtures.insertRule(db, id, EligibilityKind.NONE, null, null, null, null, null, null, null);
        return id;
    }

    private NearbyQuery probeQuery() {
        return new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100);
    }

    private void setLastObservedAt(Long offerId, LocalDateTime observedAt) {
        db.sql("UPDATE offer SET last_observed_at = :observedAt WHERE id = :id")
            .bind("observedAt", observedAt)
            .bind("id", offerId)
            .fetch()
            .rowsUpdated()
            .block();
    }

    @Test
    void old_source_date_with_current_observation_is_servable() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // Dataset tier stays CORE here: dropping the CORE serving gate is a later task; this task only changes
        // the freshness predicate to prefer the observation time over the source's verified date.
        Long observedId = insertOffer(
            "freshness-observed-old-source-date",
            OfferChannel.ONLINE,
            merchantId,
            null,
            now.minusDays(30)
        );
        setLastObservedAt(observedId, now.minusHours(1));

        List<String> online = spatial
            .findOnline(probeQuery(), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(online).contains("freshness-observed-old-source-date");
    }

    @Test
    void null_observation_falls_back_to_last_verified_at_legacy() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        insertOffer("freshness-null-observation-fresh", OfferChannel.ONLINE, merchantId, null, now.minusHours(1));
        insertOffer("freshness-null-observation-stale", OfferChannel.ONLINE, merchantId, null, now.minusDays(30));

        List<String> online = spatial
            .findOnline(probeQuery(), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(online)
            .contains("freshness-null-observation-fresh")
            .doesNotContain("freshness-null-observation-stale");
    }

    @Test
    void detail_endpoint_serves_fresh_offers_and_404s_stale_ones_with_or_without_a_window() {
        webTestClient.get().uri("/api/public/offers/{id}", freshId).exchange().expectStatus().isOk();
        webTestClient.get().uri("/api/public/offers/{id}", freshOpenEndedId).exchange().expectStatus().isOk();
        webTestClient.get().uri("/api/public/offers/{id}", staleId).exchange().expectStatus().isNotFound();
        webTestClient.get().uri("/api/public/offers/{id}", staleNoWindowId).exchange().expectStatus().isNotFound();
    }

    @Test
    void spatial_queries_exclude_stale_offers_under_the_configured_ttl() {
        List<String> nearby = spatial
            .findNearby(probeQuery(), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(nearby).containsExactlyInAnyOrder("freshness-fresh", "freshness-fresh-open-ended");

        List<String> online = spatial
            .findOnline(probeQuery(), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(online).containsExactly("freshness-fresh-online");
    }

    @Test
    void a_larger_ttl_proves_the_freshness_boundary_is_driven_by_the_ttl() {
        List<String> nearby = spatial
            .findNearby(probeQuery(), LARGE_TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(nearby).containsExactlyInAnyOrder(
            "freshness-fresh",
            "freshness-fresh-open-ended",
            "freshness-stale",
            "freshness-stale-no-window"
        );

        List<String> online = spatial
            .findOnline(probeQuery(), LARGE_TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(online).containsExactlyInAnyOrder("freshness-fresh-online", "freshness-stale-online");
    }
}

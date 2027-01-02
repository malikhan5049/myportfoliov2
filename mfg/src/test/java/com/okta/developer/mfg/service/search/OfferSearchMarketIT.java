package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Integration coverage for the Task 6 geo serving rules: online market gating by resolved country, the city-scoped
 * in-store fallback (radius and border behaviour), dedupe priority with withdrawal reveal, and BOTH-channel offers
 * staying in the nearby group only.
 */
@IntegrationTest
class OfferSearchMarketIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final double DUBAI_LAT = 25.2048;
    private static final double DUBAI_LON = 55.2708;
    private static final double LONDON_LAT = 51.5074;
    private static final double LONDON_LON = -0.1278;
    private static final double KHOBAR_LAT = 26.2172;
    private static final double KHOBAR_LON = 50.1971;
    private static final double MANAMA_LAT = 26.2285;
    private static final double MANAMA_LON = 50.5860;
    private static final int TEN_KM = 10_000;
    private static final int FIFTY_KM = 50_000;

    @Autowired
    OfferSearchService searchService;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    CityRegistry cityRegistry;

    @BeforeEach
    void purgeBefore() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purgeAfter() {
        cleaner.purgeAll().block();
    }

    @Test
    void online_market_gating_by_resolved_country() {
        Long merchantId = insertMerchant("market-it-gating-merchant");
        insertMarketOffer(merchantId, "market-it-online-sa", OfferChannel.ONLINE, null, "COUNTRY", "SA", 100, null, null);
        insertMarketOffer(merchantId, "market-it-online-ae", OfferChannel.ONLINE, null, "COUNTRY", "AE", 100, null, null);
        insertMarketOffer(merchantId, "market-it-online-gcc", OfferChannel.ONLINE, null, "GCC", null, 100, null, null);
        insertMarketOffer(merchantId, "market-it-online-global", OfferChannel.ONLINE, null, "GLOBAL", null, 100, null, null);

        NearbySearchResponse riyadh = search(RIYADH_LAT, RIYADH_LON, TEN_KM);
        assertThat(keys(riyadh.online()))
            .containsExactlyInAnyOrder("market-it-online-sa", "market-it-online-gcc", "market-it-online-global");
        assertThat(keys(riyadh.online())).doesNotContain("market-it-online-ae");

        NearbySearchResponse dubai = search(DUBAI_LAT, DUBAI_LON, TEN_KM);
        assertThat(keys(dubai.online()))
            .containsExactlyInAnyOrder("market-it-online-ae", "market-it-online-gcc", "market-it-online-global");
        assertThat(keys(dubai.online())).doesNotContain("market-it-online-sa");

        // Unresolved market: only GLOBAL/unscoped online offers survive the SQL market filter.
        NearbySearchResponse london = search(LONDON_LAT, LONDON_LON, TEN_KM);
        assertThat(london.marketResolved()).isFalse();
        assertThat(london.resolvedCountry()).isNull();
        assertThat(keys(london.online())).containsExactly("market-it-online-global");
        assertThat(keys(london.online())).doesNotContain("market-it-online-sa", "market-it-online-ae", "market-it-online-gcc");
    }

    @Test
    void city_scoped_fallback_is_radius_and_border_safe() {
        assertThat(cityRegistry.byKey("KHOBAR")).isPresent();
        Long merchantId = insertMerchant("market-it-city-scope-merchant");
        insertMarketOffer(merchantId, "market-it-city-khobar", OfferChannel.IN_STORE, null, "COUNTRY", "SA", 100, null, "KHOBAR");

        NearbySearchResponse riyadh = search(RIYADH_LAT, RIYADH_LON, TEN_KM);
        assertThat(keys(riyadh.nearby())).doesNotContain("market-it-city-khobar");

        NearbySearchResponse khobar = search(KHOBAR_LAT, KHOBAR_LON, TEN_KM);
        assertThat(keys(khobar.nearby())).contains("market-it-city-khobar");
        OfferSummary row = khobar
            .nearby()
            .stream()
            .filter(offer -> "market-it-city-khobar".equals(offer.offerKey()))
            .findFirst()
            .orElseThrow();
        assertThat(row.branchCity()).isEqualTo("Khobar");
        assertThat(row.distanceMetres()).isNotNull();

        NearbySearchResponse manama = search(MANAMA_LAT, MANAMA_LON, FIFTY_KM);
        assertThat(keys(manama.nearby())).doesNotContain("market-it-city-khobar");
    }

    @Test
    void dedupe_prefers_priority_and_reveals_next_when_winner_withdrawn() {
        Long merchantId = insertMerchant("market-it-dedupe-merchant");
        Long highId = insertMarketOffer(
            merchantId,
            "market-it-dup-high",
            OfferChannel.ONLINE,
            null,
            "COUNTRY",
            "SA",
            20,
            "dedupe-market-test",
            null
        );
        insertMarketOffer(
            merchantId,
            "market-it-dup-low",
            OfferChannel.ONLINE,
            null,
            "COUNTRY",
            "SA",
            60,
            "dedupe-market-test",
            null
        );

        List<String> first = keys(search(RIYADH_LAT, RIYADH_LON, TEN_KM).online());
        assertThat(first).contains("market-it-dup-high");
        assertThat(first).doesNotContain("market-it-dup-low");

        db.sql("UPDATE offer SET status = 'WITHDRAWN' WHERE id = :id").bind("id", highId).fetch().rowsUpdated().block();

        List<String> second = keys(search(RIYADH_LAT, RIYADH_LON, TEN_KM).online());
        assertThat(second).contains("market-it-dup-low");
        assertThat(second).doesNotContain("market-it-dup-high");
    }

    @Test
    void both_channel_stays_nearby_only() {
        Long merchantId = insertMerchant("market-it-both-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "Riyadh branch", null, null, RIYADH_LAT, RIYADH_LON);
        insertMarketOffer(merchantId, "market-it-both-offer", OfferChannel.BOTH, branchId, "COUNTRY", "SA", 100, null, "RIYADH");

        NearbySearchResponse riyadh = search(RIYADH_LAT, RIYADH_LON, TEN_KM);
        assertThat(keys(riyadh.nearby())).contains("market-it-both-offer");
        assertThat(keys(riyadh.online())).doesNotContain("market-it-both-offer");
    }

    @Test
    void non_online_market_gating_by_resolved_country() {
        Long merchantId = insertMerchant("market-it-nearby-merchant");
        Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, RIYADH_LAT, RIYADH_LON);
        Fixtures.insertBranch(db, merchantId, "Dubai", null, null, null, DUBAI_LAT, DUBAI_LON);
        insertMarketOffer(merchantId, "market-it-instore-sa", OfferChannel.IN_STORE, null, "COUNTRY", "SA", 100, null, null);
        insertMarketOffer(merchantId, "market-it-instore-ae", OfferChannel.IN_STORE, null, "COUNTRY", "AE", 100, null, null);
        insertMarketOffer(merchantId, "market-it-instore-gcc", OfferChannel.IN_STORE, null, "GCC", null, 100, null, null);
        insertMarketOffer(merchantId, "market-it-instore-global", OfferChannel.IN_STORE, null, "GLOBAL", null, 100, null, null);

        NearbySearchResponse riyadh = search(RIYADH_LAT, RIYADH_LON, TEN_KM);
        assertThat(keys(riyadh.nearby()))
            .containsExactlyInAnyOrder("market-it-instore-sa", "market-it-instore-gcc", "market-it-instore-global");
        assertThat(keys(riyadh.nearby())).doesNotContain("market-it-instore-ae");

        NearbySearchResponse dubai = search(DUBAI_LAT, DUBAI_LON, TEN_KM);
        assertThat(keys(dubai.nearby()))
            .containsExactlyInAnyOrder("market-it-instore-ae", "market-it-instore-gcc", "market-it-instore-global");
        assertThat(keys(dubai.nearby())).doesNotContain("market-it-instore-sa");
    }

    private NearbySearchResponse search(double latitude, double longitude, int radiusMetres) {
        return searchService
            .search(new NearbyQuery(latitude, longitude, radiusMetres, null, null, 200, Set.of(), null, List.of()))
            .block();
    }

    private static List<String> keys(List<OfferSummary> rows) {
        return rows.stream().map(OfferSummary::offerKey).toList();
    }

    private Long insertMerchant(String slug) {
        return Fixtures.insertMerchant(db, slug, "Market IT Merchant " + slug, null, "DINING", null, null, null, null);
    }

    private Long insertMarketOffer(
        Long merchantId,
        String offerKey,
        OfferChannel channel,
        Long branchId,
        String marketScope,
        String countryCode,
        int sourcePriority,
        String dedupeKey,
        String cityKey
    ) {
        LocalDateTime verifiedAt = LocalDateTime.now(ZoneOffset.UTC);
        Long offerId = Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Market IT " + offerKey,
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
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "UPDATE offer SET market_scope = :marketScope, country_code = :countryCode, " +
                    "source_priority = :sourcePriority, dedupe_key = :dedupeKey, city_key = :cityKey WHERE id = :id"
            )
            .bind("marketScope", marketScope)
            .bind("sourcePriority", sourcePriority)
            .bind("id", offerId);
        spec = countryCode == null ? spec.bindNull("countryCode", String.class) : spec.bind("countryCode", countryCode);
        spec = dedupeKey == null ? spec.bindNull("dedupeKey", String.class) : spec.bind("dedupeKey", dedupeKey);
        spec = cityKey == null ? spec.bindNull("cityKey", String.class) : spec.bind("cityKey", cityKey);
        spec.fetch().rowsUpdated().block();
        return offerId;
    }
}

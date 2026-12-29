package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.BranchSpatialRepository;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.search.OfferMarketPolicy.MarketResolution;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferEligibilityIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final double DUBAI_LAT = 25.2048;
    private static final double DUBAI_LON = 55.2708;
    private static final double LONDON_LAT = 51.5074;
    private static final double LONDON_LON = -0.1278;
    private static final double FAR_BRANCH_LAT = 25.06;
    private static final double FAR_BRANCH_LON = 46.06;
    private static final int TEN_KM = 10_000;
    private static final int TTL_DAYS = 30;
    private static final int MAX_CANDIDATES = 2000;

    @Autowired
    OfferCandidateRepository candidates;

    @Autowired
    BranchSpatialRepository spatial;

    @Autowired
    OfferDetailRepository details;

    @Autowired
    OfferSearchService searchService;

    @Autowired
    OfferMarketPolicy marketPolicy;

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

    @Test
    void dataset_tier_channel_category_and_eligibility_do_not_implicitly_filter() {
        Long merchantId = insertMerchant("elig-merchant");
        Long branchId = insertBranch(merchantId, "Riyadh", RIYADH_LAT, RIYADH_LON);
        Long onlineId = insertOffer(
            "elig-background-online-no-card",
            DatasetTier.BACKGROUND,
            OfferStatus.ACTIVE,
            OfferChannel.ONLINE,
            OfferCategory.HEALTH,
            merchantId,
            null,
            "https://example.test/offers/elig-background-online-no-card",
            now(),
            "GLOBAL",
            null,
            null
        );
        Long inStoreId = insertOffer(
            "elig-background-instore-none",
            DatasetTier.BACKGROUND,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.AUTOMOTIVE,
            merchantId,
            branchId,
            "https://example.test/offers/elig-background-instore-none",
            now(),
            "GLOBAL",
            null,
            null
        );
        Fixtures.insertRule(db, inStoreId, EligibilityKind.NONE, null, null, null, null, null, "No card needed", null);

        NearbySearchResponse response = searchService
            .search(new NearbyQuery(RIYADH_LAT, RIYADH_LON, TEN_KM, null, null, 200, Set.of(), null, List.of()))
            .block();
        List<String> searchKeys = Stream
            .concat(response.nearby().stream(), response.online().stream())
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(searchKeys).contains("elig-background-online-no-card", "elig-background-instore-none");

        assertThat(candidateKeys(query(RIYADH_LAT, RIYADH_LON, TEN_KM, "SA")))
            .contains("elig-background-online-no-card", "elig-background-instore-none");

        assertThat(details.findServableById(onlineId, TTL_DAYS).block()).isNotNull();
        assertThat(details.findServableById(inStoreId, TTL_DAYS).block()).isNotNull();
    }

    @Test
    void withdrawn_expired_and_no_source_url_offers_are_excluded() {
        Long merchantId = insertMerchant("elig-excluded-merchant");
        Long branchId = insertBranch(merchantId, "Riyadh", RIYADH_LAT, RIYADH_LON);
        Long servable = insertOffer(
            "elig-servable",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            branchId,
            "https://example.test/offers/elig-servable",
            now(),
            "GLOBAL",
            null,
            null
        );
        Long withdrawn = insertOffer(
            "elig-withdrawn",
            DatasetTier.CORE,
            OfferStatus.WITHDRAWN,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            branchId,
            "https://example.test/offers/elig-withdrawn",
            now(),
            "GLOBAL",
            null,
            null
        );
        Long expired = insertOffer(
            "elig-expired",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            branchId,
            "https://example.test/offers/elig-expired",
            now(),
            "GLOBAL",
            null,
            null
        );
        Fixtures.insertWindow(db, expired, null, now().minusDays(1), null, null, null, "Asia/Riyadh");
        // The offer schema enforces source_url NOT NULL, so a null-source row cannot be constructed here;
        // the serving predicate still carries source_url IS NOT NULL for legacy databases.
        Long stale = insertOffer(
            "elig-stale",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            branchId,
            "https://example.test/offers/elig-stale",
            now().minusDays(TTL_DAYS + 5L),
            "GLOBAL",
            null,
            null
        );

        String sourceUrlNullable = db
            .sql(
                "SELECT is_nullable FROM information_schema.columns WHERE table_name = 'offer' AND column_name = 'source_url'"
            )
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
        assertThat(sourceUrlNullable).isEqualTo("NO");

        List<String> keys = candidateKeys(query(RIYADH_LAT, RIYADH_LON, TEN_KM, "SA"));
        assertThat(keys)
            .contains("elig-servable")
            .doesNotContain("elig-withdrawn", "elig-expired", "elig-stale");

        List<String> legacy = spatial
            .findNearby(query(RIYADH_LAT, RIYADH_LON, TEN_KM, "SA"), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(legacy)
            .contains("elig-servable")
            .doesNotContain("elig-withdrawn", "elig-expired", "elig-stale");

        assertThat(details.findServableById(servable, TTL_DAYS).block()).isNotNull();
        assertThat(details.findServableById(withdrawn, TTL_DAYS).block()).isNull();
        assertThat(details.findServableById(expired, TTL_DAYS).block()).isNull();
        assertThat(details.findServableById(stale, TTL_DAYS).block()).isNull();
    }

    @Test
    void explicit_market_restriction_is_honoured_for_all_channels() {
        Long merchantId = insertMerchant("elig-market-merchant");
        Long riyadhBranch = insertBranch(merchantId, "Riyadh", RIYADH_LAT, RIYADH_LON);
        Long dubaiBranch = insertBranch(merchantId, "Dubai", DUBAI_LAT, DUBAI_LON);
        assertThat(riyadhBranch).isNotNull();
        assertThat(dubaiBranch).isNotNull();

        insertMarketOffer("market-instore-country-sa", OfferChannel.IN_STORE, merchantId, "COUNTRY", "SA");
        insertMarketOffer("market-instore-gcc", OfferChannel.IN_STORE, merchantId, "GCC", null);
        insertMarketOffer("market-instore-global", OfferChannel.IN_STORE, merchantId, "GLOBAL", null);
        insertMarketOffer("market-online-country-sa", OfferChannel.ONLINE, merchantId, "COUNTRY", "SA");
        insertMarketOffer("market-online-gcc", OfferChannel.ONLINE, merchantId, "GCC", null);
        insertMarketOffer("market-online-global", OfferChannel.ONLINE, merchantId, "GLOBAL", null);

        MarketResolution riyadhResolution = marketPolicy.resolve(RIYADH_LAT, RIYADH_LON, null);
        assertThat(riyadhResolution).isEqualTo(new MarketResolution(true, "SA"));
        MarketResolution dubaiResolution = marketPolicy.resolve(DUBAI_LAT, DUBAI_LON, null);
        assertThat(dubaiResolution).isEqualTo(new MarketResolution(true, "AE"));
        MarketResolution londonResolution = marketPolicy.resolve(LONDON_LAT, LONDON_LON, null);
        assertThat(londonResolution.marketResolved()).isFalse();
        assertThat(londonResolution.resolvedCountry()).isNull();

        assertThat(candidateKeys(query(RIYADH_LAT, RIYADH_LON, TEN_KM, riyadhResolution.resolvedCountry())))
            .containsExactlyInAnyOrder(
                "market-instore-country-sa",
                "market-instore-gcc",
                "market-instore-global",
                "market-online-country-sa",
                "market-online-gcc",
                "market-online-global"
            );
        assertThat(candidateKeys(query(DUBAI_LAT, DUBAI_LON, TEN_KM, dubaiResolution.resolvedCountry())))
            .containsExactlyInAnyOrder(
                "market-instore-gcc",
                "market-instore-global",
                "market-online-gcc",
                "market-online-global"
            );
        assertThat(
            candidateKeys(
                query(
                    LONDON_LAT,
                    LONDON_LON,
                    TEN_KM,
                    londonResolution.resolvedCountry() == null ? "" : londonResolution.resolvedCountry()
                )
            )
        )
            .containsExactlyInAnyOrder("market-instore-global", "market-online-global");

        assertThat(marketPolicy.visible("COUNTRY", "SA", dubaiResolution)).isFalse();
        assertThat(marketPolicy.visible("GCC", null, londonResolution)).isFalse();
        assertThat(marketPolicy.visible("GLOBAL", null, londonResolution)).isTrue();
    }

    @Test
    void explicit_branch_restriction_outside_radius_excludes_offer_but_same_brand_branch_does_not_satisfy_it() {
        Long merchantId = insertMerchant("elig-branch-merchant");
        Long nearBranch = insertBranch(merchantId, "Riyadh", RIYADH_LAT, RIYADH_LON);
        Long farBranch = insertBranch(merchantId, "Riyadh", FAR_BRANCH_LAT, FAR_BRANCH_LON);
        Long farOffer = insertOffer(
            "branch-restriction-far",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            farBranch,
            "https://example.test/offers/branch-restriction-far",
            now(),
            "GLOBAL",
            null,
            null
        );
        insertOffer(
            "branch-restriction-near",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            nearBranch,
            "https://example.test/offers/branch-restriction-near",
            now(),
            "GLOBAL",
            null,
            null
        );

        assertThat(candidateKeys(query(RIYADH_LAT, RIYADH_LON, TEN_KM, "SA")))
            .contains("branch-restriction-near")
            .doesNotContain("branch-restriction-far");

        List<String> legacy = spatial
            .findNearby(query(RIYADH_LAT, RIYADH_LON, TEN_KM, "SA"), TTL_DAYS)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(legacy).contains("branch-restriction-near").doesNotContain("branch-restriction-far");

        assertThat(candidateKeys(query(FAR_BRANCH_LAT, FAR_BRANCH_LON, 1_000, "SA")))
            .contains("branch-restriction-far")
            .doesNotContain("branch-restriction-near");
        assertThat(details.findServableById(farOffer, TTL_DAYS).block()).isNotNull();
    }

    @Test
    void categories_enum_filter_still_filters_legacy_enum() {
        Long merchantId = insertMerchant("elig-category-merchant");
        Long branchId = insertBranch(merchantId, "Riyadh", RIYADH_LAT, RIYADH_LON);
        insertOffer(
            "category-dining",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            merchantId,
            branchId,
            "https://example.test/offers/category-dining",
            now(),
            "GLOBAL",
            null,
            null
        );
        insertOffer(
            "category-grocery",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.GROCERY,
            merchantId,
            branchId,
            "https://example.test/offers/category-grocery",
            now(),
            "GLOBAL",
            null,
            null
        );

        assertThat(
            candidateKeys(
                query("SA", null, Set.of(OfferCategory.DINING), null, List.of(), Set.of(), Set.of())
            )
        )
            .contains("category-dining")
            .doesNotContain("category-grocery");
        assertThat(
            candidateKeys(
                query("SA", null, Set.of(OfferCategory.GROCERY), null, List.of(), Set.of(), Set.of())
            )
        )
            .contains("category-grocery")
            .doesNotContain("category-dining");
        assertThat(candidateKeys(query("SA", null, Set.of(), null, List.of(), Set.of(), Set.of())))
            .contains("category-dining", "category-grocery");

        List<String> legacy = spatial
            .findNearby(
                new NearbyQuery(
                    RIYADH_LAT,
                    RIYADH_LON,
                    TEN_KM,
                    null,
                    null,
                    200,
                    Set.of(OfferCategory.GROCERY),
                    null,
                    List.of()
                ),
                TTL_DAYS
            )
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
        assertThat(legacy).contains("category-grocery").doesNotContain("category-dining");
    }

    @Test
    void merchant_issuer_card_kind_q_and_optional_taxonomy_filters_are_applied() {
        Long firstMerchant = insertMerchant("elig-filter-m1");
        Long firstBranch = insertBranch(firstMerchant, "Riyadh", RIYADH_LAT, RIYADH_LON);
        Long secondMerchant = insertMerchant("elig-filter-m2");
        Long secondBranch = insertBranch(secondMerchant, "Riyadh", RIYADH_LAT + 0.001, RIYADH_LON + 0.001);
        Long card = Fixtures.insertCardProduct(db, "STC Bank", "Elig IT Platinum", "mada", "credit", "platinum", null);

        Long plain = insertOffer(
            "filter-plain",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            firstMerchant,
            firstBranch,
            "https://example.test/offers/filter-plain",
            now(),
            "GLOBAL",
            null,
            null
        );
        Fixtures.insertRule(db, plain, EligibilityKind.NONE, null, null, null, null, null, "No card", null);
        Long issuerOffer = insertOffer(
            "filter-issuer-rule",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            secondMerchant,
            secondBranch,
            "https://example.test/offers/filter-issuer-rule",
            now(),
            "GLOBAL",
            null,
            null
        );
        Fixtures.insertRule(
            db,
            issuerOffer,
            EligibilityKind.CARD,
            null,
            "Riyad Bank|Al Rajhi Bank",
            null,
            null,
            null,
            "Issuer rule",
            null
        );
        Long productOffer = insertOffer(
            "filter-card-product",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferChannel.IN_STORE,
            OfferCategory.DINING,
            secondMerchant,
            secondBranch,
            "https://example.test/offers/filter-card-product",
            now(),
            "GLOBAL",
            null,
            null
        );
        Fixtures.insertRule(
            db,
            productOffer,
            EligibilityKind.CARD,
            card,
            null,
            null,
            null,
            null,
            "Card product rule",
            null
        );

        assertThat(candidateKeys(query("SA", null, Set.of(), null, List.of(), Set.of(firstMerchant), Set.of())))
            .contains("filter-plain")
            .doesNotContain("filter-issuer-rule", "filter-card-product");
        assertThat(candidateKeys(query("SA", null, Set.of(), null, List.of(), Set.of(), Set.of("Al Rajhi Bank"))))
            .contains("filter-issuer-rule")
            .doesNotContain("filter-card-product", "filter-plain");
        assertThat(candidateKeys(query("SA", null, Set.of(), null, List.of(), Set.of(), Set.of("STC Bank"))))
            .contains("filter-card-product")
            .doesNotContain("filter-issuer-rule", "filter-plain");
        assertThat(candidateKeys(query("SA", null, Set.of(), null, List.of(card), Set.of(), Set.of())))
            .contains("filter-card-product")
            .doesNotContain("filter-issuer-rule", "filter-plain");
        assertThat(candidateKeys(query("SA", EligibilityKind.NONE, Set.of(), null, List.of(), Set.of(), Set.of())))
            .contains("filter-plain")
            .doesNotContain("filter-issuer-rule", "filter-card-product");
        assertThat(candidateKeys(query("SA", null, Set.of(), "FILTER-PLAIN", List.of(), Set.of(), Set.of())))
            .contains("filter-plain")
            .doesNotContain("filter-issuer-rule", "filter-card-product");

        NearbyQuery ignoredTaxonomy = new NearbyQuery(
            RIYADH_LAT,
            RIYADH_LON,
            TEN_KM,
            null,
            null,
            MAX_CANDIDATES,
            Set.of(),
            null,
            List.of(),
            "SA",
            Set.of(),
            0,
            Set.of("NO_SUCH_CATEGORY"),
            Set.of("NO_SUCH_TYPE"),
            Set.of(),
            Set.of("no-such-brand"),
            Set.of()
        );
        assertThat(candidateKeys(ignoredTaxonomy)).contains("filter-plain", "filter-issuer-rule", "filter-card-product");
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1);
    }

    private static NearbyQuery query(double latitude, double longitude, int radiusMetres, String countryCode) {
        return new NearbyQuery(
            latitude,
            longitude,
            radiusMetres,
            null,
            null,
            MAX_CANDIDATES,
            Set.of(),
            null,
            List.of(),
            countryCode,
            Set.of(),
            0,
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of()
        );
    }

    private static NearbyQuery query(
        String countryCode,
        EligibilityKind eligibilityKind,
        Set<OfferCategory> categories,
        String q,
        List<Long> cardProductIds,
        Set<Long> merchantIds,
        Set<String> issuers
    ) {
        return new NearbyQuery(
            RIYADH_LAT,
            RIYADH_LON,
            TEN_KM,
            eligibilityKind,
            null,
            MAX_CANDIDATES,
            categories,
            q,
            cardProductIds,
            countryCode,
            Set.of(),
            0,
            Set.of(),
            Set.of(),
            merchantIds,
            Set.of(),
            issuers
        );
    }

    private List<String> candidateKeys(NearbyQuery query) {
        return candidates
            .findCandidates(query, TTL_DAYS, MAX_CANDIDATES)
            .collectList()
            .block()
            .stream()
            .map(OfferSummary::offerKey)
            .toList();
    }

    private Long insertMerchant(String slug) {
        return Fixtures.insertMerchant(db, slug, "Eligibility IT " + slug, null, "DINING", null, null, null, null);
    }

    private Long insertBranch(Long merchantId, String city, double latitude, double longitude) {
        return Fixtures.insertBranch(db, merchantId, city, "Branch " + city, null, null, latitude, longitude);
    }

    private void insertMarketOffer(
        String offerKey,
        OfferChannel channel,
        Long merchantId,
        String marketScope,
        String countryCode
    ) {
        insertOffer(
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            channel,
            OfferCategory.DINING,
            merchantId,
            null,
            "https://example.test/offers/" + offerKey,
            now(),
            marketScope,
            countryCode,
            null
        );
    }

    private Long insertOffer(
        String offerKey,
        DatasetTier datasetTier,
        OfferStatus status,
        OfferChannel channel,
        OfferCategory category,
        Long merchantId,
        Long branchId,
        String sourceUrl,
        LocalDateTime verifiedAt,
        String marketScope,
        String countryCode,
        String cityKey
    ) {
        Long offerId = Fixtures.insertOffer(
            db,
            offerKey,
            datasetTier,
            status,
            "Eligibility IT " + offerKey,
            null,
            "Eligibility IT summary",
            null,
            category,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            sourceUrl == null ? "https://example.test/offers/" + offerKey : sourceUrl,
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
                "UPDATE offer SET market_scope = :marketScope, country_code = :countryCode, city_key = :cityKey, source_url = :sourceUrl WHERE id = :id"
            )
            .bind("id", offerId)
            .bind("marketScope", marketScope == null ? "GLOBAL" : marketScope);
        spec = countryCode == null ? spec.bindNull("countryCode", String.class) : spec.bind("countryCode", countryCode);
        spec = cityKey == null ? spec.bindNull("cityKey", String.class) : spec.bind("cityKey", cityKey);
        spec = sourceUrl == null ? spec.bindNull("sourceUrl", String.class) : spec.bind("sourceUrl", sourceUrl);
        spec.fetch().rowsUpdated().block();
        return offerId;
    }
}

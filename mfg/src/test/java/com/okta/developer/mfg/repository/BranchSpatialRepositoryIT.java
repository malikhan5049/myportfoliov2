package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class BranchSpatialRepositoryIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final int TEN_KM = 10_000;
    private static final int TTL_DAYS = 3650;
    private static final LocalDateTime VERIFIED_AT = LocalDateTime.of(2026, 12, 18, 0, 0);

    /** A probe spot about 40 km from central Riyadh, at coordinates no seed branch occupies. */
    private static final double PROBE_LAT = 25.06;
    private static final double PROBE_LON = 46.06;

    private static final List<String> SEED_CORE_NEARBY = List.of(
        "seed-tamimi-markets-weekly-flyer",
        "seed-tamimi-markets-sa-weekly-flyer",
        "seed-tamimi-markets-weekly-offers",
        "entertainer-ksa-roka-1",
        "entertainer-ksa-black-tap-1",
        "seed-stc-sulalat-coffee-sulalat-coffee"
    );

    private static final List<String> SEED_CORE_ONLINE = List.of(
        "seed-webook-riyad-15-off",
        "seed-tktah-up-to-70-off",
        "seed-stc-abla-roastery-alsalman",
        "seed-panda-tamara-sukkary-rutab-500g",
        "seed-panda-tamara-date-paste-1kg",
        "seed-panda-dates-palms-sabbakah-1kg",
        "seed-panda-tamaraa-dates-nabtat-ali-1kg",
        "seed-panda-tamara-dates-sukkary-rutab-1kg"
    );

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    BranchSpatialRepository spatial;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    private NearbyQuery query(EligibilityKind kind, Long cardProductId) {
        return new NearbyQuery(RIYADH_LAT, RIYADH_LON, TEN_KM, kind, cardProductId, 100);
    }

    private NearbyQuery browseQuery(Set<OfferCategory> categories, String q, List<Long> cardProductIds) {
        return new NearbyQuery(RIYADH_LAT, RIYADH_LON, TEN_KM, null, null, 100, categories, q, cardProductIds);
    }

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private static OfferSummary byKey(List<OfferSummary> rows, String offerKey) {
        return rows.stream().filter(o -> o.offerKey().equals(offerKey)).findFirst().orElseThrow();
    }

    private List<String> nearbyKeys(NearbyQuery query) {
        return spatial.findNearby(query, TTL_DAYS).collectList().block().stream().map(OfferSummary::offerKey).toList();
    }

    private List<String> onlineKeys(NearbyQuery query) {
        return spatial.findOnline(query, TTL_DAYS).collectList().block().stream().map(OfferSummary::offerKey).toList();
    }

    private Long insertProbeMerchant(String slug) {
        return Fixtures.insertMerchant(db, slug, "Probe Merchant", null, "DINING", null, null, null, null);
    }

    private Long insertProbeOffer(
        String offerKey,
        DatasetTier tier,
        OfferStatus status,
        OfferCategory category,
        OfferChannel channel,
        Long merchantId,
        Long branchId
    ) {
        return Fixtures.insertOffer(
            db,
            offerKey,
            tier,
            status,
            "10% off probe",
            null,
            null,
            null,
            category,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/" + offerKey,
            VERIFIED_AT,
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            branchId
        );
    }

    private Long insertNoneOffer(
        String offerKey,
        DatasetTier tier,
        OfferStatus status,
        Long merchantId,
        Long branchId
    ) {
        Long id = insertProbeOffer(offerKey, tier, status, OfferCategory.DINING, OfferChannel.IN_STORE, merchantId, branchId);
        Fixtures.insertRule(db, id, EligibilityKind.NONE, null, null, null, null, null, null, null);
        return id;
    }

    private Long insertCardOffer(
        String offerKey,
        Long merchantId,
        Long branchId,
        Long cardProductId,
        String issuer,
        String network,
        String type
    ) {
        Long id = insertProbeOffer(offerKey, DatasetTier.CORE, OfferStatus.ACTIVE, OfferCategory.DINING, OfferChannel.IN_STORE, merchantId, branchId);
        Fixtures.insertRule(db, id, EligibilityKind.CARD, cardProductId, issuer, network, type, null, "Probe card eligibility", null);
        return id;
    }

    @Test
    void nearby_returns_the_six_core_offers_that_resolve_within_ten_km_of_central_riyadh() {
        // Curated CORE seed measured at central Riyadh: 3 merchant-wide Tamimi rows resolve through the single
        // Tamimi branch inside the radius, then the branch-specific Roka and Black Tap rows, then Sulalat's branch.
        List<OfferSummary> nearby = spatial.findNearby(query(null, null), TTL_DAYS).collectList().block();

        assertThat(nearby).hasSizeGreaterThanOrEqualTo(6);
        assertThat(nearby).extracting(OfferSummary::offerKey).containsAll(SEED_CORE_NEARBY);
        assertThat(nearby)
            .extracting(OfferSummary::distanceMetres)
            .allSatisfy(d -> assertThat(d).isNotNull().isPositive())
            .isSortedAccordingTo(Comparator.naturalOrder());
        assertThat(nearby).allSatisfy(o -> assertThat(o.channel()).isNotEqualTo(OfferChannel.ONLINE));
        assertThat(nearby).allSatisfy(o -> assertThat(o.sourceUrl()).isNotBlank());
        assertThat(nearby).allSatisfy(o -> {
            assertThat(o.branchLatitude()).isNotNull();
            assertThat(o.branchLongitude()).isNotNull();
        });
        assertThat(nearby).anyMatch(o -> o.offerKey().equals("entertainer-ksa-tgi-fridays-1"));

        OfferSummary tamimi = byKey(nearby, "seed-tamimi-markets-weekly-flyer");
        assertThat(tamimi.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(tamimi.condition()).isNull();
        assertThat(tamimi.flyerPages()).isEqualTo(42);
        assertThat(tamimi.branchCity()).isEqualTo("Riyadh");
        assertThat(tamimi.branchLatitude()).isCloseTo(24.690727, within(1e-6));
        assertThat(tamimi.branchLongitude()).isCloseTo(46.682072, within(1e-6));
        assertThat(tamimi.validFrom()).isNull();
        assertThat(tamimi.validTo()).isNull();

        OfferSummary roka = byKey(nearby, "entertainer-ksa-roka-1");
        assertThat(roka.offerKey()).isEqualTo("entertainer-ksa-roka-1");
        assertThat(roka.eligibilityKind()).isEqualTo(EligibilityKind.PROGRAMME);
        assertThat(roka.eligibilityTextEn()).isEqualTo("Requires an ENTERTAINER membership");
        assertThat(roka.condition()).isEqualTo(OfferCondition.SERVICE);
        assertThat(roka.merchantNameEn()).isEqualTo("ROKA");
        assertThat(roka.branchCity()).isEqualTo("Riyadh");
        assertThat(roka.branchAddressEn()).isNotBlank();
        assertThat(roka.branchLatitude()).isCloseTo(24.705626, within(1e-6));
        assertThat(roka.branchLongitude()).isCloseTo(46.706402, within(1e-6));
        assertThat(roka.validFrom()).isNull();
        assertThat(roka.validTo()).isNull();

        OfferSummary sulalat = byKey(nearby, "seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(sulalat.offerKey()).isEqualTo("seed-stc-sulalat-coffee-sulalat-coffee");
        assertThat(sulalat.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(sulalat.eligibilityTextEn()).isEqualTo("STC Bank cards (mada, Visa prepaid and credit)");
        assertThat(sulalat.branchLatitude()).isCloseTo(24.7054497, within(1e-6));
        assertThat(sulalat.branchLongitude()).isCloseTo(46.7483435, within(1e-6));
        assertThat(sulalat.validFrom()).isNull();
        // Raw stored window upper bound: seed valid_to 2027-12-31 is stored as the next midnight (2028-01-01).
        assertThat(sulalat.validTo()).isEqualTo(LocalDate.of(2028, 1, 1));
    }

    @Test
    void online_only_core_offers_are_a_separate_group_with_no_distance() {
        List<OfferSummary> online = spatial.findOnline(query(null, null), TTL_DAYS).collectList().block();
        assertThat(online).isNotEmpty();
        assertThat(online).extracting(OfferSummary::offerKey).containsAll(SEED_CORE_ONLINE);
        assertThat(online).allSatisfy(o -> {
            assertThat(o.channel()).isEqualTo(OfferChannel.ONLINE);
            assertThat(o.distanceMetres()).isNull();
            assertThat(o.branchId()).isNull();
            assertThat(o.branchCity()).isNull();
            assertThat(o.branchLatitude()).isNull();
            assertThat(o.branchLongitude()).isNull();
        });

        OfferSummary webook = byKey(online, "seed-webook-riyad-15-off");
        assertThat(webook.offerKey()).isEqualTo("seed-webook-riyad-15-off");
        assertThat(webook.branchLatitude()).isNull();
        assertThat(webook.branchLongitude()).isNull();
        assertThat(webook.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(webook.eligibilityTextEn())
            .isEqualTo("Riyad Bank Mastercard credit, debit or prepaid cards issued in KSA");
        assertThat(webook.validFrom()).isNull();
        assertThat(webook.validTo()).isEqualTo(LocalDate.of(2028, 1, 1));
        assertThat(webook.flyerUrl()).isNull();
    }

    @Test
    void branch_resolution_uses_branch_specific_target_or_merchant_wide_and_never_sibling_branches() {
        // Tamimi CORE offers are merchant-wide (no branch_id) and appear through a Tamimi branch inside the radius.
        assertThat(nearbyKeys(query(null, null)))
            .contains("seed-tamimi-markets-weekly-flyer", "seed-tamimi-markets-weekly-offers");

        Long equalCafeId = Fixtures.merchantId(db, "equal-cafe");
        insertNoneOffer("equal-cafe-merchant-wide-core", DatasetTier.CORE, OfferStatus.ACTIVE, equalCafeId, null);

        // Barbar has branches inside the Riyadh radius, but this CORE offer is branch-specific to a far branch.
        Long barbarId = Fixtures.merchantId(db, "barbar");
        Long farBranch = Fixtures.insertBranch(db, barbarId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);
        Long farOffer = insertNoneOffer("barbar-far-branch-core", DatasetTier.CORE, OfferStatus.ACTIVE, barbarId, farBranch);
        assertThat(farOffer).isNotNull();

        assertThat(nearbyKeys(query(null, null)))
            .containsAll(SEED_CORE_NEARBY)
            .doesNotContain("equal-cafe-merchant-wide-core", "barbar-far-branch-core");
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100)))
            .containsExactly("barbar-far-branch-core");
    }

    @Test
    void eligibility_filters_are_applied_in_sql() {
        assertThat(nearbyKeys(query(EligibilityKind.CARD, null)))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain(
                "entertainer-ksa-roka-1",
                "entertainer-ksa-black-tap-1",
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(nearbyKeys(query(EligibilityKind.PROGRAMME, null)))
            .contains("entertainer-ksa-roka-1", "entertainer-ksa-black-tap-1")
            .doesNotContain(
                "seed-stc-sulalat-coffee-sulalat-coffee",
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(nearbyKeys(query(EligibilityKind.NONE, null)))
            .contains(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            )
            .doesNotContain(
                "seed-stc-sulalat-coffee-sulalat-coffee",
                "entertainer-ksa-roka-1",
                "entertainer-ksa-black-tap-1"
            );
        assertThat(spatial.findNearby(query(null, 999_999L), TTL_DAYS).collectList().block()).isEmpty();

        Long stcCard = Fixtures.cardProductId(db, "STC Bank", "Platinum Credit Card");
        assertThat(nearbyKeys(query(null, stcCard)))
            .contains("seed-stc-sulalat-coffee-sulalat-coffee")
            .doesNotContain(
                "seed-tamimi-markets-weekly-flyer",
                "entertainer-ksa-roka-1",
                "entertainer-ksa-black-tap-1",
                "entertainer-ksa-tgi-fridays-1"
            );

        Long cardProbeMerchant = insertProbeMerchant("online-card-probe-merchant");
        Long matchingCardOffer = insertProbeOffer(
            "online-card-stc-probe",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferCategory.DINING,
            OfferChannel.ONLINE,
            cardProbeMerchant,
            null
        );
        Fixtures.insertRule(
            db,
            matchingCardOffer,
            EligibilityKind.CARD,
            stcCard,
            null,
            null,
            null,
            null,
            "STC card rule",
            null
        );
        Long otherCardOffer = insertProbeOffer(
            "online-card-other-probe",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferCategory.DINING,
            OfferChannel.ONLINE,
            cardProbeMerchant,
            null
        );
        Fixtures.insertRule(
            db,
            otherCardOffer,
            EligibilityKind.CARD,
            null,
            "Riyad Bank",
            null,
            null,
            null,
            "Other card rule",
            null
        );

        assertThat(onlineKeys(query(null, null))).contains("online-card-stc-probe", "online-card-other-probe");
        assertThat(onlineKeys(query(null, stcCard)))
            .contains("online-card-stc-probe")
            .doesNotContain(
                "online-card-other-probe",
                "seed-webook-riyad-15-off",
                "seed-panda-tamara-sukkary-rutab-500g"
            );
    }

    @Test
    void categories_and_q_filters_are_applied_in_sql() {
        assertThat(nearbyKeys(browseQuery(Set.of(OfferCategory.GROCERY), null, List.of())))
            .containsExactly(
                "seed-tamimi-markets-weekly-flyer",
                "seed-tamimi-markets-sa-weekly-flyer",
                "seed-tamimi-markets-weekly-offers"
            );
        assertThat(onlineKeys(browseQuery(Set.of(OfferCategory.GROCERY), null, List.of()))).hasSize(5);
        assertThat(nearbyKeys(browseQuery(Set.of(), "WEEKLY", List.of())))
            .containsExactlyElementsOf(SEED_CORE_NEARBY.subList(0, 3));
        assertThat(onlineKeys(browseQuery(Set.of(), "_", List.of()))).isEmpty();
    }

    @Test
    void a_second_exact_rule_is_matched_by_its_card_product() {
        Long merchantId = insertProbeMerchant("multi-card-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, 26.35, 47.35);
        Long offerId = insertProbeOffer(
            "multi-card-probe",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            merchantId,
            branchId
        );
        Long first = Fixtures.cardProductId(db, "Al Rajhi Bank", "Platinum Credit Card");
        Long second = Fixtures.cardProductId(db, "Al Rajhi Bank", "Platinum Charge Credit Card");
        Fixtures.insertRule(db, offerId, EligibilityKind.CARD, first, null, null, null, null, "Probe eligibility", null);
        Fixtures.insertRule(db, offerId, EligibilityKind.CARD, second, null, null, null, null, "Probe eligibility", null);

        NearbyQuery bySecondCard = new NearbyQuery(26.35, 47.35, 5_000, null, second, 100);
        assertThat(nearbyKeys(bySecondCard)).containsExactly("multi-card-probe");
    }

    @Test
    void a_past_valid_to_hides_an_offer_while_a_future_one_shows_it() {
        Long merchantId = insertProbeMerchant("expiry-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, 25.05, 46.05);
        Long expired = insertNoneOffer("expiry-probe-past", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        Long future = insertNoneOffer("expiry-probe-future", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Fixtures.insertWindow(db, expired, null, now.minusDays(1), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, future, null, now.plusDays(1), null, null, null, "Asia/Riyadh");

        NearbyQuery far = new NearbyQuery(25.05, 46.05, 5_000, null, null, 100);
        assertThat(nearbyKeys(far)).containsExactly("expiry-probe-future");
        assertThat(spatial.findNearby(query(null, null), TTL_DAYS).collectList().block()).hasSizeGreaterThanOrEqualTo(6);
    }

    @Test
    void an_offer_is_served_only_inside_its_window() {
        Long merchantId = insertProbeMerchant("window-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);
        Long future = insertNoneOffer("window-probe-future", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        Long current = insertNoneOffer("window-probe-current", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        insertNoneOffer("window-probe-none", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Fixtures.insertWindow(db, future, now.plusDays(60), now.plusDays(120), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, current, now.minusDays(1), now.plusDays(1), null, null, null, "Asia/Riyadh");

        List<String> keys = nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100));
        assertThat(keys).containsExactlyInAnyOrder("window-probe-current", "window-probe-none");
    }

    @Test
    void core_only_filter_excludes_background_withdrawn_and_expired_offers() {
        Long merchantId = insertProbeMerchant("core-filter-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);
        insertNoneOffer("core-filter-background", DatasetTier.BACKGROUND, OfferStatus.ACTIVE, merchantId, branchId);
        insertNoneOffer("core-filter-withdrawn", DatasetTier.CORE, OfferStatus.WITHDRAWN, merchantId, branchId);
        Long expired = insertNoneOffer("core-filter-expired", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);
        Fixtures.insertWindow(db, expired, null, LocalDateTime.now(ZoneOffset.UTC).minusDays(1), null, null, null, "Asia/Riyadh");
        insertNoneOffer("core-filter-served", DatasetTier.CORE, OfferStatus.ACTIVE, merchantId, branchId);

        List<String> keys = nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100));
        assertThat(keys).contains("core-filter-background", "core-filter-served").doesNotContain("core-filter-withdrawn", "core-filter-expired");
    }

    @Test
    void d22_card_scope_matching_is_and_across_fields_and_or_within_pipe_lists() {
        Long merchantId = insertProbeMerchant("scope-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);
        Long productCredit = Fixtures.insertCardProduct(db, "Riyad Bank", "Probe Riyad Credit", "Mastercard", "credit", "platinum", null);
        Long productDebit = Fixtures.insertCardProduct(db, "Riyad Bank", "Probe Riyad Debit", "Mastercard", "debit", null, null);
        Long productVisa = Fixtures.insertCardProduct(db, "Probe Network Bank", "Probe Visa Credit", "Visa", "credit", null, null);
        Long productMcard = Fixtures.insertCardProduct(db, "Probe Network Bank", "Probe Mcard Credit", "Mastercard", "credit", null, null);
        Long productAmex = Fixtures.insertCardProduct(db, "Other Bank", "Probe Amex", "Amex", "charge", null, null);

        insertCardOffer("scope-issuer-type", merchantId, branchId, null, "Riyad Bank", null, "credit");
        insertCardOffer("scope-network-pipe", merchantId, branchId, null, null, "Mastercard|Visa", null);
        insertCardOffer("scope-unscoped", merchantId, branchId, null, null, null, null);
        insertCardOffer("scope-exact-a", merchantId, branchId, productCredit, null, null, null);
        insertCardOffer("scope-case", merchantId, branchId, null, "riyad bank", "mastercard", "CREDIT");

        NearbyQuery probe = new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of());

        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of(productCredit))))
            .containsExactlyInAnyOrder("scope-issuer-type", "scope-network-pipe", "scope-exact-a", "scope-case");
        // Debit product matches the issuer+type rule? No - AND across fields rejects type debit; network pipe matches.
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of(productDebit))))
            .containsExactly("scope-network-pipe");
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of(productVisa))))
            .containsExactly("scope-network-pipe");
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of(productMcard))))
            .containsExactly("scope-network-pipe");
        // Amex / Other Bank matches no rule; the unscoped CARD rule never matches any my-cards filter.
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100, Set.of(), null, List.of(productAmex))))
            .isEmpty();
        assertThat(
            nearbyKeys(
                new NearbyQuery(
                    PROBE_LAT,
                    PROBE_LON,
                    1_000,
                    null,
                    null,
                    100,
                    Set.of(),
                    null,
                    List.of(productCredit, productDebit, productVisa, productMcard, productAmex)
                )
            )
        ).doesNotContain("scope-unscoped");

        // Legacy single cardProductId folds into the same effective card list.
        assertThat(nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, productCredit, 100)))
            .containsExactlyInAnyOrder("scope-issuer-type", "scope-network-pipe", "scope-exact-a", "scope-case");
        assertThat(probe.latitude()).isEqualTo(PROBE_LAT);
    }

    @Test
    void no_tim_hortons_row_appears_in_a_ten_km_result() {
        // Branch-specific Tim Hortons rows carry their own coordinates beyond the radius while their merchant has
        // branches inside it; a join on merchant_id alone would return them through a sibling branch.
        List<String> keys = nearbyKeys(query(null, null));
        assertThat(keys).hasSizeGreaterThanOrEqualTo(6);
        assertThat(keys).noneMatch(k -> k.startsWith("entertainer-ksa-tim-hortons"));
    }

    @Test
    void latitude_and_longitude_cannot_be_swapped() {
        // The seed sits at 24.7136 N / 46.6753 E. A query built from the swapped pair is in the Gulf of Aden,
        // thousands of kilometres away, so an argument-order mistake returns nothing.
        NearbyQuery swapped = new NearbyQuery(RIYADH_LON, RIYADH_LAT, TEN_KM, null, null, 100);
        assertThat(spatial.findNearby(swapped, TTL_DAYS).collectList().block()).isEmpty();
    }

    @Test
    void stale_core_offers_are_hidden_under_a_seven_day_ttl_but_shown_under_a_long_ttl() {
        Long merchantId = insertProbeMerchant("freshness-probe-merchant");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, PROBE_LAT, PROBE_LON);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Long fresh = Fixtures.insertOffer(
            db,
            "freshness-probe-fresh",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "10% off fresh probe",
            null,
            null,
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/freshness-probe-fresh",
            now.minusDays(1),
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            branchId
        );
        Fixtures.insertRule(db, fresh, EligibilityKind.NONE, null, null, null, null, null, null, null);
        Long stale = Fixtures.insertOffer(
            db,
            "freshness-probe-stale",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "10% off stale probe",
            null,
            null,
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/freshness-probe-stale",
            now.minusDays(8),
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            branchId
        );
        Fixtures.insertRule(db, stale, EligibilityKind.NONE, null, null, null, null, null, null, null);
        Fixtures.insertWindow(db, fresh, null, now.plusDays(30), null, null, null, "Asia/Riyadh");
        Fixtures.insertWindow(db, stale, null, now.plusDays(30), null, null, null, "Asia/Riyadh");

        NearbyQuery probe = new NearbyQuery(PROBE_LAT, PROBE_LON, 1_000, null, null, 100);
        assertThat(spatial.findNearby(probe, 7).collectList().block())
            .extracting(OfferSummary::offerKey)
            .containsExactly("freshness-probe-fresh");
        assertThat(spatial.findNearby(probe, TTL_DAYS).collectList().block())
            .extracting(OfferSummary::offerKey)
            .containsExactlyInAnyOrder("freshness-probe-fresh", "freshness-probe-stale");
    }
}

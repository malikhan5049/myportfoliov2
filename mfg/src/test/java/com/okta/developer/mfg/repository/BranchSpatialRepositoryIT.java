package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.Drafts;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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

    /** A probe spot about 40 km from central Riyadh, at coordinates no seed branch occupies. */
    private static final double PROBE_LAT = 25.06;
    private static final double PROBE_LON = 46.06;
    private static final LocalDate VERIFIED = LocalDate.of(2026, 12, 13);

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

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private List<String> nearbyKeys(NearbyQuery query) {
        return spatial.findNearby(query).collectList().block().stream().map(OfferSummary::offerKey).toList();
    }

    @Test
    void nearby_returns_the_twelve_offers_that_resolve_within_ten_km_of_central_riyadh() {
        // D2-4: this count measures the branch registry (29 branches, 15 inside the radius), not the query.
        // It moves only when branches.csv grows; update it deliberately, with the new branch count, not to make a build green.
        List<OfferSummary> nearby = spatial.findNearby(query(null, null)).collectList().block();

        assertThat(nearby).hasSize(12);
        assertThat(nearby)
            .extracting(OfferSummary::offerKey)
            .contains(
                "entertainer-ksa-tgi-fridays-1",
                "entertainer-ksa-tgi-fridays-2",
                "entertainer-ksa-barbar-1",
                "entertainer-ksa-barbar-2",
                "entertainer-ksa-papa-johns-1",
                "entertainer-ksa-papa-johns-2",
                "entertainer-ksa-roka-1",
                "entertainer-ksa-black-tap-1",
                "entertainer-ksa-sala-city-1",
                "entertainer-ksa-sala-city-2",
                "seed-costa-coffee-20-off",
                "seed-stc-sulalat-coffee-sulalat-coffee"
            )
            .doesNotContain("entertainer-ksa-tim-hortons-riyadh-1");
        assertThat(nearby.getFirst().offerKey()).isEqualTo("entertainer-ksa-tgi-fridays-1");
        assertThat(nearby.getFirst().distanceMetres()).isCloseTo(1457.0, offset(30.0));
        assertThat(nearby).allSatisfy(o -> assertThat(o.channel()).isNotEqualTo(OfferChannel.ONLINE));
        assertThat(nearby).allSatisfy(o -> assertThat(o.sourceUrl()).isNotBlank());
    }

    @Test
    void online_only_offers_are_a_separate_group_with_no_distance() {
        List<OfferSummary> online = spatial.findOnline(query(null, null)).collectList().block();
        assertThat(online).hasSize(6);
        assertThat(online).allSatisfy(o -> {
            assertThat(o.channel()).isEqualTo(OfferChannel.ONLINE);
            assertThat(o.distanceMetres()).isNull();
            assertThat(o.branchId()).isNull();
        });
    }

    @Test
    void a_merchant_wide_offer_appears_only_through_a_branch_of_its_merchant() {
        assertThat(nearbyKeys(query(null, null)))
            .contains("seed-costa-coffee-20-off")
            .doesNotContain("seed-equal-cafe-10-off");
    }

    @Test
    void eligibility_filters_are_applied_in_sql() {
        long card = spatial.findNearby(query(EligibilityKind.CARD, null)).collectList().block().size();
        long programme = spatial.findNearby(query(EligibilityKind.PROGRAMME, null)).collectList().block().size();
        assertThat(card).isEqualTo(2);
        assertThat(programme).isEqualTo(10);
        assertThat(spatial.findNearby(query(null, 999_999L)).collectList().block()).isEmpty();
    }

    /**
     * A pipe list of {@code card_keys} names several cards that unlock the same offer, and the eligibility filter
     * is a plain {@code EXISTS} over {@code eligibility_rule.card_product_id} - so a second product must have its
     * own rule, or filtering on it silently returns nothing.
     */
    @Test
    void a_card_key_list_becomes_one_rule_per_resolved_product() {
        String offerKey = "multi-card-probe";
        offers
            .importOffers(
                new ListSourceAdapter(
                    List.of(
                        new SourceRow.Valid(1, Drafts.withCardKeys(offerKey, List.of("alrajhi-platinum-credit", "alrajhi-platinum-charge")))
                    )
                )
            )
            .block();

        long rules = db
            .sql(
                "SELECT count(*) FROM eligibility_rule er JOIN offer o ON o.id = er.offer_id " +
                    "WHERE o.offer_key = :key AND er.kind = 'CARD' AND er.card_product_id IS NOT NULL"
            )
            .bind("key", offerKey)
            .map((r, md) -> r.get(0, Long.class))
            .one()
            .block();
        assertThat(rules).isEqualTo(2);

        Long secondProduct = db
            .sql("SELECT id FROM card_product WHERE issuer = 'Al Rajhi Bank' AND name = 'Platinum Charge Credit Card'")
            .map((r, md) -> r.get(0, Long.class))
            .one()
            .block();
        assertThat(secondProduct).isNotNull();

        NearbyQuery bySecondCard = new NearbyQuery(26.35, 47.35, 5_000, null, secondProduct, 100);
        assertThat(nearbyKeys(bySecondCard)).containsExactly(offerKey);
    }

    @Test
    void a_past_valid_to_hides_an_offer_while_a_future_one_shows_it() {
        offers
            .importOffers(
                new ListSourceAdapter(
                    List.of(
                        new SourceRow.Valid(1, Drafts.expiredFarAway("expiry-probe-past")),
                        new SourceRow.Valid(2, Drafts.validUntilFarAway("expiry-probe-future"))
                    )
                )
            )
            .block();

        NearbyQuery far = new NearbyQuery(25.05, 46.05, 5_000, null, null, 100);
        List<String> keys = nearbyKeys(far);

        assertThat(keys).containsExactly("expiry-probe-future");
        assertThat(spatial.findNearby(query(null, null)).collectList().block()).hasSize(12);
    }

    /**
     * The window is the promise: an offer is servable when it has no window at all, or when at least one window is
     * current. A stored {@code valid_from} in the future is not yet current, so the offer must stay hidden; a
     * predicate that only checks {@code valid_to} serves a 2027 offer today and passes every other test here.
     */
    @Test
    void an_offer_is_served_only_inside_its_window() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        offers
            .importOffers(
                new ListSourceAdapter(
                    List.of(
                        new SourceRow.Valid(1, windowProbe("window-probe-future", today.plusDays(60), today.plusDays(120))),
                        new SourceRow.Valid(2, windowProbe("window-probe-current", today.minusDays(1), today.plusDays(1))),
                        new SourceRow.Valid(3, windowProbe("window-probe-none", null, null))
                    )
                )
            )
            .block();

        List<String> keys = nearbyKeys(new NearbyQuery(PROBE_LAT, PROBE_LON, TEN_KM, null, null, 100));

        assertThat(keys).contains("window-probe-current", "window-probe-none");
        assertThat(keys).doesNotContain("window-probe-future");
    }

    /**
     * A branch-specific probe at its own coordinates, belonging to a merchant the seed already has. Branch-specific
     * keeps it out of every radius drawn from the seed branches, so it cannot move this class's other counts.
     */
    private static OfferDraft windowProbe(String offerKey, LocalDate validFrom, LocalDate validTo) {
        return new OfferDraft(
            offerKey,
            SourceTier.AFFILIATE,
            com.okta.developer.mfg.domain.enumeration.DatasetTier.BACKGROUND,
            URI.create("https://example.test/offers/" + offerKey),
            VERIFIED,
            "barbar",
            "Barbar",
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            "Probe offer",
            null,
            null,
            null,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            null,
            "Riyadh",
            null,
            null,
            PROBE_LAT,
            PROBE_LON,
            null,
            null,
            null,
            null,
            EligibilityKind.CARD,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            "Probe eligibility",
            null,
            validFrom,
            validTo,
            null,
            null,
            null,
            null,
            OfferConfidence.MEDIUM,
            null
        );
    }

    @Test
    void no_tim_hortons_row_appears_in_a_ten_km_result() {
        // Three Tim Hortons offers carry their own coordinates 13.5 km from the centre while their
        // merchant has a branch inside the radius: a branch-specific offer resolves through its own
        // branch only, never through another branch of the same merchant. A join on merchant_id alone
        // returns 15 instead of 12 and passes every other assertion in this class.
        List<String> keys = nearbyKeys(query(null, null));
        assertThat(keys).hasSize(12);
        assertThat(keys).noneMatch(k -> k.startsWith("entertainer-ksa-tim-hortons"));
    }

    @Test
    void latitude_and_longitude_cannot_be_swapped() {
        // The seed sits at 24.7136 N / 46.6753 E. A query built from the swapped pair is in the Gulf of Aden,
        // thousands of kilometres away, so an argument-order mistake returns nothing instead of a plausible 12.
        NearbyQuery swapped = new NearbyQuery(RIYADH_LON, RIYADH_LAT, TEN_KM, null, null, 100);
        assertThat(spatial.findNearby(swapped).collectList().block()).isEmpty();
    }
}

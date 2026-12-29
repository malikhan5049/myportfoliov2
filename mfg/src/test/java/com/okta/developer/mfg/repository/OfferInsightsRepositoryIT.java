package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;

@IntegrationTest
@TestPropertySource(properties = { "mfg.features.taxonomy.enabled=true", "mfg.features.insights.enabled=true" })
class OfferInsightsRepositoryIT {

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    OfferInsightsRepository repository;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private Long insertMerchant(String slug, String nameEn, String nameAr) {
        return Fixtures.insertMerchant(db, slug, nameEn, nameAr, "GROCERY", null, null, null, null);
    }

    private Long freshOffer(String key, Long merchantId) {
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Insights " + key,
            null,
            "Insights probe",
            null,
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            null,
            null,
            null,
            "SAR",
            "https://example.test/offers/" + key,
            LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5),
            "HIGH",
            null,
            null,
            null,
            merchantId,
            null
        );
    }

    private void execute(String sql, Object... bindings) {
        DatabaseClient.GenericExecuteSpec spec = db.sql(sql);
        for (int i = 0; i < bindings.length; i += 2) {
            spec = spec.bind((String) bindings[i], bindings[i + 1]);
        }
        spec.fetch().rowsUpdated().block();
    }

    private void setCountry(Long offerId, String countryCode) {
        execute("UPDATE offer SET country_code = :countryCode WHERE id = :id", "countryCode", countryCode, "id", offerId);
    }

    private void setSource(Long offerId, String sourceId, int priority) {
        execute(
            "UPDATE offer SET source_id = :sourceId, source_priority = :priority WHERE id = :id",
            "sourceId",
            sourceId,
            "priority",
            priority,
            "id",
            offerId
        );
    }

    private void setDedupeKeyV2(Long offerId, String key) {
        execute("UPDATE offer SET dedupe_key_v2 = :dedupeKey WHERE id = :id", "dedupeKey", key, "id", offerId);
    }

    private void setLastObservedAt(Long offerId, LocalDateTime observedAt) {
        execute("UPDATE offer SET last_observed_at = :observedAt WHERE id = :id", "observedAt", observedAt, "id", offerId);
    }

    private void setLastVerifiedAt(Long offerId, LocalDateTime verifiedAt) {
        execute("UPDATE offer SET last_verified_at = :verifiedAt WHERE id = :id", "verifiedAt", verifiedAt, "id", offerId);
    }

    private void setBrandKey(Long merchantId, String brandKey) {
        execute("UPDATE merchant SET brand_key = :brandKey WHERE id = :id", "brandKey", brandKey, "id", merchantId);
    }

    private void tag(Long offerId, String code, boolean primary) {
        execute(
            "INSERT INTO offer_taxonomy_term (offer_id, term_code, confidence, derived_by, taxonomy_version, is_primary) " +
                "VALUES (:offerId, :code, 0.900, 'RULES', 1, :primary)",
            "offerId",
            offerId,
            "code",
            code,
            "primary",
            primary
        );
    }

    @Test
    void aggregates_servable_active_offers_globally_excluding_expired_withdrawn_stale_and_duplicates() {
        Long merchant = insertMerchant("insights-total-m", "Insights Total", null);

        Long freshSa = freshOffer("total-fresh-sa", merchant);
        setCountry(freshSa, "SA");
        Long freshAe = freshOffer("total-fresh-ae", merchant);
        setCountry(freshAe, "AE");

        Long expired = freshOffer("total-expired", merchant);
        Fixtures.insertWindow(db, expired, null, LocalDateTime.now(ZoneOffset.UTC).minusDays(1), null, null, null, "Asia/Riyadh");

        Long withdrawn = freshOffer("total-withdrawn", merchant);
        execute("UPDATE offer SET status = 'WITHDRAWN' WHERE id = :id", "id", withdrawn);

        Long staleObserved = freshOffer("total-stale-observed", merchant);
        setLastObservedAt(staleObserved, LocalDateTime.now(ZoneOffset.UTC).minusDays(8));

        Long staleVerified = freshOffer("total-stale-verified", merchant);
        setLastVerifiedAt(staleVerified, LocalDateTime.now(ZoneOffset.UTC).minusDays(8));

        Long duplicateWinner = freshOffer("total-dup-winner", merchant);
        setSource(duplicateWinner, "INSIGHTS_SRC_A", 20);
        setDedupeKeyV2(duplicateWinner, "insights-dedupe-total-pair");
        Long duplicateLoser = freshOffer("total-dup-loser", merchant);
        setSource(duplicateLoser, "INSIGHTS_SRC_B", 50);
        setDedupeKeyV2(duplicateLoser, "insights-dedupe-total-pair");

        OfferInsightsAggregate aggregate = repository.aggregate(null, 7).block();
        assertThat(aggregate).isNotNull();
        // fresh SA + fresh AE + one canonical winner of the duplicate pair; expired, withdrawn and both stale rows excluded.
        assertThat(aggregate.totalOffers()).isEqualTo(3L);
    }

    @Test
    void banks_count_offer_per_issuer_distinct_cards_and_multi_issuer_offers() {
        Long merchant = insertMerchant("insights-banks-m", "Insights Banks", null);
        Long saibCardA = Fixtures.insertCardProduct(db, "SAIB", "SAIB Card A", "VISA", "credit", "PLATINUM", null);
        Long saibCardB = Fixtures.insertCardProduct(db, "SAIB", "SAIB Card B", "MADA", "debit", null, null);
        Long alrajhiCardC = Fixtures.insertCardProduct(db, "ALRAJHI", "AlRajhi Card C", "VISA", "credit", null, null);

        Long offerOne = freshOffer("banks-offer-1", merchant);
        Fixtures.insertRule(db, offerOne, EligibilityKind.CARD, saibCardA, null, null, null, null, "Card A", null);

        Long offerTwo = freshOffer("banks-offer-2", merchant);
        Fixtures.insertRule(db, offerTwo, EligibilityKind.CARD, alrajhiCardC, "SAIB|ALRAJHI", null, null, null, "Multi issuer", null);
        Fixtures.insertRule(db, offerTwo, EligibilityKind.CARD, saibCardB, null, null, null, null, "Card B", null);

        Long offerThree = freshOffer("banks-offer-3", merchant);
        Fixtures.insertRule(db, offerThree, EligibilityKind.PROGRAMME, null, "SAIB", null, null, null, "Programme noise", null);

        OfferInsightsAggregate aggregate = repository.aggregate(null, 7).block();
        assertThat(aggregate).isNotNull();
        assertThat(aggregate.totalOffers()).isEqualTo(3L);
        assertThat(aggregate.banks()).containsExactly(new BankInsightRow("SAIB", 2L, 2L), new BankInsightRow("ALRAJHI", 1L, 1L));
    }

    @Test
    void stores_group_by_brand_key_then_merchant_id_with_lowest_merchant_id_and_canonical_names() {
        execute("INSERT INTO brand_registry (brand_key, canonical_name_en, canonical_name_ar) VALUES ('lulu', 'LuLu', 'LuLu AR')");
        Long luluRiyadh = insertMerchant("insights-lulu-1", "LuLu Riyadh", "LuLu Riyadh AR");
        setBrandKey(luluRiyadh, "lulu");
        Long luluJeddah = insertMerchant("insights-lulu-2", "LuLu Jeddah", "LuLu Jeddah AR");
        setBrandKey(luluJeddah, "lulu");
        Long solo = insertMerchant("insights-solo-market", "Solo Market", "Solo Market AR");

        freshOffer("stores-lulu-1a", luluRiyadh);
        freshOffer("stores-lulu-1b", luluRiyadh);
        freshOffer("stores-lulu-2", luluJeddah);
        freshOffer("stores-solo", solo);

        OfferInsightsAggregate aggregate = repository.aggregate(null, 7).block();
        assertThat(aggregate).isNotNull();
        assertThat(aggregate.stores()).containsExactly(
            new StoreInsightRow(luluRiyadh, "insights-lulu-1", "lulu", "LuLu", "LuLu AR", 3L),
            new StoreInsightRow(solo, "insights-solo-market", null, "Solo Market", "Solo Market AR", 1L)
        );
    }

    @Test
    void categories_and_offer_types_roll_up_parents_and_count_distinct_offers_sorted_desc() {
        Long merchant = insertMerchant("insights-taxonomy-m", "Insights Taxonomy", null);
        Long offerA = freshOffer("taxonomy-offer-a", merchant);
        Long offerB = freshOffer("taxonomy-offer-b", merchant);
        Long offerC = freshOffer("taxonomy-offer-c", merchant);

        tag(offerA, "food_drink.grocery", true);
        tag(offerA, "food_drink.cafe", false);
        tag(offerA, "shopping.general", false);
        tag(offerA, "coupon_code", false);
        tag(offerA, "discount", false);

        tag(offerB, "food_drink.grocery", true);
        tag(offerB, "discount", false);

        tag(offerC, "shopping.fashion", true);
        tag(offerC, "coupon_code", false);

        OfferInsightsAggregate aggregate = repository.aggregate(null, 7).block();
        assertThat(aggregate).isNotNull();
        assertThat(aggregate.categories()).containsExactly(
            new FacetEntry("food_drink", 2L),
            new FacetEntry("food_drink.grocery", 2L),
            new FacetEntry("shopping", 2L),
            new FacetEntry("food_drink.cafe", 1L),
            new FacetEntry("shopping.fashion", 1L),
            new FacetEntry("shopping.general", 1L)
        );
        assertThat(aggregate.offerTypes()).containsExactly(new FacetEntry("coupon_code", 2L), new FacetEntry("discount", 2L));
    }

    @Test
    void country_code_narrows_aggregate_to_offers_with_that_country_code() {
        Long merchant = insertMerchant("insights-country-m", "Insights Country", null);
        Long saOffer = freshOffer("country-sa-offer", merchant);
        setCountry(saOffer, "SA");
        Long aeOffer = freshOffer("country-ae-offer", merchant);
        setCountry(aeOffer, "AE");

        OfferInsightsAggregate global = repository.aggregate(null, 7).block();
        OfferInsightsAggregate sa = repository.aggregate("SA", 7).block();
        OfferInsightsAggregate ae = repository.aggregate("AE", 7).block();
        assertThat(global).isNotNull();
        assertThat(sa).isNotNull();
        assertThat(ae).isNotNull();
        assertThat(global.totalOffers()).isEqualTo(2L);
        assertThat(sa.totalOffers()).isEqualTo(1L);
        assertThat(ae.totalOffers()).isEqualTo(1L);
    }
}

package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.OfferBackfillRepository;
import com.okta.developer.mfg.service.importer.OfferDedupeKeyV2;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
import com.okta.developer.mfg.service.matching.OfferMatchTermService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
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
@TestPropertySource(properties = { "mfg.features.taxonomy.enabled=true", "mfg.features.nearby-business-matching.enabled=true" })
class OfferBackfillServiceIT {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final LocalDateTime AT = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Autowired
    OfferBackfillService backfill;

    @Autowired
    BrandReferenceImportService brandImport;

    @Autowired
    OfferBackfillRepository repository;

    @Autowired
    OfferTaxonomyService taxonomy;

    @Autowired
    OfferMatchTermService matchTerms;

    @Autowired
    OfferLifecycleProperties properties;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_and_seed_brands_before() {
        cleaner.purgeAll().block();
        brandImport.importBundled().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    @Test
    void recomputes_stale_rows_in_batches_of_configured_size_and_is_idempotent() {
        Long merchantId = seedLuluMerchant();
        for (int i = 1; i <= 5; i++) {
            seedOffer(merchantId, "backfill-batch-" + i, "LuLu offer " + i);
        }

        OfferBackfillService.BackfillReport first = backfill.recomputeAll(2).block();

        assertThat(first).isNotNull();
        assertThat(first.offersScanned()).isEqualTo(5);
        assertThat(first.dedupeUpdated()).isEqualTo(5);
        assertThat(first.taxonomyUpdated()).isEqualTo(5);
        assertThat(first.matchTermsUpdated()).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM offer WHERE dedupe_key_v2 IS NOT NULL")).isEqualTo(5L);
        assertThat(count("SELECT COUNT(*) FROM offer WHERE taxonomy_version = 1")).isEqualTo(5L);
        assertThat(count("SELECT COUNT(*) FROM offer_brand")).isEqualTo(5L);
        assertThat(count("SELECT COUNT(*) FROM offer_match_term")).isGreaterThanOrEqualTo(5L);

        OfferBackfillService.BackfillReport second = backfill.recomputeAll(2).block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(second.dedupeUpdated()).isZero();
        assertThat(second.taxonomyUpdated()).isZero();
        assertThat(second.matchTermsUpdated()).isZero();
    }

    @Test
    void recomputes_only_stale_taxonomy_versions_and_sets_backfill_derived_by() {
        Long merchantId = seedLuluMerchant();
        Long staleId = seedOffer(merchantId, "backfill-tax-stale", "LuLu stale taxonomy offer");
        Long currentId = seedOffer(merchantId, "backfill-tax-current", "LuLu current taxonomy offer");
        setTaxonomyVersion(staleId, 0);
        setDedupeKey(staleId, "import-key");
        setTaxonomyVersion(currentId, 1);

        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isEqualTo(2);
        assertThat(report.dedupeUpdated()).isEqualTo(1);
        assertThat(report.taxonomyUpdated()).isEqualTo(1);
        assertThat(report.matchTermsUpdated()).isEqualTo(2);

        assertThat(taxonomyVersion(staleId)).isEqualTo(1);
        assertThat(backfillTermCount(staleId)).isGreaterThan(0L);
        assertThat(taxonomyVersion(currentId)).isEqualTo(1);
        assertThat(termCount(currentId)).isZero();
        assertThat(dedupeKey(staleId)).isEqualTo("import-key");
        assertThat(dedupeKey(currentId)).isNotBlank();

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
    }

    @Test
    void converges_for_unbranded_offers_by_refreshing_match_terms_once() {
        Long unbrandedMerchantId = Fixtures.insertMerchant(db, "zzz-market", "Zzz Market", null, "DINING", null, null, null, null);
        Long offerId = seedOffer(unbrandedMerchantId, "backfill-unbranded", "Fresh bread discount");

        OfferBackfillService.BackfillReport first = backfill.recomputeAll().block();

        assertThat(first).isNotNull();
        assertThat(first.offersScanned()).isEqualTo(1);
        assertThat(first.dedupeUpdated()).isEqualTo(1);
        assertThat(first.taxonomyUpdated()).isEqualTo(1);
        assertThat(first.matchTermsUpdated()).isEqualTo(1);
        assertThat(taxonomyVersion(offerId)).isEqualTo(1);
        assertThat(countForOffer("SELECT COUNT(*) FROM offer_brand WHERE offer_id = :id", offerId)).isZero();
        assertThat(countForOffer("SELECT COUNT(*) FROM offer_match_term WHERE offer_id = :id", offerId)).isGreaterThan(0L);

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(second.matchTermsUpdated()).isZero();
    }

    @Test
    void taxonomy_off_and_matching_off_leave_null_version_and_missing_terms_unselected() {
        OfferBackfillService flagsOff = new OfferBackfillService(
            repository,
            taxonomy,
            matchTerms,
            new MfgFeatureProperties(null, null, null),
            properties
        );
        Long merchantId = seedLuluMerchant();
        Long fillableId = seedOffer(merchantId, "backfill-flags-off-null-key", "LuLu offer without key");
        Long existingKeyId = seedOffer(merchantId, "backfill-flags-off-existing-key", "LuLu offer with key");
        setDedupeKey(existingKeyId, "existing-key");

        OfferBackfillService.BackfillReport first = flagsOff.recomputeAll().block();

        assertThat(first).isNotNull();
        assertThat(first.offersScanned()).isEqualTo(1);
        assertThat(first.dedupeUpdated()).isEqualTo(1);
        assertThat(first.taxonomyUpdated()).isZero();
        assertThat(first.matchTermsUpdated()).isZero();
        assertThat(dedupeKey(fillableId)).isNotBlank();
        assertThat(taxonomyVersion(fillableId)).isNull();
        assertThat(termCount(fillableId)).isZero();
        assertThat(countForOffer("SELECT COUNT(*) FROM offer_match_term WHERE offer_id = :id", fillableId)).isZero();
        assertThat(matchDerivedVersion(fillableId)).isNull();
        assertThat(dedupeKey(existingKeyId)).isEqualTo("existing-key");
        assertThat(taxonomyVersion(existingKeyId)).isNull();

        OfferBackfillService.BackfillReport second = flagsOff.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(taxonomyVersion(fillableId)).isNull();
        assertThat(taxonomyVersion(existingKeyId)).isNull();
    }

    @Test
    void recomputes_dedupe_key_v2_distinguishing_titles_windows_and_promos_from_stored_rules_and_windows() {
        Long merchantId = seedLuluMerchant();
        LocalDateTime from = LocalDateTime.of(2027, 1, 1, 0, 0);
        LocalDateTime to = LocalDateTime.of(2027, 2, 1, 0, 0);
        Long baseId = seedOfferWithVariation(merchantId, "backfill-v2-base", "LuLu Base Deal", from, to, "SAVE10", "visa");
        Long titleId = seedOfferWithVariation(merchantId, "backfill-v2-title", "LuLu Other Deal", from, to, "SAVE10", "visa");
        Long windowId = seedOfferWithVariation(
            merchantId,
            "backfill-v2-window",
            "LuLu Base Deal",
            from,
            LocalDateTime.of(2027, 3, 1, 0, 0),
            "SAVE10",
            "visa"
        );
        Long promoId = seedOfferWithVariation(merchantId, "backfill-v2-promo", "LuLu Base Deal", from, to, "SAVE20", "visa");
        Long ruleId = seedOfferWithVariation(merchantId, "backfill-v2-rule", "LuLu Base Deal", from, to, "SAVE10", "mastercard");

        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isEqualTo(5);
        assertThat(report.dedupeUpdated()).isEqualTo(5);
        String baseKey = dedupeKey(baseId);
        assertThat(baseKey).isNotBlank();
        assertThat(dedupeKey(titleId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(windowId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(promoId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(ruleId)).isNotBlank().isNotEqualTo(baseKey);

        String expectedBase = OfferDedupeKeyV2.fallbackKey("SEED", "backfill-v2-base");
        assertThat(baseKey).isEqualTo(expectedBase);
        assertThat(dedupeKey(titleId)).isEqualTo(OfferDedupeKeyV2.fallbackKey("SEED", "backfill-v2-title"));
        assertThat(dedupeKey(windowId)).isEqualTo(OfferDedupeKeyV2.fallbackKey("SEED", "backfill-v2-window"));
        assertThat(dedupeKey(promoId)).isEqualTo(OfferDedupeKeyV2.fallbackKey("SEED", "backfill-v2-promo"));
        assertThat(dedupeKey(ruleId)).isEqualTo(OfferDedupeKeyV2.fallbackKey("SEED", "backfill-v2-rule"));

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(dedupeKey(baseId)).isEqualTo(baseKey);
    }

    @Test
    void conditional_dedupe_update_never_overwrites_a_key_set_concurrently() {
        Long merchantId = seedLuluMerchant();
        Long nullKeyId = seedOffer(merchantId, "backfill-cond-null", "LuLu conditional null");
        Long existingKeyId = seedOffer(merchantId, "backfill-cond-existing", "LuLu conditional existing");
        setDedupeKey(existingKeyId, "import-key");

        assertThat(repository.updateDedupeKeyV2(nullKeyId, "backfill-key").block()).isEqualTo(1L);
        assertThat(dedupeKey(nullKeyId)).isEqualTo("backfill-key");

        assertThat(repository.updateDedupeKeyV2(nullKeyId, "stale-backfill-key").block()).isZero();
        assertThat(dedupeKey(nullKeyId)).isEqualTo("backfill-key");

        assertThat(repository.updateDedupeKeyV2(existingKeyId, "overwrite-attempt").block()).isZero();
        assertThat(dedupeKey(existingKeyId)).isEqualTo("import-key");
    }

    @Test
    void converges_for_offer_without_match_terms_by_recording_derivation_version() {
        Long unbrandedMerchantId = Fixtures.insertMerchant(db, "zzz-market", "Zzz Market", null, "DINING", null, null, null, null);
        Long offerId = seedOffer(unbrandedMerchantId, "backfill-no-terms", "to be");
        db.sql(
            "UPDATE offer SET title_en = 'to be', summary_en = 'of it', title_ar = NULL, summary_ar = NULL, promo_code = NULL WHERE id = :id"
        )
            .bind("id", offerId)
            .then()
            .block();

        OfferBackfillService.BackfillReport first = backfill.recomputeAll().block();

        assertThat(first).isNotNull();
        assertThat(first.offersScanned()).isEqualTo(1);
        assertThat(first.matchTermsUpdated()).isEqualTo(1);
        assertThat(countForOffer("SELECT COUNT(*) FROM offer_match_term WHERE offer_id = :id", offerId)).isZero();
        assertThat(matchDerivedVersion(offerId)).isEqualTo(OfferMatchTermService.DERIVATION_VERSION);

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(second.matchTermsUpdated()).isZero();
    }

    private Long seedLuluMerchant() {
        return Fixtures.insertMerchant(db, "lulu", "LuLu", null, "DINING", null, null, null, null);
    }

    private Long seedOffer(Long merchantId, String offerKey, String titleEn) {
        Long offerId = Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            titleEn,
            null,
            "Summary",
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
        Fixtures.insertWindow(db, offerId, AT, AT.plusDays(30), null, null, null, null);
        return offerId;
    }

    private Long seedOfferWithVariation(
        Long merchantId,
        String offerKey,
        String titleEn,
        LocalDateTime validFrom,
        LocalDateTime validTo,
        String promoCode,
        String cardIssuer
    ) {
        Long offerId = Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            titleEn,
            null,
            "Summary",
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
        Fixtures.insertWindow(db, offerId, validFrom, validTo, null, null, null, null);
        Fixtures.insertRule(db, offerId, EligibilityKind.CARD, null, cardIssuer, null, null, null, null, null);
        db.sql("UPDATE offer SET promo_code = :promo, taxonomy_version = 0, dedupe_key_v2 = NULL WHERE id = :id")
            .bind("promo", promoCode)
            .bind("id", offerId)
            .fetch()
            .rowsUpdated()
            .block();
        return offerId;
    }

    private void setTaxonomyVersion(Long offerId, int version) {
        db.sql("UPDATE offer SET taxonomy_version = :version WHERE id = :id")
            .bind("version", version)
            .bind("id", offerId)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private void setDedupeKey(Long offerId, String dedupeKeyV2) {
        db.sql("UPDATE offer SET dedupe_key_v2 = :dedupeKey WHERE id = :id")
            .bind("dedupeKey", dedupeKeyV2)
            .bind("id", offerId)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private long countForOffer(String sql, Long offerId) {
        return db
            .sql(sql)
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private long count(String sql) {
        return db
            .sql(sql)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Integer taxonomyVersion(Long offerId) {
        Integer value = db
            .sql("SELECT COALESCE(taxonomy_version, -1) FROM offer WHERE id = :id")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Integer.class))
            .one()
            .block();
        return value == null || value == -1 ? null : value;
    }

    private Integer matchDerivedVersion(Long offerId) {
        Integer value = db
            .sql("SELECT COALESCE(match_derived_version, -1) FROM offer WHERE id = :id")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Integer.class))
            .one()
            .block();
        return value == null || value == -1 ? null : value;
    }

    private String dedupeKey(Long offerId) {
        return db
            .sql("SELECT dedupe_key_v2 FROM offer WHERE id = :id")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
    }

    private long termCount(Long offerId) {
        return db
            .sql("SELECT COUNT(*) FROM offer_taxonomy_term WHERE offer_id = :id")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private long backfillTermCount(Long offerId) {
        return db
            .sql("SELECT COUNT(*) FROM offer_taxonomy_term WHERE offer_id = :id AND derived_by = 'BACKFILL'")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }
}

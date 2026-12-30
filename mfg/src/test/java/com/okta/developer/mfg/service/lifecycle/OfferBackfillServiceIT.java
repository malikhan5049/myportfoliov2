package com.okta.developer.mfg.service.lifecycle;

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
import com.okta.developer.mfg.service.importer.OfferDedupeKeyV2;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
import java.time.Instant;
import java.time.LocalDate;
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
        setTaxonomyVersion(currentId, 1);

        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isEqualTo(2);
        assertThat(report.dedupeUpdated()).isEqualTo(2);
        assertThat(report.taxonomyUpdated()).isEqualTo(1);
        assertThat(report.matchTermsUpdated()).isEqualTo(2);

        assertThat(taxonomyVersion(staleId)).isEqualTo(1);
        assertThat(backfillTermCount(staleId)).isGreaterThan(0L);
        assertThat(taxonomyVersion(currentId)).isEqualTo(1);
        assertThat(termCount(currentId)).isZero();
        assertThat(dedupeKey(staleId)).isNotBlank();
        assertThat(dedupeKey(currentId)).isNotBlank();

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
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
        assertThat(baseKey).isNotBlank().isNotEqualTo("stale");
        assertThat(dedupeKey(titleId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(windowId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(promoId)).isNotBlank().isNotEqualTo(baseKey);
        assertThat(dedupeKey(ruleId)).isNotBlank().isNotEqualTo(baseKey);

        String expectedBase = OfferDedupeKeyV2.compute(
            new OfferDedupeKeyV2.Inputs(
                "lulu",
                "LuLu",
                null,
                OfferChannel.IN_STORE,
                "GLOBAL",
                null,
                null,
                "LuLu Base Deal",
                null,
                null,
                null,
                "SAVE10",
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 31),
                null,
                null,
                null,
                EligibilityKind.CARD,
                "visa",
                null,
                null,
                null
            )
        );
        assertThat(baseKey).isEqualTo(expectedBase);

        OfferBackfillService.BackfillReport second = backfill.recomputeAll().block();

        assertThat(second).isNotNull();
        assertThat(second.offersScanned()).isZero();
        assertThat(dedupeKey(baseId)).isEqualTo(baseKey);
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
        db.sql("UPDATE offer SET promo_code = :promo, taxonomy_version = 0, dedupe_key_v2 = 'stale' WHERE id = :id")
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

    private long count(String sql) {
        return db
            .sql(sql)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Integer taxonomyVersion(Long offerId) {
        return db
            .sql("SELECT taxonomy_version FROM offer WHERE id = :id")
            .bind("id", offerId)
            .map((row, metadata) -> row.get(0, Integer.class))
            .one()
            .block();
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

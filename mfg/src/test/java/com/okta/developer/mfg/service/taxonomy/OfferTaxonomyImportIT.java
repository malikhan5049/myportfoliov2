package com.okta.developer.mfg.service.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;

@IntegrationTest
@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")
class OfferTaxonomyImportIT {

    private static final String MERCHANT_SLUG = "taxonomy-import-merchant";

    @Autowired
    OfferImportService offers;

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

    private record TermRow(
        String termCode,
        String dimension,
        BigDecimal confidence,
        String derivedBy,
        Integer taxonomyVersion,
        boolean primary
    ) {}

    private List<TermRow> terms(String offerKey) {
        return db
            .sql(
                "SELECT ot.term_code, t.dimension, ot.confidence, COALESCE(ot.derived_by, ''), " +
                    "COALESCE(CAST(ot.taxonomy_version AS varchar), ''), ot.is_primary " +
                    "FROM offer_taxonomy_term ot JOIN offer o ON o.id = ot.offer_id " +
                    "JOIN taxonomy_term t ON t.code = ot.term_code " +
                    "WHERE o.offer_key = :key ORDER BY ot.term_code"
            )
            .bind("key", offerKey)
            .map((row, md) -> {
                Object confidence = row.get("confidence");
                String versionText = row.get(4, String.class);
                return new TermRow(
                    row.get("term_code", String.class),
                    row.get("dimension", String.class),
                    confidence == null ? null : new BigDecimal(confidence.toString()),
                    row.get(3, String.class),
                    versionText == null || versionText.isEmpty() ? null : Integer.valueOf(versionText),
                    Boolean.TRUE.equals(row.get("is_primary", Boolean.class))
                );
            })
            .all()
            .collectList()
            .block();
    }

    private String taxonomyVersion(String offerKey) {
        return db
            .sql("SELECT COALESCE(CAST(taxonomy_version AS varchar), '') FROM offer WHERE offer_key = :key")
            .bind("key", offerKey)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    @Test
    void import_writes_taxonomy_rows_and_version_one() {
        OfferDraft draft = cardPromoDraft("taxonomy-import-card-promo");

        ImportReport report = offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, draft)))).block();

        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();

        List<TermRow> rows = terms("taxonomy-import-card-promo");
        assertThat(rows)
            .extracting(TermRow::termCode)
            .containsExactlyInAnyOrder("food_drink.grocery", "card_offer", "coupon_code", "discount");
        assertThat(rows)
            .filteredOn(TermRow::primary)
            .singleElement()
            .satisfies(row -> {
                assertThat(row.termCode()).isEqualTo("food_drink.grocery");
                assertThat(row.dimension()).isEqualTo("DOMAIN");
                assertThat(row.confidence()).isGreaterThanOrEqualTo(new BigDecimal("0.800"));
            });
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.derivedBy()).isEqualTo("RULES");
            assertThat(row.taxonomyVersion()).isEqualTo(1);
            assertThat(row.confidence()).isNotNull();
        });
        assertThat(taxonomyVersion("taxonomy-import-card-promo")).isEqualTo("1");
    }

    @Test
    void reimport_replaces_prior_taxonomy_rows_without_duplicates() {
        OfferDraft first = cardPromoDraft("taxonomy-reimport");
        offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, first)))).block();
        assertThat(terms("taxonomy-reimport"))
            .extracting(TermRow::termCode)
            .contains("food_drink.grocery", "card_offer", "coupon_code", "discount");

        OfferDraft changed = draft(
            "taxonomy-reimport",
            "Free delivery on restaurant orders",
            OfferCategory.DINING,
            EligibilityKind.NONE,
            null,
            OfferBenefitType.FREE_DELIVERY
        );
        ImportReport second = offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, changed)))).block();

        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(1);

        List<TermRow> rows = terms("taxonomy-reimport");
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(TermRow::termCode).containsExactlyInAnyOrder("food_drink.dining", "free_delivery");
        assertThat(rows).filteredOn(TermRow::primary).singleElement().extracting(TermRow::termCode).isEqualTo("food_drink.dining");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.derivedBy()).isEqualTo("RULES");
            assertThat(row.taxonomyVersion()).isEqualTo(1);
        });
        assertThat(taxonomyVersion("taxonomy-reimport")).isEqualTo("1");
    }

    private static OfferDraft cardPromoDraft(String offerKey) {
        return draft(offerKey, "Save 25% on groceries", OfferCategory.GROCERY, EligibilityKind.CARD, "SAVE10", OfferBenefitType.PERCENT);
    }

    private static OfferDraft draft(
        String offerKey,
        String titleEn,
        OfferCategory category,
        EligibilityKind kind,
        String promoCode,
        OfferBenefitType benefitType
    ) {
        return new OfferDraft(
            offerKey,
            SourceTier.SEED,
            DatasetTier.BACKGROUND,
            URI.create("https://example.test/offers/" + offerKey),
            LocalDate.of(2026, 12, 13),
            MERCHANT_SLUG,
            "Taxonomy Import Merchant",
            null,
            category,
            OfferChannel.IN_STORE,
            titleEn,
            null,
            null,
            null,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            kind,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            "Taxonomy eligibility",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            OfferConfidence.MEDIUM,
            null,
            "SAR",
            "SA",
            "GLOBAL",
            promoCode,
            benefitType,
            null
        );
    }
}

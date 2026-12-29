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
import com.okta.developer.mfg.repository.TaxonomyAssignment;
import com.okta.developer.mfg.repository.TaxonomyRepository;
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

@IntegrationTest
class OfferTaxonomyImportFlagOffIT {

    private static final String MERCHANT_SLUG = "taxonomy-flag-off-merchant";
    private static final String OFFER_KEY = "taxonomy-flag-off-offer";

    @Autowired
    OfferImportService offers;

    @Autowired
    TaxonomyRepository taxonomy;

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

    private long taxonomyRowCount() {
        return db
            .sql("SELECT count(*) FROM offer_taxonomy_term ot JOIN offer o ON o.id = ot.offer_id WHERE o.offer_key = :key")
            .bind("key", OFFER_KEY)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private String taxonomyVersion() {
        return db
            .sql("SELECT COALESCE(CAST(taxonomy_version AS varchar), '') FROM offer WHERE offer_key = :key")
            .bind("key", OFFER_KEY)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    private Long offerId() {
        return db
            .sql("SELECT id FROM offer WHERE offer_key = :key")
            .bind("key", OFFER_KEY)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    @Test
    void import_writes_no_taxonomy_rows_and_version_stays_null() {
        ImportReport report = offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, cardPromoDraft())))).block();

        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(taxonomyRowCount()).isZero();
        assertThat(taxonomyVersion()).isEmpty();
    }

    @Test
    void reimport_with_flag_off_clears_prior_taxonomy_rows() {
        offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, cardPromoDraft())))).block();
        Long offerId = offerId();
        taxonomy
            .replaceOfferTerms(offerId, List.of(new TaxonomyAssignment("food_drink.grocery", new BigDecimal("0.950"), "RULES", 1, true)), 1)
            .block();
        assertThat(taxonomyRowCount()).isEqualTo(1);
        assertThat(taxonomyVersion()).isEqualTo("1");

        offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, cardPromoDraft())))).block();

        assertThat(taxonomyRowCount()).isZero();
        assertThat(taxonomyVersion()).isEmpty();
    }

    private static OfferDraft cardPromoDraft() {
        return new OfferDraft(
            OFFER_KEY,
            SourceTier.SEED,
            DatasetTier.BACKGROUND,
            URI.create("https://example.test/offers/" + OFFER_KEY),
            LocalDate.of(2026, 12, 13),
            MERCHANT_SLUG,
            "Taxonomy Flag Off Merchant",
            null,
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            "Save 25% on groceries",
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
            EligibilityKind.CARD,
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
            "SAVE10",
            OfferBenefitType.PERCENT,
            null
        );
    }
}

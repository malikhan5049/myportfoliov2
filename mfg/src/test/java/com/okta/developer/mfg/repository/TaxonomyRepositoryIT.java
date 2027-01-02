package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class TaxonomyRepositoryIT {

    private static final String OFFER_KEY = "taxonomy-repo-offer";
    private static final String MERCHANT_SLUG = "taxonomy-repo-merchant";
    private static final BigDecimal HIGH = new BigDecimal("0.950");
    private static final BigDecimal MEDIUM = new BigDecimal("0.600");

    @Autowired
    TaxonomyRepository taxonomy;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    private Long offerId;

    @BeforeEach
    void setUp() {
        cleaner.purgeAll().block();
        Long merchantId = Fixtures.insertMerchant(db, MERCHANT_SLUG, "Taxonomy Repo Merchant", null, "DINING", null, null, null, null);
        offerId = Fixtures.insertOffer(
            db,
            OFFER_KEY,
            DatasetTier.BACKGROUND,
            OfferStatus.ACTIVE,
            "Groceries coupon",
            null,
            null,
            null,
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            OfferCondition.SERVICE,
            null,
            null,
            "SAR",
            "https://example.test/offers/" + OFFER_KEY,
            LocalDateTime.of(2026, 12, 13, 0, 0),
            "MEDIUM",
            null,
            null,
            null,
            merchantId,
            null
        );
    }

    @AfterEach
    void tearDown() {
        cleaner.purgeAll().block();
    }

    private static TaxonomyAssignment assignment(String code, BigDecimal confidence, boolean primary) {
        return new TaxonomyAssignment(code, confidence, "RULES", 1, primary);
    }

    private long countTerms(long id) {
        return db
            .sql("SELECT count(*) FROM offer_taxonomy_term WHERE offer_id = :id")
            .bind("id", id)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private List<String> termCodes(long id) {
        return db
            .sql("SELECT term_code FROM offer_taxonomy_term WHERE offer_id = :id ORDER BY term_code")
            .bind("id", id)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    private List<String> derivedBy(long id) {
        return db
            .sql("SELECT COALESCE(derived_by, '') FROM offer_taxonomy_term WHERE offer_id = :id")
            .bind("id", id)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    private Integer intValue(String sql) {
        String text = db
            .sql(sql)
            .bind("id", offerId)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
        return text == null || text.isEmpty() ? null : Integer.valueOf(text);
    }

    private Integer offerTaxonomyVersion() {
        return intValue("SELECT COALESCE(CAST(taxonomy_version AS varchar), '') FROM offer WHERE id = :id");
    }

    private Integer rowTaxonomyVersion(String termCode) {
        String text = db
            .sql(
                "SELECT COALESCE(CAST(taxonomy_version AS varchar), '') FROM offer_taxonomy_term WHERE offer_id = :id AND term_code = :term"
            )
            .bind("id", offerId)
            .bind("term", termCode)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
        return text == null || text.isEmpty() ? null : Integer.valueOf(text);
    }

    @Test
    void replaceOfferTerms_replaces_rows_and_sets_offer_taxonomy_version() {
        taxonomy
            .replaceOfferTerms(offerId, List.of(assignment("food_drink.grocery", HIGH, true), assignment("coupon_code", HIGH, false)), 1)
            .block();

        assertThat(countTerms(offerId)).isEqualTo(2);
        assertThat(termCodes(offerId)).containsExactly("coupon_code", "food_drink.grocery");
        assertThat(derivedBy(offerId)).containsOnly("RULES");
        assertThat(offerTaxonomyVersion()).isEqualTo(1);
        assertThat(rowTaxonomyVersion("coupon_code")).isEqualTo(1);

        taxonomy.replaceOfferTerms(offerId, List.of(new TaxonomyAssignment("shopping", MEDIUM, "BACKFILL", 2, true)), 2).block();

        assertThat(countTerms(offerId)).isEqualTo(1);
        assertThat(termCodes(offerId)).containsExactly("shopping");
        assertThat(derivedBy(offerId)).containsExactly("BACKFILL");
        assertThat(offerTaxonomyVersion()).isEqualTo(2);
        assertThat(rowTaxonomyVersion("shopping")).isEqualTo(2);
    }

    @Test
    void replaceOfferTerms_stamps_rows_with_the_passed_taxonomy_version() {
        // Assignments carry taxonomyVersion 1; the method parameter (7) must win on both the rows and the offer header.
        taxonomy
            .replaceOfferTerms(
                offerId,
                List.of(
                    new TaxonomyAssignment("food_drink.grocery", HIGH, "RULES", 1, true),
                    new TaxonomyAssignment("coupon_code", HIGH, "RULES", 1, false)
                ),
                7
            )
            .block();

        assertThat(offerTaxonomyVersion()).isEqualTo(7);
        assertThat(rowTaxonomyVersion("food_drink.grocery")).isEqualTo(7);
        assertThat(rowTaxonomyVersion("coupon_code")).isEqualTo(7);
        List<Integer> rowVersions = db
            .sql("SELECT COALESCE(CAST(taxonomy_version AS varchar), '') FROM offer_taxonomy_term WHERE offer_id = :id ORDER BY term_code")
            .bind("id", offerId)
            .map((row, md) -> Integer.valueOf(row.get(0, String.class)))
            .all()
            .collectList()
            .block();
        assertThat(rowVersions).containsExactly(7, 7);
    }

    @Test
    void findOfferTaxonomy_builds_root_to_leaf_paths_and_primary_first_terms() {
        taxonomy
            .replaceOfferTerms(
                offerId,
                List.of(
                    assignment("food_drink.grocery", HIGH, true),
                    assignment("shopping", MEDIUM, false),
                    assignment("coupon_code", HIGH, false),
                    assignment("discount", HIGH, false)
                ),
                1
            )
            .block();

        OfferTaxonomyView view = taxonomy.findOfferTaxonomy(offerId).block();

        assertThat(view).isNotNull();
        assertThat(view.categoryPaths()).containsExactly(List.of("food_drink", "food_drink.grocery"), List.of("shopping"));
        assertThat(view.categoryTerms())
            .extracting(OfferCategoryTerm::code, OfferCategoryTerm::isPrimary)
            .containsExactly(tuple("food_drink.grocery", true), tuple("shopping", false));
        assertThat(view.categoryTerms().get(0).dimension()).isEqualTo("DOMAIN");
        assertThat(view.categoryTerms().get(0).confidence()).isEqualByComparingTo(HIGH);
        assertThat(view.offerTypes()).containsExactly("coupon_code", "discount");

        // Primary ordering wins over code ordering: shopping sorts after food_drink.grocery alphabetically.
        taxonomy
            .replaceOfferTerms(offerId, List.of(assignment("shopping", MEDIUM, true), assignment("food_drink.grocery", HIGH, false)), 1)
            .block();

        OfferTaxonomyView primaryShopping = taxonomy.findOfferTaxonomy(offerId).block();
        assertThat(primaryShopping.categoryTerms()).extracting(OfferCategoryTerm::code).containsExactly("shopping", "food_drink.grocery");
        assertThat(primaryShopping.categoryPaths()).containsExactly(List.of("shopping"), List.of("food_drink", "food_drink.grocery"));
    }

    @Test
    void findOfferTaxonomy_returns_empty_view_when_no_rows() {
        OfferTaxonomyView view = taxonomy.findOfferTaxonomy(offerId).block();
        assertThat(view).isEqualTo(OfferTaxonomyView.empty());
        assertThat(view.categoryPaths()).isEmpty();
        assertThat(view.categoryTerms()).isEmpty();
        assertThat(view.offerTypes()).isEmpty();

        assertThat(taxonomy.findOfferTaxonomy(999_999L).block()).isEqualTo(OfferTaxonomyView.empty());

        Map<Long, OfferTaxonomyView> views = taxonomy.findOfferTaxonomy(List.of(offerId, 999_999L)).block();
        assertThat(views).containsEntry(offerId, OfferTaxonomyView.empty()).containsEntry(999_999L, OfferTaxonomyView.empty());
    }

    @Test
    void clearOfferTerms_removes_rows_and_nulls_version() {
        taxonomy.replaceOfferTerms(offerId, List.of(assignment("food_drink.grocery", HIGH, true)), 1).block();
        assertThat(countTerms(offerId)).isEqualTo(1);
        assertThat(offerTaxonomyVersion()).isEqualTo(1);

        taxonomy.clearOfferTerms(offerId).block();

        assertThat(countTerms(offerId)).isZero();
        assertThat(offerTaxonomyVersion()).isNull();
    }

    @Test
    void reads_seeded_terms_in_catalogue_order_and_checks_active_codes() {
        List<TaxonomyTerm> active = taxonomy.findActiveTerms().collectList().block();

        assertThat(active).hasSize(68);
        assertThat(active).allMatch(TaxonomyTerm::active);
        assertThat(active).isSortedAccordingTo(
            Comparator.comparing(TaxonomyTerm::dimension).thenComparingInt(TaxonomyTerm::sortOrder).thenComparing(TaxonomyTerm::code)
        );

        TaxonomyTerm grocery = taxonomy.findByCode("food_drink.grocery").block();
        assertThat(grocery).isNotNull();
        assertThat(grocery.dimension()).isEqualTo("DOMAIN");
        assertThat(grocery.parentCode()).isEqualTo("food_drink");
        assertThat(grocery.labelEn()).isEqualTo("Groceries");
        assertThat(grocery.labelAr()).isNotBlank();
        assertThat(grocery.sortOrder()).isEqualTo(40);
        assertThat(grocery.active()).isTrue();

        TaxonomyTerm offerType = taxonomy.findByCode("other_offer").block();
        assertThat(offerType).isNotNull();
        assertThat(offerType.dimension()).isEqualTo("OFFER_TYPE");
        assertThat(offerType.parentCode()).isNull();

        assertThat(taxonomy.findByCode("does_not_exist").map(TaxonomyTerm::code).defaultIfEmpty("absent").block()).isEqualTo("absent");

        assertThat(taxonomy.existsActiveCode("food_drink.grocery", "DOMAIN").block()).isTrue();
        assertThat(taxonomy.existsActiveCode("food_drink.grocery", "OFFER_TYPE").block()).isFalse();
        assertThat(taxonomy.existsActiveCode("does_not_exist", "DOMAIN").block()).isFalse();
    }
}

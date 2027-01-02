package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.OfferMatchProfile;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferMatchDerivationIT {

    private static final String OFFER_KEY = "derive-lulu-offer";
    private static final String ARABIC_LULU_TITLE = "\u0639\u0631\u0636 \u0644\u0648\u0644\u0648 \u0627\u0644\u0623\u0633\u0628\u0648\u0639\u064A";

    @Autowired
    OfferImportService offers;

    @Autowired
    BrandReferenceImportService brandReference;

    @Autowired
    OfferMatchRepository matchRepository;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void seed_brand_reference() {
        cleaner.purgeAll().block();
        brandReference.importBundled().block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private record BrandRow(String brandKey, String evidence, BigDecimal confidence) {}

    private record TermRow(String termNorm, String termType, int weight, String sourceField) {}

    private record OfferFacts(long offerId, long merchantId) {}

    private OfferFacts facts(String offerKey) {
        return db
            .sql("SELECT o.id, o.merchant_id FROM offer o WHERE o.offer_key = :key ORDER BY o.id LIMIT 1")
            .bind("key", offerKey)
            .map((row, md) -> new OfferFacts(row.get(0, Long.class), row.get(1, Long.class)))
            .one()
            .block();
    }

    private List<BrandRow> brandRows(long offerId) {
        return db
            .sql("SELECT brand_key, evidence, confidence FROM offer_brand WHERE offer_id = :id ORDER BY brand_key")
            .bind("id", offerId)
            .map((row, md) ->
                new BrandRow(
                    row.get("brand_key", String.class),
                    row.get("evidence", String.class),
                    row.get("confidence", BigDecimal.class)
                )
            )
            .all()
            .collectList()
            .block();
    }

    private List<TermRow> termRows(long offerId) {
        return db
            .sql(
                "SELECT term_norm, term_type, weight, source_field FROM offer_match_term " +
                    "WHERE offer_id = :id ORDER BY term_type, term_norm"
            )
            .bind("id", offerId)
            .map((row, md) ->
                new TermRow(
                    row.get("term_norm", String.class),
                    row.get("term_type", String.class),
                    row.get("weight", Integer.class),
                    row.get("source_field", String.class)
                )
            )
            .all()
            .collectList()
            .block();
    }

    private String merchantBrandKey(long merchantId) {
        return db
            .sql("SELECT brand_key FROM merchant WHERE id = :id")
            .bind("id", merchantId)
            .map((row, md) -> row.get("brand_key", String.class))
            .one()
            .block();
    }

    private static Set<String> termNorms(List<TermRow> rows, String termType) {
        return rows
            .stream()
            .filter(row -> termType.equals(row.termType()))
            .map(TermRow::termNorm)
            .collect(Collectors.toSet());
    }

    private ImportReport importDraft(OfferDraft draft) {
        return offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, draft)))).block();
    }

    private static OfferDraft draft(String offerKey, String titleEn, String titleAr, String summaryEn, String promoCode, String website) {
        return new OfferDraft(
            offerKey, SourceTier.SEED, DatasetTier.BACKGROUND,
            URI.create("https://example.test/offers/" + offerKey), LocalDate.of(2026, 12, 13),
            "grocery-deals", "Grocery Deals", null,
            OfferCategory.GROCERY, OfferChannel.IN_STORE,
            titleEn, titleAr, summaryEn, null,
            OfferCondition.SERVICE,
            null, null, null, null, null, null, null, null, null, null,
            website, null, null,
            EligibilityKind.NONE,
            List.of(), List.of(), List.of(), List.of(), null,
            "Derivation eligibility", null,
            null, null, null, null, null, null,
            OfferConfidence.MEDIUM, null,
            "SAR", "SA", "GLOBAL", promoCode, null, null
        );
    }

    @Test
    void import_persists_offer_brand_offer_match_terms_and_merchant_brand_key() {
        ImportReport report = importDraft(draft(OFFER_KEY, "LuLu weekend groceries", ARABIC_LULU_TITLE,
            "Fresh milk and rice discount", "SAVE10", "https://www.lulu.com.sa/offers"));
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        OfferFacts offer = facts(OFFER_KEY);
        assertThat(brandRows(offer.offerId())).singleElement().satisfies(brand -> {
            assertThat(brand.brandKey()).isEqualTo("lulu");
            assertThat(brand.evidence()).isEqualTo("TITLE");
            assertThat(brand.confidence()).isEqualByComparingTo("0.850");
        });
        assertThat(merchantBrandKey(offer.merchantId())).isEqualTo("lulu");
        List<TermRow> terms = termRows(offer.offerId());
        assertThat(terms).anySatisfy(term -> {
            assertThat(term.termNorm()).isEqualTo("lulu");
            assertThat(term.termType()).isEqualTo("BRAND");
            assertThat(term.weight()).isEqualTo(100);
            assertThat(term.sourceField()).isEqualTo("title_en");
        });
        assertThat(termNorms(terms, "PRODUCT")).contains("groceries", "milk", "rice", "لولو", "save10");
        assertThat(termNorms(terms, "PRODUCT")).doesNotContain("weekend", "family", "sale", "discount");
        assertThat(termNorms(terms, "KEYWORD")).contains("weekend", "discount", "عرض");
        assertThat(terms).filteredOn(term -> "KEYWORD".equals(term.termType()))
            .allSatisfy(term -> assertThat(term.weight()).isEqualTo(20));
        OfferMatchProfile profile = matchRepository.findProfile(offer.offerId()).block();
        assertThat(profile.brandKey()).isEqualTo("lulu");
        assertThat(profile.brandCategoryCode()).isEqualTo("food_drink.grocery");
        assertThat(profile.merchantWebsiteHost()).isEqualTo("lulu.com.sa");
        assertThat(profile.terms()).extracting(term -> term.termType() + ":" + term.termNorm())
            .contains("BRAND:lulu", "PRODUCT:groceries", "KEYWORD:weekend");
        Map<Long, OfferMatchProfile> profiles = matchRepository.findProfiles(List.of(offer.offerId(), 999999L)).block();
        assertThat(profiles).containsKeys(offer.offerId(), 999999L);
        assertThat(profiles.get(999999L).brandKey()).isNull();
        assertThat(profiles.get(999999L).merchantWebsiteHost()).isNull();
        assertThat(profiles.get(999999L).terms()).isEmpty();
    }

    @Test
    void reimport_replaces_brand_and_match_term_rows_without_duplicates() {
        importDraft(draft(OFFER_KEY, "LuLu iPhone 15 Pro weekend sale", null, null, null, null));
        OfferFacts offer = facts(OFFER_KEY);
        assertThat(brandRows(offer.offerId())).singleElement().satisfies(brand -> assertThat(brand.brandKey()).isEqualTo("lulu"));
        List<TermRow> first = termRows(offer.offerId());
        assertThat(termNorms(first, "PRODUCT")).contains("iphone", "15", "pro");
        assertThat(termNorms(first, "KEYWORD")).contains("weekend", "sale");
        assertThat(merchantBrandKey(offer.merchantId())).isEqualTo("lulu");

        ImportReport second = importDraft(draft(OFFER_KEY, "Tamimi fresh milk rice offer", null, null, null, null));
        assertThat(second.updated()).isEqualTo(1);
        assertThat(brandRows(offer.offerId())).singleElement().satisfies(brand -> assertThat(brand.brandKey()).isEqualTo("tamimi"));
        List<TermRow> after = termRows(offer.offerId());
        assertThat(termNorms(after, "BRAND")).containsExactly("tamimi");
        assertThat(termNorms(after, "PRODUCT")).contains("tamimi", "fresh", "milk", "rice");
        assertThat(termNorms(after, "PRODUCT")).doesNotContain("iphone", "15", "pro");
        assertThat(termNorms(after, "KEYWORD")).containsExactly("offer");
        assertThat(merchantBrandKey(offer.merchantId())).isEqualTo("tamimi");
        assertThat(after.stream().map(term -> term.termNorm() + "|" + term.termType()).distinct().count())
            .isEqualTo(after.size());
    }

    @Test
    void reimport_without_brand_clears_offer_brand_and_profile_brand_but_keeps_merchant_brand_key() {
        importDraft(draft(OFFER_KEY, "LuLu weekend groceries", null, null, null, null));
        OfferFacts offer = facts(OFFER_KEY);
        assertThat(brandRows(offer.offerId())).singleElement().satisfies(brand -> assertThat(brand.brandKey()).isEqualTo("lulu"));
        assertThat(merchantBrandKey(offer.merchantId())).isEqualTo("lulu");
        assertThat(matchRepository.findProfile(offer.offerId()).block().brandKey()).isEqualTo("lulu");

        ImportReport second = importDraft(draft(OFFER_KEY, "Fresh milk and rice", null, null, null, null));
        assertThat(second.updated()).isEqualTo(1);
        assertThat(brandRows(offer.offerId())).isEmpty();
        assertThat(termNorms(termRows(offer.offerId()), "BRAND")).isEmpty();
        assertThat(termNorms(termRows(offer.offerId()), "PRODUCT")).contains("fresh", "milk", "rice");
        OfferMatchProfile profile = matchRepository.findProfile(offer.offerId()).block();
        assertThat(profile.brandKey()).isNull();
        assertThat(profile.brandCategoryCode()).isNull();
        assertThat(profile.merchantWebsiteHost()).isNull();
        // Brief contract: merchant.brand_key is updated only when a brand is found, so the old value remains.
        assertThat(merchantBrandKey(offer.merchantId())).isEqualTo("lulu");
    }
}

package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.repository.BrandAliasRow;
import com.okta.developer.mfg.repository.OfferBrandRow;
import com.okta.developer.mfg.repository.OfferMatchTermRow;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class OfferMatchTermExtractorTest {

    private static final String ARABIC_LULU = "\u0644\u0648\u0644\u0648";
    private static final String ARABIC_LULU_TITLE = "\u0639\u0631\u0636 \u0644\u0648\u0644\u0648 \u0627\u0644\u0623\u0633\u0628\u0648\u0639\u064A";

    private static final List<BrandAliasRow> ALIASES = List.of(
        new BrandAliasRow("lulu", "lulu", "en", "EXACT", 10),
        new BrandAliasRow("lulu", ARABIC_LULU, "ar", "EXACT", 10),
        new BrandAliasRow("lulu", "lulu hypermarket", "en", "EXACT", 20),
        new BrandAliasRow("tamimi", "tamimi markets", "en", "EXACT", 10),
        new BrandAliasRow("tamimi", "tamimi", "en", "EXACT", 20),
        new BrandAliasRow("tamimi", "\u062A\u0645\u064A\u0645\u064A", "ar", "EXACT", 10)
    );

    private final OfferMatchTermExtractor extractor = new OfferMatchTermExtractor();

    private static MatchDerivationInput input(
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        String promoCode,
        String merchantSlug,
        String merchantNameEn,
        String merchantNameAr,
        String merchantWebsite
    ) {
        return new MatchDerivationInput(
            7L,
            11L,
            null,
            null,
            titleEn,
            titleAr,
            summaryEn,
            summaryAr,
            promoCode,
            null,
            merchantSlug,
            merchantNameEn,
            merchantNameAr,
            merchantWebsite,
            "SA",
            "RIYADH"
        );
    }

    private static List<OfferMatchTermRow> termsOfType(OfferDerivation derivation, String termType) {
        return derivation.terms().stream().filter(term -> termType.equals(term.termType())).toList();
    }

    private static Set<String> normsOfType(OfferDerivation derivation, String termType) {
        return termsOfType(derivation, termType).stream().map(OfferMatchTermRow::termNorm).collect(Collectors.toSet());
    }

    @Test
    void detects_lulu_brand_in_english_and_arabic() {
        OfferDerivation en = extractor.extract(
            input("LuLu weekend groceries", null, null, null, null, "grocery-deals", "Grocery Deals", null, null),
            ALIASES
        );

        assertThat(en.brandKey()).isEqualTo("lulu");
        assertThat(en.brands())
            .singleElement()
            .satisfies(brand -> {
                assertThat(brand).isEqualTo(new OfferBrandRow("lulu", "TITLE", new java.math.BigDecimal("0.85")));
            });
        assertThat(termsOfType(en, "BRAND"))
            .singleElement()
            .satisfies(term -> {
                assertThat(term.termNorm()).isEqualTo("lulu");
                assertThat(term.weight()).isEqualTo(100);
                assertThat(term.sourceField()).isEqualTo("title_en");
            });
        assertThat(normsOfType(en, "KEYWORD")).containsExactly("weekend");

        OfferDerivation ar = extractor.extract(
            input("Weekly groceries", ARABIC_LULU_TITLE, null, null, null, "grocery-deals", "Grocery Deals", null, null),
            ALIASES
        );

        assertThat(ar.brandKey()).isEqualTo("lulu");
        assertThat(ar.brands())
            .singleElement()
            .satisfies(brand -> {
                assertThat(brand.evidence()).isEqualTo("TITLE");
                assertThat(brand.confidence()).isEqualByComparingTo("0.85");
            });
        assertThat(termsOfType(ar, "BRAND")).singleElement().satisfies(term -> {
            assertThat(term.termNorm()).isEqualTo("lulu");
            assertThat(term.weight()).isEqualTo(100);
            assertThat(term.sourceField()).isEqualTo("title_en");
        });
        assertThat(normsOfType(ar, "KEYWORD")).containsExactly("\u0639\u0631\u0636");
    }

    @Test
    void extracts_products_models_and_generic_keywords_by_type() {
        OfferDerivation derivation = extractor.extract(
            input(
                "iPhone 15 Pro 10% off weekend family sale",
                null,
                null,
                null,
                null,
                "grocery-deals",
                "Grocery Deals",
                null,
                null
            ),
            ALIASES
        );

        assertThat(derivation.brandKey()).isNull();
        assertThat(derivation.brands()).isEmpty();
        assertThat(normsOfType(derivation, "BRAND")).isEmpty();
        assertThat(normsOfType(derivation, "PRODUCT")).containsExactlyInAnyOrder("iphone", "15", "pro", "10");
        assertThat(termsOfType(derivation, "PRODUCT")).allSatisfy(term -> {
            assertThat(term.weight()).isEqualTo(80);
            assertThat(term.sourceField()).isEqualTo("title_en");
        });
        assertThat(normsOfType(derivation, "KEYWORD")).containsExactlyInAnyOrder("weekend", "family", "sale");
        assertThat(termsOfType(derivation, "KEYWORD")).allSatisfy(term -> {
            assertThat(term.weight()).isEqualTo(20);
            assertThat(term.sourceField()).isEqualTo("title_en");
        });
        assertThat(normsOfType(derivation, "PRODUCT")).doesNotContain("weekend", "family", "sale", "off");
    }

    @Test
    void merchant_name_and_website_host_feed_brand_and_terms() {
        OfferDerivation merchant = extractor.extract(
            input(
                "Weekly groceries",
                null,
                null,
                null,
                null,
                "tamimi-ksa",
                "Tamimi",
                null,
                "https://www.tamimi.com.sa/offers?utm_source=x"
            ),
            ALIASES
        );

        assertThat(merchant.brandKey()).isEqualTo("tamimi");
        assertThat(merchant.brands())
            .singleElement()
            .satisfies(brand -> {
                assertThat(brand.evidence()).isEqualTo("MERCHANT");
                assertThat(brand.confidence()).isEqualByComparingTo("0.90");
            });
        assertThat(termsOfType(merchant, "BRAND")).singleElement().satisfies(term -> {
            assertThat(term.termNorm()).isEqualTo("tamimi");
            assertThat(term.weight()).isEqualTo(100);
            assertThat(term.sourceField()).isEqualTo("merchant_name");
        });
        assertThat(normsOfType(merchant, "PRODUCT")).contains("groceries");

        OfferDerivation genericOnly = extractor.extract(
            input("Weekend sale", null, null, null, null, "unknown-merchant", "Unknown Merchant", null, null),
            ALIASES
        );

        assertThat(genericOnly.brandKey()).isNull();
        assertThat(genericOnly.brands()).isEmpty();
        assertThat(genericOnly.terms()).isNotEmpty();
        assertThat(genericOnly.terms()).allSatisfy(term -> assertThat(term.termType()).isEqualTo("KEYWORD"));
        assertThat(normsOfType(genericOnly, "KEYWORD")).containsExactlyInAnyOrder("weekend", "sale");
        assertThat(normsOfType(genericOnly, "PRODUCT")).isEmpty();
    }

    @Test
    void merchant_exact_match_wins_over_title_token_and_priority_breaks_ties() {
        OfferDerivation merchantBeatsTitle = extractor.extract(
            input("LuLu groceries", null, null, null, null, "tamimi", "Tamimi", null, null),
            ALIASES
        );
        assertThat(merchantBeatsTitle.brandKey()).isEqualTo("tamimi");
        assertThat(merchantBeatsTitle.brands()).singleElement().satisfies(brand ->
            assertThat(brand.evidence()).isEqualTo("MERCHANT")
        );

        List<BrandAliasRow> tieAliases = List.of(
            new BrandAliasRow("zeta", "shared", "en", "EXACT", 20),
            new BrandAliasRow("alpha", "shared", "en", "EXACT", 20),
            new BrandAliasRow("beta", "shared", "en", "EXACT", 20)
        );
        OfferDerivation tie = extractor.extract(
            input("shared deal", null, null, null, null, "other", "Other", null, null),
            tieAliases
        );
        assertThat(tie.brandKey()).isEqualTo("alpha");

        List<BrandAliasRow> priorityAliases = List.of(
            new BrandAliasRow("zeta", "shared", "en", "EXACT", 30),
            new BrandAliasRow("beta", "shared", "en", "EXACT", 10)
        );
        OfferDerivation priority = extractor.extract(
            input("shared deal", null, null, null, null, "other", "Other", null, null),
            priorityAliases
        );
        assertThat(priority.brandKey()).isEqualTo("beta");
    }

    @Test
    void extracts_promo_digits_and_arabic_generic_keywords_without_products() {
        OfferDerivation derivation = extractor.extract(
            input(
                null,
                "\u062E\u0635\u0645 \u0639\u0644\u0649 \u0627\u0644\u0639\u0631\u0648\u0636",
                "Fresh milk summary",
                null,
                "SAVE20",
                "grocery-deals",
                "Grocery Deals",
                null,
                null
            ),
            ALIASES
        );

        assertThat(normsOfType(derivation, "PRODUCT")).contains("milk", "fresh", "summary", "save20");
        assertThat(termsOfType(derivation, "PRODUCT"))
            .filteredOn(term -> term.termNorm().equals("save20"))
            .singleElement()
            .satisfies(term -> assertThat(term.sourceField()).isEqualTo("promo_code"));
        assertThat(normsOfType(derivation, "KEYWORD")).contains("\u062E\u0635\u0645");
        assertThat(normsOfType(derivation, "PRODUCT")).doesNotContain("\u062E\u0635\u0645");
    }

    @Test
    void blank_and_null_fields_yield_an_empty_derivation() {
        OfferDerivation derivation = extractor.extract(
            input(null, null, "   ", null, null, null, null, null, null),
            List.of()
        );

        assertThat(derivation.brandKey()).isNull();
        assertThat(derivation.brands()).isEmpty();
        assertThat(derivation.terms()).isEmpty();
    }
}

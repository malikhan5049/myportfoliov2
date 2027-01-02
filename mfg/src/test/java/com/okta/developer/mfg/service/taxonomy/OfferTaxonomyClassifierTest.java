package com.okta.developer.mfg.service.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.TaxonomyAssignment;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OfferTaxonomyClassifierTest {

    private static final String RULES = "RULES";

    private static final Set<String> OFFER_TYPE_CODES = Set.of(
        "card_offer",
        "membership",
        "coupon_code",
        "discount",
        "cashback",
        "free_delivery",
        "bogo",
        "free_item",
        "bundle",
        "upgrade",
        "trial",
        "points",
        "other_offer"
    );

    private final OfferTaxonomyClassifier classifier = new OfferTaxonomyClassifier();

    @Test
    void maps_all_fifteen_legacy_categories_to_v1_defaults() {
        Map<OfferCategory, String> expected = new LinkedHashMap<>();
        expected.put(OfferCategory.DINING, "food_drink.dining");
        expected.put(OfferCategory.GROCERY, "food_drink.grocery");
        expected.put(OfferCategory.SHOPPING, "shopping.general");
        expected.put(OfferCategory.ENTERTAINMENT, "entertainment.general");
        expected.put(OfferCategory.TRAVEL, "travel.general");
        expected.put(OfferCategory.AUTOMOTIVE, "automotive.general");
        expected.put(OfferCategory.TELECOM, "telecom.general");
        expected.put(OfferCategory.EDUCATION, "education_family.classes");
        expected.put(OfferCategory.FINANCE, "finance.general");
        expected.put(OfferCategory.HEALTH, "health_beauty.general");
        expected.put(OfferCategory.BEAUTY, "health_beauty.personal_care");
        expected.put(OfferCategory.HOME, "home_services.home");
        expected.put(OfferCategory.FAMILY, "education_family.family_services");
        expected.put(OfferCategory.SERVICES, "home_services.general");
        expected.put(OfferCategory.OTHER, "other.general");
        assertThat(expected).hasSize(OfferCategory.values().length);

        expected.forEach((category, termCode) -> {
            String title = category == OfferCategory.SHOPPING ? "Shopping mall showcase" : "";
            List<TaxonomyAssignment> assignments = classifier.classify(input(category, title, null, null, null), RULES);
            assertThat(domains(assignments)).as("domains for %s", category).isNotEmpty();
            assertThat(primary(assignments).termCode()).as("primary for %s", category).isEqualTo(termCode);
            assertThat(domains(assignments).stream().filter(TaxonomyAssignment::primary)).as("single primary for %s", category).hasSize(1);
            assertThat(offerTypes(assignments).stream().filter(TaxonomyAssignment::primary)).isEmpty();
            assertThat(assignments)
                .allSatisfy(a -> {
                    assertThat(a.taxonomyVersion()).isEqualTo(OfferTaxonomyClassifier.VERSION);
                    assertThat(a.derivedBy()).isEqualTo(RULES);
                    assertThat(a.confidence()).isNotNull();
                });
        });
    }

    @Test
    void shopping_requires_shopping_evidence_else_other_general() {
        List<TaxonomyAssignment> withoutEvidence = classifier.classify(input(OfferCategory.SHOPPING, "Weekly deal", null, null, null), RULES);
        assertThat(primary(withoutEvidence).termCode()).isEqualTo("other.general");
        assertThat(primary(withoutEvidence).confidence()).isEqualByComparingTo(new BigDecimal("0.400"));
        assertThat(domains(withoutEvidence)).extracting(TaxonomyAssignment::termCode).containsExactly("other.general");

        List<TaxonomyAssignment> withEvidence = classifier.classify(input(OfferCategory.SHOPPING, "Fashion sale", null, null, null), RULES);
        assertThat(primary(withEvidence).termCode()).isEqualTo("shopping.fashion");
        assertThat(primary(withEvidence).confidence()).isGreaterThanOrEqualTo(new BigDecimal("0.55"));
        assertThat(domains(withEvidence)).extracting(TaxonomyAssignment::termCode).contains("shopping.fashion", "shopping.general");

        List<TaxonomyAssignment> withCategoryText = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.SHOPPING,
                OfferChannel.ONLINE,
                "Weekly deal",
                null,
                null,
                null,
                EligibilityKind.NONE,
                false,
                false,
                null,
                null,
                null,
                "fashion apparel"
            ),
            RULES
        );
        assertThat(primary(withCategoryText).termCode()).isEqualTo("shopping.fashion");
    }

    @Test
    void classifies_arabic_title_and_summary() {
        OfferTaxonomyClassifier.TaxonomyInput input = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            null,
            "خصم 30% على البقالة",
            null,
            "عروض الأسبوع في البقالة",
            EligibilityKind.NONE,
            false,
            false,
            "SAVE30",
            OfferBenefitType.PERCENT,
            null,
            null
        );
        List<TaxonomyAssignment> assignments = classifier.classify(input, RULES);
        assertThat(primary(assignments).termCode()).isEqualTo("food_drink.grocery");
        assertThat(primary(assignments).confidence()).isGreaterThanOrEqualTo(new BigDecimal("0.55"));
        assertThat(assignments).extracting(TaxonomyAssignment::termCode).contains("discount", "coupon_code");
        assertThat(assignments).allSatisfy(a -> assertThat(a.derivedBy()).isEqualTo(RULES));

        OfferTaxonomyClassifier.TaxonomyInput summaryOnly = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.OTHER,
            OfferChannel.ONLINE,
            null,
            null,
            null,
            "خصم على مشتريات البقالة",
            EligibilityKind.NONE,
            false,
            false,
            null,
            OfferBenefitType.PERCENT,
            null,
            null
        );
        assertThat(primary(classifier.classify(summaryOnly)).termCode()).isEqualTo("food_drink.grocery");
    }

    @Test
    void normalizes_arabic_diacritics_and_tatweel() {
        OfferTaxonomyClassifier.TaxonomyInput input = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.OTHER,
            OfferChannel.ONLINE,
            null,
            "عرض عـــلى الْبَقَالَة",
            null,
            "وَالْمَخْبَز",
            EligibilityKind.NONE,
            false,
            false,
            null,
            null,
            null,
            null
        );
        List<TaxonomyAssignment> assignments = classifier.classify(input, RULES);
        assertThat(domains(assignments)).extracting(TaxonomyAssignment::termCode).contains("food_drink.grocery", "food_drink.bakery");
        assertThat(primary(assignments).termCode()).isEqualTo("food_drink.grocery");
    }

    @Test
    void multi_label_output_caps_domains_and_offer_types_and_keeps_single_primary() {
        OfferTaxonomyClassifier.TaxonomyInput input = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.DINING,
            OfferChannel.BOTH,
            "Groceries fashion electronics pharmacy travel hotel cinema cashback",
            "البقالة الأزياء",
            "Restaurant cafe bakery fuel flights gym cleaning",
            "خصم على الفندق",
            EligibilityKind.PROGRAMME,
            true,
            true,
            "MEGA50",
            OfferBenefitType.PERCENT,
            "shopping.fashion",
            null
        );
        List<TaxonomyAssignment> assignments = classifier.classify(input, RULES);
        List<TaxonomyAssignment> domains = domains(assignments);
        List<TaxonomyAssignment> offerTypes = offerTypes(assignments);

        assertThat(domains).hasSize(3);
        assertThat(offerTypes).hasSize(4);
        assertThat(domains.stream().filter(TaxonomyAssignment::primary)).hasSize(1);
        assertThat(assignments.stream().filter(TaxonomyAssignment::primary)).hasSize(1);
        assertThat(offerTypes).allSatisfy(a -> assertThat(a.primary()).isFalse());
        assertThat(assignments).extracting(TaxonomyAssignment::termCode).doesNotHaveDuplicates();
        assertThat(domains).allSatisfy(a -> assertThat(a.confidence()).isGreaterThanOrEqualTo(new BigDecimal("0.55")));
        assertThat(offerTypes).allSatisfy(a -> assertThat(a.confidence()).isGreaterThanOrEqualTo(new BigDecimal("0.55")));
        assertThat(domains).extracting(TaxonomyAssignment::termCode).contains("shopping.fashion", "food_drink.grocery");
        assertThat(offerTypes).extracting(TaxonomyAssignment::termCode).contains("card_offer", "membership", "coupon_code", "discount");
        assertThat(assignments)
            .allSatisfy(a -> {
                assertThat(a.taxonomyVersion()).isEqualTo(1);
                assertThat(a.derivedBy()).isEqualTo(RULES);
            });
    }

    @Test
    void structured_fields_drive_offer_types() {
        List<TaxonomyAssignment> card = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.DINING,
                OfferChannel.ONLINE,
                "Dinner",
                null,
                null,
                null,
                EligibilityKind.CARD,
                true,
                false,
                "SAVE10",
                OfferBenefitType.PERCENT,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(card)).extracting(TaxonomyAssignment::termCode).containsExactlyInAnyOrder("card_offer", "coupon_code", "discount");

        List<TaxonomyAssignment> freeDelivery = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.DINING,
                OfferChannel.ONLINE,
                "Dinner",
                null,
                null,
                null,
                EligibilityKind.NONE,
                false,
                false,
                null,
                OfferBenefitType.FREE_DELIVERY,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(freeDelivery)).extracting(TaxonomyAssignment::termCode).containsExactly("free_delivery");

        List<TaxonomyAssignment> programme = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.HEALTH,
                OfferChannel.IN_STORE,
                "Gym membership",
                null,
                null,
                null,
                EligibilityKind.PROGRAMME,
                false,
                false,
                null,
                null,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(programme)).extracting(TaxonomyAssignment::termCode).containsExactly("membership");

        List<TaxonomyAssignment> wordingOnly = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.TRAVEL,
                OfferChannel.ONLINE,
                "Membership exclusive rate",
                null,
                null,
                null,
                EligibilityKind.NONE,
                false,
                false,
                null,
                null,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(wordingOnly)).extracting(TaxonomyAssignment::termCode).contains("membership");

        List<TaxonomyAssignment> programmeLink = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.FINANCE,
                OfferChannel.ONLINE,
                "Bank benefit",
                null,
                null,
                null,
                EligibilityKind.NONE,
                false,
                true,
                null,
                null,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(programmeLink)).extracting(TaxonomyAssignment::termCode).containsExactly("membership");

        List<TaxonomyAssignment> other = classifier.classify(
            new OfferTaxonomyClassifier.TaxonomyInput(
                OfferCategory.OTHER,
                OfferChannel.ONLINE,
                "Something",
                null,
                null,
                null,
                EligibilityKind.CARD,
                true,
                false,
                null,
                OfferBenefitType.OTHER,
                null,
                null
            ),
            RULES
        );
        assertThat(offerTypes(other)).extracting(TaxonomyAssignment::termCode).containsExactlyInAnyOrder("card_offer", "other_offer");
    }

    @Test
    void maps_every_benefit_type_to_its_offer_type_term() {
        Map<OfferBenefitType, String> expected = Map.ofEntries(
            Map.entry(OfferBenefitType.PERCENT, "discount"),
            Map.entry(OfferBenefitType.FIXED_AMOUNT, "discount"),
            Map.entry(OfferBenefitType.PROMO_PRICE, "discount"),
            Map.entry(OfferBenefitType.CASHBACK, "cashback"),
            Map.entry(OfferBenefitType.FREE_DELIVERY, "free_delivery"),
            Map.entry(OfferBenefitType.BOGO, "bogo"),
            Map.entry(OfferBenefitType.FREE_ITEM, "free_item"),
            Map.entry(OfferBenefitType.BUNDLE, "bundle"),
            Map.entry(OfferBenefitType.UPGRADE, "upgrade"),
            Map.entry(OfferBenefitType.TRIAL, "trial"),
            Map.entry(OfferBenefitType.POINTS, "points"),
            Map.entry(OfferBenefitType.OTHER, "other_offer")
        );
        assertThat(expected).hasSize(OfferBenefitType.values().length);
        expected.forEach((benefit, code) -> {
            List<TaxonomyAssignment> assignments = classifier.classify(
                new OfferTaxonomyClassifier.TaxonomyInput(
                    OfferCategory.OTHER,
                    OfferChannel.ONLINE,
                    "Something",
                    null,
                    null,
                    null,
                    EligibilityKind.NONE,
                    false,
                    false,
                    null,
                    benefit,
                    null,
                    null
                ),
                RULES
            );
            assertThat(offerTypes(assignments)).as("offer types for %s", benefit).extracting(TaxonomyAssignment::termCode).containsExactly(code);
        });
    }

    @Test
    void education_prefers_schools_when_school_wording_present_else_classes() {
        assertThat(primary(classifier.classify(input(OfferCategory.EDUCATION, "School supplies discount", null, null, null), RULES)).termCode()).isEqualTo(
            "education_family.schools"
        );
        assertThat(primary(classifier.classify(input(OfferCategory.EDUCATION, "Summer course", null, null, null), RULES)).termCode()).isEqualTo(
            "education_family.classes"
        );
        OfferTaxonomyClassifier.TaxonomyInput arabicSchools = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.EDUCATION,
            OfferChannel.ONLINE,
            "عروض المدارس",
            null,
            null,
            null,
            EligibilityKind.NONE,
            false,
            false,
            null,
            null,
            null,
            null
        );
        assertThat(primary(classifier.classify(arabicSchools, RULES)).termCode()).isEqualTo("education_family.schools");
    }

    @Test
    void explicit_merchant_category_code_outranks_text_lexicon() {
        OfferTaxonomyClassifier.TaxonomyInput input = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            "Restaurant meal",
            null,
            null,
            null,
            EligibilityKind.NONE,
            false,
            false,
            null,
            null,
            "health_beauty.pharmacy",
            null
        );
        List<TaxonomyAssignment> assignments = classifier.classify(input, RULES);
        assertThat(primary(assignments).termCode()).isEqualTo("health_beauty.pharmacy");
        assertThat(primary(assignments).confidence()).isEqualByComparingTo(new BigDecimal("0.950"));
        assertThat(domains(assignments)).extracting(TaxonomyAssignment::termCode).contains("food_drink.dining");
    }

    @Test
    void returns_other_general_and_other_offer_only_when_nothing_matches() {
        List<TaxonomyAssignment> assignments = classifier.classify(input(OfferCategory.OTHER, "Weekly deal", null, null, null), RULES);
        assertThat(primary(assignments).termCode()).isEqualTo("other.general");
        assertThat(primary(assignments).confidence()).isEqualByComparingTo(new BigDecimal("0.400"));
        assertThat(offerTypes(assignments)).extracting(TaxonomyAssignment::termCode).containsExactly("other_offer");
        assertThat(offerTypes(assignments).get(0).confidence()).isEqualByComparingTo(new BigDecimal("0.600"));
        assertThat(assignments).hasSize(2);
    }

    @Test
    void other_benefit_with_promo_code_yields_coupon_code_and_other_offer() {
        OfferTaxonomyClassifier.TaxonomyInput input = new OfferTaxonomyClassifier.TaxonomyInput(
            OfferCategory.OTHER,
            OfferChannel.ONLINE,
            "Something",
            null,
            null,
            null,
            EligibilityKind.NONE,
            false,
            false,
            "SAVE5",
            OfferBenefitType.OTHER,
            null,
            null
        );
        List<TaxonomyAssignment> assignments = classifier.classify(input, RULES);
        assertThat(offerTypes(assignments)).extracting(TaxonomyAssignment::termCode).containsExactlyInAnyOrder("coupon_code", "other_offer");
        assertThat(offerTypes(assignments).stream().filter(a -> a.termCode().equals("coupon_code")).findFirst().orElseThrow().confidence()).isEqualByComparingTo(
            new BigDecimal("0.950")
        );
        assertThat(offerTypes(assignments).stream().filter(a -> a.termCode().equals("other_offer")).findFirst().orElseThrow().confidence()).isEqualByComparingTo(
            new BigDecimal("0.900")
        );
        assertThat(assignments.stream().filter(TaxonomyAssignment::primary)).hasSize(1);
        assertThat(offerTypes(assignments)).allSatisfy(a -> assertThat(a.primary()).isFalse());
    }

    private static OfferTaxonomyClassifier.TaxonomyInput input(OfferCategory category, String titleEn, String titleAr, String summaryEn, String summaryAr) {
        return new OfferTaxonomyClassifier.TaxonomyInput(
            category,
            OfferChannel.IN_STORE,
            titleEn,
            titleAr,
            summaryEn,
            summaryAr,
            EligibilityKind.NONE,
            false,
            false,
            null,
            null,
            null,
            null
        );
    }

    private static List<TaxonomyAssignment> domains(List<TaxonomyAssignment> assignments) {
        return assignments.stream().filter(a -> !OFFER_TYPE_CODES.contains(a.termCode())).toList();
    }

    private static List<TaxonomyAssignment> offerTypes(List<TaxonomyAssignment> assignments) {
        return assignments.stream().filter(a -> OFFER_TYPE_CODES.contains(a.termCode())).toList();
    }

    private static TaxonomyAssignment primary(List<TaxonomyAssignment> assignments) {
        return assignments.stream().filter(TaxonomyAssignment::primary).findFirst().orElseThrow();
    }
}

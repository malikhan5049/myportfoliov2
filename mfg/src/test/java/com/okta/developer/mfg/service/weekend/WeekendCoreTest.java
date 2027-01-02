package com.okta.developer.mfg.service.weekend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.OfferCategoryTerm;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.WeekendOfferWindow;
import com.okta.developer.mfg.web.rest.WeekendPlanResource;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import reactor.core.publisher.Mono;

class WeekendCoreTest {

    private static final Instant WINDOW_START = Instant.parse("2027-01-08T00:00:00Z");
    private static final Instant WINDOW_END = Instant.parse("2027-01-10T00:00:00Z");

    @Test
    void pricing_never_invents_price_and_computes_savings() {
        OfferSummary originalPrice = new OfferBuilder().id(1).price("100").originalPrice("140").build();
        assertThat(WeekendPricing.estimatedCost(originalPrice)).isEqualByComparingTo("100");
        assertThat(WeekendPricing.estimatedSaving(originalPrice)).isEqualByComparingTo("40");

        OfferSummary percent = new OfferBuilder().id(2).price("80").benefit(OfferBenefitType.PERCENT, "25").build();
        assertThat(WeekendPricing.estimatedSaving(percent)).isEqualByComparingTo("20.00");

        OfferSummary fixedNoPrice = new OfferBuilder().id(3).benefit(OfferBenefitType.FIXED_AMOUNT, "15").build();
        assertThat(WeekendPricing.estimatedCost(fixedNoPrice)).isNull();
        assertThat(WeekendPricing.estimatedSaving(fixedNoPrice)).isEqualByComparingTo("15");

        OfferSummary noBasis = new OfferBuilder().id(4).build();
        assertThat(WeekendPricing.estimatedCost(noBasis)).isNull();
        assertThat(WeekendPricing.estimatedSaving(noBasis)).isNull();
    }

    @Test
    void category_mapping_precedence_and_legacy_fallback() {
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("food_drink.dining").build())).contains(WeekendCategory.DINING);
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("shopping.kids_products").build())).contains(WeekendCategory.KIDS);
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("shopping.fashion").build())).contains(WeekendCategory.SHOPPING);
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("entertainment.cinema").build())).contains(WeekendCategory.CINEMA);
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("entertainment.attractions").build())).contains(WeekendCategory.PARKS);
        assertThat(WeekendCategory.classify(new OfferBuilder().terms("automotive.general").build())).isEmpty();

        assertThat(WeekendCategory.classify(new OfferBuilder().legacy(OfferCategory.DINING).build())).contains(WeekendCategory.DINING);
        assertThat(WeekendCategory.classify(new OfferBuilder().legacy(OfferCategory.ENTERTAINMENT).title("Theme park day").build()))
            .contains(WeekendCategory.PARKS);
        assertThat(WeekendCategory.classify(new OfferBuilder().legacy(OfferCategory.ENTERTAINMENT).title("Cinema night").build()))
            .contains(WeekendCategory.CINEMA);
        assertThat(WeekendCategory.classify(new OfferBuilder().legacy(OfferCategory.GROCERY).build())).isEmpty();
    }

    @Test
    void stacking_defaults_to_best_single_and_combines_only_with_explicit_terms() {
        WeekendCandidate coupon = candidate(
            new OfferBuilder().id(1).key("coupon").merchant("m1").summary("20 SAR off").build(),
            WeekendCategory.DINING,
            "80",
            "20"
        );
        WeekendCandidate card = candidate(
            new OfferBuilder().id(2).key("card").merchant("m1").summary("Bank card discount").build(),
            WeekendCategory.DINING,
            "80",
            "35"
        );

        StackingPolicy.StackingDecision blocked = StackingPolicy.decide(List.of(coupon, card));
        assertThat(blocked.stackingNoteCode()).isEqualTo(StackingPolicy.CODE_CANNOT_COMBINE_BEST_SINGLE);
        assertThat(blocked.stackable()).isFalse();
        assertThat(blocked.primary().offer().offerKey()).isEqualTo("card");
        assertThat(blocked.estimatedSaving()).isEqualByComparingTo("35");
        assertThat(blocked.stackedOfferKeys()).isEmpty();
        assertThat(blocked.stackingNote()).contains("Cannot combine");

        WeekendCandidate stackableCoupon = candidate(
            new OfferBuilder().id(3).key("coupon-stack").merchant("m2").summary("Stackable with card offers").build(),
            WeekendCategory.DINING,
            "100",
            "60"
        );
        WeekendCandidate stackableCard = candidate(
            new OfferBuilder().id(4).key("card-stack").merchant("m2").eligibilityTextEn("قابل للجمع مع بطاقات البنوك").build(),
            WeekendCategory.DINING,
            "100",
            "70"
        );

        StackingPolicy.StackingDecision combined = StackingPolicy.decide(List.of(stackableCoupon, stackableCard));
        assertThat(combined.stackingNoteCode()).isEqualTo(StackingPolicy.CODE_CAN_COMBINE);
        assertThat(combined.stackable()).isTrue();
        assertThat(combined.estimatedSaving()).isEqualByComparingTo("100");
        assertThat(combined.primary().offer().offerKey()).isEqualTo("card-stack");
        assertThat(combined.stackedOfferKeys()).containsExactly("coupon-stack");
        assertThat(combined.stackingNote()).contains("combined");

        WeekendCandidate denied = candidate(
            new OfferBuilder().id(5).key("denied").merchant("m3").summary("Cannot be combined with other offers").build(),
            WeekendCategory.DINING,
            "100",
            "10"
        );
        WeekendCandidate denied2 = candidate(
            new OfferBuilder().id(6).key("denied2").merchant("m3").summary("Stackable").build(),
            WeekendCategory.DINING,
            "100",
            "20"
        );
        assertThat(StackingPolicy.decide(List.of(denied, denied2)).stackingNoteCode())
            .isEqualTo(StackingPolicy.CODE_CANNOT_COMBINE_BEST_SINGLE);

        StackingPolicy.StackingDecision single = StackingPolicy.decide(List.of(coupon));
        assertThat(single.stackingNoteCode()).isEqualTo(StackingPolicy.CODE_SINGLE_OFFER);
        assertThat(single.stackable()).isFalse();
        assertThat(single.stackingNote()).isNull();
    }

    @Test
    void window_evaluator_checks_days_times_and_date_ranges() {
        assertThat(WeekendWindowEvaluator.isValidForWindow(List.of(), WINDOW_START, WINDOW_END)).isTrue();

        WeekendOfferWindow friSat = new WeekendOfferWindow(
            1L,
            null,
            null,
            "FRI,SAT",
            LocalTime.of(10, 0),
            LocalTime.of(22, 0),
            "Asia/Riyadh"
        );
        assertThat(WeekendWindowEvaluator.isValidForWindow(List.of(friSat), WINDOW_START, WINDOW_END)).isTrue();

        WeekendOfferWindow mondayOnly = new WeekendOfferWindow(
            1L,
            null,
            null,
            "MON",
            LocalTime.of(10, 0),
            LocalTime.of(22, 0),
            "Asia/Riyadh"
        );
        assertThat(WeekendWindowEvaluator.isValidForWindow(List.of(mondayOnly), WINDOW_START, WINDOW_END)).isFalse();

        WeekendOfferWindow expired = new WeekendOfferWindow(
            1L,
            LocalDate.parse("2026-12-01"),
            LocalDate.parse("2027-01-01"),
            "FRI",
            LocalTime.of(10, 0),
            LocalTime.of(22, 0),
            "UTC"
        );
        assertThat(WeekendWindowEvaluator.isValidForWindow(List.of(expired), WINDOW_START, WINDOW_END)).isFalse();

        WeekendOfferWindow timeDisjoint = new WeekendOfferWindow(
            1L,
            null,
            null,
            "FRI",
            LocalTime.of(10, 0),
            LocalTime.of(12, 0),
            "Asia/Riyadh"
        );
        Instant narrowStart = Instant.parse("2027-01-08T00:00:00Z");
        Instant narrowEnd = Instant.parse("2027-01-08T02:00:00Z");
        assertThat(WeekendWindowEvaluator.isValidForWindow(List.of(timeDisjoint), narrowStart, narrowEnd)).isFalse();
    }

    @Test
    void generator_clusters_stops_and_avoids_far_offer() {
        List<WeekendCandidate> candidates = List.of(
            candidate(new OfferBuilder().id(1).key("dine").merchant("d").at(24.7136, 46.6753).build(), WeekendCategory.DINING, "50", "10"),
            candidate(new OfferBuilder().id(2).key("cinema").merchant("c").at(24.7146, 46.6763).build(), WeekendCategory.CINEMA, "60", "20"),
            candidate(new OfferBuilder().id(3).key("shop").merchant("s").at(24.7128, 46.6743).build(), WeekendCategory.SHOPPING, "70", "30"),
            candidate(new OfferBuilder().id(4).key("far-shop").merchant("far").at(24.85, 46.75).build(), WeekendCategory.SHOPPING, "100", "100")
        );
        WeekendPlanGenerator generator = new WeekendPlanGenerator();
        List<WeekendPlanResponse.Plan> plans = generator.generate(
            candidates,
            List.of(WeekendCategory.DINING, WeekendCategory.CINEMA, WeekendCategory.SHOPPING),
            24.7136,
            46.6753,
            10,
            1,
            3,
            null
        );
        assertThat(plans).hasSize(1);
        WeekendPlanResponse.Plan plan = plans.get(0);
        assertThat(plan.stops()).hasSize(3);
        assertThat(plan.stops()).extracting(stop -> stop.offerId()).doesNotContain(4L);
        assertThat(plan.stops()).allMatch(stop -> Math.abs(stop.branchLatitude() - 24.7136) < 0.02);
        assertThat(plan.totalDistanceMetres()).isGreaterThan(0);
        assertThat(plan.stops().get(0).order()).isEqualTo(1);
        assertThat(plan.stops().get(0).distanceFromPreviousStopMetres()).isNull();
        assertThat(plan.stops().get(1).distanceFromPreviousStopMetres()).isNotNull();
    }

    @Test
    void generator_falls_back_to_two_stops_when_two_categories_are_far_apart() {
        List<WeekendCandidate> candidates = List.of(
            candidate(new OfferBuilder().id(11).key("dine-far").merchant("d").at(24.70, 46.70).build(), WeekendCategory.DINING, "50", "10"),
            candidate(new OfferBuilder().id(12).key("cinema-far").merchant("c").at(24.80, 46.80).build(), WeekendCategory.CINEMA, "60", "20")
        );
        List<WeekendPlanResponse.Plan> plans = new WeekendPlanGenerator()
            .generate(candidates, List.of(WeekendCategory.DINING, WeekendCategory.CINEMA), 24.70, 46.70, 10, 2, 3, null);
        assertThat(plans).hasSize(1);
        assertThat(plans.get(0).stops()).hasSize(2);
        assertThat(plans.get(0).stops()).extracting(stop -> stop.offerId()).containsExactlyInAnyOrder(11L, 12L);
    }

    @Test
    void generator_produces_distinct_plans_and_respects_stop_limit() {
        List<WeekendCandidate> candidates = new ArrayList<>();
        long id = 1;
        for (int cluster = 0; cluster < 3; cluster++) {
            double lat = 24.70 + cluster * 0.10;
            double lon = 46.70 + cluster * 0.10;
            candidates.add(
                candidate(new OfferBuilder().id(id).key("d" + id).merchant("d" + cluster).at(lat, lon).build(), WeekendCategory.DINING, "50", "10")
            );
            id++;
            candidates.add(
                candidate(
                    new OfferBuilder().id(id).key("c" + id).merchant("c" + cluster).at(lat + 0.001, lon + 0.001).build(),
                    WeekendCategory.CINEMA,
                    "60",
                    "20"
                )
            );
            id++;
        }
        WeekendPlanGenerator generator = new WeekendPlanGenerator();
        List<WeekendPlanResponse.Plan> plans = generator.generate(
            candidates,
            List.of(WeekendCategory.DINING, WeekendCategory.CINEMA),
            24.70,
            46.70,
            50,
            3,
            2,
            null
        );
        assertThat(plans).hasSize(3);
        Set<Long> used = new HashSet<>();
        for (WeekendPlanResponse.Plan plan : plans) {
            assertThat(plan.stops()).hasSize(2);
            plan.stops().forEach(stop -> used.add(stop.offerId()));
        }
        assertThat(used).hasSize(6);

        List<WeekendCandidate> four = List.of(
            candidate(new OfferBuilder().id(21).key("d").merchant("d").build(), WeekendCategory.DINING, "50", "10"),
            candidate(new OfferBuilder().id(22).key("c").merchant("c").build(), WeekendCategory.CINEMA, "50", "11"),
            candidate(new OfferBuilder().id(23).key("s").merchant("s").build(), WeekendCategory.SHOPPING, "50", "12"),
            candidate(new OfferBuilder().id(24).key("p").merchant("p").build(), WeekendCategory.PARKS, "50", "13")
        );
        List<WeekendPlanResponse.Plan> fourStopPlans = generator.generate(
            four,
            WeekendCategory.all(),
            24.7136,
            46.6753,
            10,
            2,
            4,
            null
        );
        assertThat(fourStopPlans).hasSize(1);
        assertThat(fourStopPlans.get(0).stops()).hasSize(4);
    }

    @Test
    void generator_totals_flags_prices_and_budget() {
        List<WeekendCandidate> priced = List.of(
            candidate(new OfferBuilder().id(1).key("d").merchant("d").build(), WeekendCategory.DINING, "60", "10"),
            candidate(new OfferBuilder().id(2).key("c").merchant("c").build(), WeekendCategory.CINEMA, "40", "15")
        );
        WeekendPlanGenerator generator = new WeekendPlanGenerator();
        WeekendPlanResponse.Plan within = generator.generate(priced, List.of(WeekendCategory.DINING, WeekendCategory.CINEMA), 24.7136, 46.6753, 10, 2, 2, new BigDecimal("150"))
            .get(0);
        assertThat(within.totalEstimatedCost()).isEqualByComparingTo("100");
        assertThat(within.totalEstimatedSaving()).isEqualByComparingTo("25");
        assertThat(within.costComplete()).isTrue();
        assertThat(within.savingComplete()).isTrue();
        assertThat(within.withinBudget()).isTrue();
        assertThat(within.currency()).isEqualTo("SAR");

        WeekendPlanResponse.Plan over = generator.generate(priced, List.of(WeekendCategory.DINING, WeekendCategory.CINEMA), 24.7136, 46.6753, 10, 2, 2, new BigDecimal("80"))
            .get(0);
        assertThat(over.withinBudget()).isFalse();

        List<WeekendCandidate> incomplete = List.of(
            candidate(new OfferBuilder().id(3).key("d2").merchant("d").build(), WeekendCategory.DINING, "60", "10"),
            candidate(new OfferBuilder().id(4).key("c2").merchant("c").build(), WeekendCategory.CINEMA, null, "5")
        );
        WeekendPlanResponse.Plan partial = generator.generate(incomplete, List.of(WeekendCategory.DINING, WeekendCategory.CINEMA), 24.7136, 46.6753, 10, 2, 2, new BigDecimal("150"))
            .get(0);
        assertThat(partial.totalEstimatedCost()).isEqualByComparingTo("60");
        assertThat(partial.costComplete()).isFalse();
        assertThat(partial.savingComplete()).isTrue();
        assertThat(partial.withinBudget()).isNull();
        assertThat(partial.stops()).anyMatch(stop -> stop.estimatedCost() == null && stop.estimatedSaving() != null);
    }

    @Test
    void resource_is_public_endpoint_delegating_to_service() {
        RequestMapping base = WeekendPlanResource.class.getAnnotation(RequestMapping.class);
        assertThat(base.value()).containsExactly("/api/offers");
        GetMapping getMapping = java.util.Arrays.stream(WeekendPlanResource.class.getDeclaredMethods())
            .filter(method -> method.getName().equals("weekendPlans"))
            .findFirst()
            .orElseThrow()
            .getAnnotation(GetMapping.class);
        assertThat(getMapping.value()).containsExactly("/weekend-plans");

        WeekendPlanService service = mock(WeekendPlanService.class);
        when(service.plans(any())).thenReturn(Mono.empty());
        WeekendPlanResource resource = new WeekendPlanResource(service);
        resource
            .weekendPlans(24.7136, 46.6753, 10, null, null, List.of("DINING"), 3, 3, null, 4, List.of("AGE_4_7"))
            .subscribe();
        ArgumentCaptor<WeekendRequest> captor = ArgumentCaptor.forClass(WeekendRequest.class);
        verify(service).plans(captor.capture());
        assertThat(captor.getValue().categories()).containsExactly("DINING");
        assertThat(captor.getValue().familySize()).isEqualTo(4);
    }

    private static BigDecimal bd(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static WeekendCandidate candidate(OfferSummary offer, WeekendCategory category, String cost, String saving) {
        return new WeekendCandidate(
            offer,
            category,
            bd(cost),
            bd(saving),
            offer.currency(),
            false,
            offer.branchLatitude(),
            offer.branchLongitude(),
            offer.distanceMetres() == null ? null : offer.distanceMetres().intValue()
        );
    }

    private static final class OfferBuilder {

        private long id = 1;
        private String key = "key-1";
        private String merchant = "merchant-1";
        private double lat = 24.7136;
        private double lon = 46.6753;
        private OfferCategory legacy = OfferCategory.OTHER;
        private List<String> terms = List.of();
        private BigDecimal price;
        private BigDecimal originalPrice;
        private BigDecimal benefitValue;
        private OfferBenefitType benefitType;
        private String currency = "SAR";
        private LocalDate validFrom;
        private LocalDate validTo;
        private String titleEn = "Offer";
        private String titleAr;
        private String summaryEn;
        private String summaryAr;
        private String eligibilityTextEn;
        private String eligibilityTextAr;
        private Long branchId = 1L;
        private Integer distance;

        OfferBuilder id(long id) {
            this.id = id;
            this.key = "key-" + id;
            return this;
        }

        OfferBuilder key(String key) {
            this.key = key;
            return this;
        }

        OfferBuilder merchant(String merchant) {
            this.merchant = merchant;
            return this;
        }

        OfferBuilder at(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
            return this;
        }

        OfferBuilder legacy(OfferCategory legacy) {
            this.legacy = legacy;
            return this;
        }

        OfferBuilder terms(String... terms) {
            this.terms = List.of(terms);
            return this;
        }

        OfferBuilder price(String price) {
            this.price = bd(price);
            return this;
        }

        OfferBuilder originalPrice(String originalPrice) {
            this.originalPrice = bd(originalPrice);
            return this;
        }

        OfferBuilder benefit(OfferBenefitType type, String value) {
            this.benefitType = type;
            this.benefitValue = bd(value);
            return this;
        }

        OfferBuilder validTo(String validTo) {
            this.validTo = LocalDate.parse(validTo);
            return this;
        }

        OfferBuilder title(String titleEn) {
            this.titleEn = titleEn;
            return this;
        }

        OfferBuilder summary(String summaryEn) {
            this.summaryEn = summaryEn;
            return this;
        }

        OfferBuilder eligibilityTextEn(String text) {
            this.eligibilityTextEn = text;
            return this;
        }

        OfferSummary build() {
            List<OfferCategoryTerm> categoryTerms = terms
                .stream()
                .map(code -> new OfferCategoryTerm(code, "DOMAIN", BigDecimal.ONE, true))
                .toList();
            return new OfferSummary(
                id,
                key,
                titleEn,
                titleAr,
                summaryEn,
                summaryAr,
                legacy,
                null,
                null,
                price,
                originalPrice,
                currency,
                null,
                null,
                merchant,
                merchant,
                merchant,
                branchId,
                "Address",
                "Riyadh",
                distance == null ? null : distance.doubleValue(),
                "https://example.com/source",
                Instant.parse("2027-01-02T00:00:00Z"),
                null,
                null,
                null,
                eligibilityTextEn,
                eligibilityTextAr,
                validFrom,
                validTo,
                lat,
                lon,
                null,
                benefitType,
                benefitValue,
                "SA",
                "GLOBAL",
                "riyadh",
                "Test",
                null,
                null,
                100,
                "key-" + id,
                null,
                "TEST",
                List.of(),
                categoryTerms,
                List.of(),
                null,
                null,
                "NONE"
            );
        }
    }
}

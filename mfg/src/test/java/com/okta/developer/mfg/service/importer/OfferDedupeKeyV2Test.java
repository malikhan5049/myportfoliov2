package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class OfferDedupeKeyV2Test {

    private static OfferDedupeKeyV2.Inputs base(String title) {
        return new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            title,
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
    }

    @Test
    void same_canonical_inputs_produce_same_lowercase_sha256() {
        assertThat(OfferDedupeKeyV2.compute(base("10% off")))
            .isEqualTo(OfferDedupeKeyV2.compute(base("  10% OFF ")))
            .matches("[0-9a-f]{64}");
    }

    @Test
    void distinct_title_or_window_or_promo_or_eligibility_produces_different_key() {
        String key = OfferDedupeKeyV2.compute(base("10% off"));
        assertThat(OfferDedupeKeyV2.compute(base("20% off"))).isNotEqualTo(key);
        var otherWindow = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE10",
            LocalDate.of(2026, 12, 2),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(otherWindow)).isNotEqualTo(key);
        var otherPromo = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE20",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(otherPromo)).isNotEqualTo(key);
        var otherEligibility = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.CARD,
            "card:alrajhi:mada",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(otherEligibility)).isNotEqualTo(key);
    }

    @Test
    void distinct_time_bounds_or_benefit_value_or_arabic_title_change_the_key() {
        String key = OfferDedupeKeyV2.compute(base("10% off"));
        var timed = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            "MON|TUE",
            LocalTime.of(9, 0),
            LocalTime.of(12, 0),
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        var sameTimed = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "  10% OFF ",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10.00"),
            "save10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            "MON|TUE",
            LocalTime.of(9, 0),
            LocalTime.of(12, 0),
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(timed)).isEqualTo(OfferDedupeKeyV2.compute(sameTimed)).isNotEqualTo(key);

        var otherValue = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("15"),
            "SAVE10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(otherValue)).isNotEqualTo(key);

        var arabicTitle = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "10% off",
            "خصم ١٠٪",
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE10",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(arabicTitle)).isNotEqualTo(key);
    }

    @Test
    void missing_title_does_not_collapse_distinct_offers() {
        String missingTitle = OfferDedupeKeyV2.compute(base(""));
        String blankTitle = OfferDedupeKeyV2.compute(base("   "));
        assertThat(missingTitle).isEqualTo(blankTitle).matches("[0-9a-f]{64}");

        var otherPromo = new OfferDedupeKeyV2.Inputs(
            "lulu",
            "LuLu",
            null,
            OfferChannel.ONLINE,
            "GLOBAL",
            "SA",
            null,
            "",
            null,
            OfferBenefitType.PERCENT,
            new BigDecimal("10"),
            "SAVE20",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null,
            EligibilityKind.NONE,
            "",
            null,
            null,
            null
        );
        assertThat(OfferDedupeKeyV2.compute(otherPromo)).isNotEqualTo(missingTitle);
        assertThat(OfferDedupeKeyV2.compute(base(""))).isEqualTo(missingTitle);
    }
}

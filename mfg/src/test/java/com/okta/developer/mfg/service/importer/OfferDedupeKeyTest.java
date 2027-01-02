package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OfferDedupeKeyTest {

    private static final String HEX_64 = "[0-9a-f]{64}";

    private static String key(
        String merchantSlug,
        String promoCode,
        OfferBenefitType benefitType,
        BigDecimal benefitValue,
        String titleEn
    ) {
        return OfferDedupeKey.compute(
            merchantSlug,
            OfferChannel.IN_STORE,
            "COUNTRY",
            "SA",
            "RIYADH",
            benefitType,
            benefitValue,
            promoCode,
            titleEn
        );
    }

    @Test
    void same_normalized_inputs_produce_the_same_64_hex_hash() {
        String base = OfferDedupeKey.compute(
            "equal-cafe",
            OfferChannel.IN_STORE,
            "COUNTRY",
            "SA",
            "RIYADH",
            OfferBenefitType.PERCENT,
            new BigDecimal("25.50"),
            "save25",
            "25% Off Breakfast!"
        );
        String normalized = OfferDedupeKey.compute(
            " Equal-Cafe ",
            OfferChannel.IN_STORE,
            "country",
            "sa",
            "riyadh",
            OfferBenefitType.PERCENT,
            new BigDecimal("25.5"),
            " SAVE25 ",
            "25 off breakfast"
        );

        assertThat(base).isNotNull().matches(HEX_64).isEqualTo(normalized);
    }

    @Test
    void different_promo_code_merchant_country_benefit_or_channel_changes_the_hash() {
        String base = key("equal-cafe", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "25% off");

        assertThat(key("equal-cafe", "SAVE30", OfferBenefitType.PERCENT, new BigDecimal("25"), "25% off")).isNotEqualTo(base);
        assertThat(key("other-cafe", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "25% off")).isNotEqualTo(base);
        assertThat(key("equal-cafe", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("10"), "25% off")).isNotEqualTo(base);
        assertThat(key("equal-cafe", "SAVE25", OfferBenefitType.FIXED_AMOUNT, new BigDecimal("25"), "25% off")).isNotEqualTo(base);
        assertThat(
            OfferDedupeKey.compute(
                "equal-cafe",
                OfferChannel.IN_STORE,
                "COUNTRY",
                "AE",
                "RIYADH",
                OfferBenefitType.PERCENT,
                new BigDecimal("25"),
                "SAVE25",
                "25% off"
            )
        ).isNotEqualTo(base);
        assertThat(
            OfferDedupeKey.compute(
                "equal-cafe",
                OfferChannel.ONLINE,
                "COUNTRY",
                "SA",
                "RIYADH",
                OfferBenefitType.PERCENT,
                new BigDecimal("25"),
                "SAVE25",
                "25% off"
            )
        ).isNotEqualTo(base);
    }

    @Test
    void title_is_included_only_when_promo_is_blank_or_benefit_type_is_null() {
        // Both a promo code and a structured benefit: title is ignored.
        assertThat(key("equal-cafe", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "First title"))
            .isEqualTo(key("equal-cafe", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "Second title"));

        // Blank promo code: title is part of the identity.
        assertThat(key("equal-cafe", null, OfferBenefitType.PERCENT, new BigDecimal("25"), "First title"))
            .isNotEqualTo(key("equal-cafe", null, OfferBenefitType.PERCENT, new BigDecimal("25"), "Second title"));

        // Null benefit type: title is part of the identity.
        assertThat(key("equal-cafe", "SAVE25", null, null, "First title"))
            .isNotEqualTo(key("equal-cafe", "SAVE25", null, null, "Second title"));

        // Normalization collapses case and punctuation before comparing the title.
        assertThat(key("equal-cafe", null, null, null, "25% Off, Breakfast!"))
            .isEqualTo(key("equal-cafe", null, null, null, "25 off breakfast"));
    }

    @Test
    void blank_merchant_slug_or_missing_offer_signal_returns_null() {
        assertThat(key("  ", "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "Title")).isNull();
        assertThat(key(null, "SAVE25", OfferBenefitType.PERCENT, new BigDecimal("25"), "Title")).isNull();
        assertThat(key("equal-cafe", " ", null, null, "   ")).isNull();
    }
}

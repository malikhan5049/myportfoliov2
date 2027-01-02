package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.repository.OfferSummary;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure estimate pricing for weekend stops. Prices are never invented: {@code estimatedCost} is the offer's stored
 * {@code price} or null when it is absent. {@code estimatedSaving} is computed only from known stored values:
 *
 * <ol>
 *   <li>{@code originalPrice - price} when both are valid and {@code originalPrice > price};</li>
 *   <li>{@code price * benefitValue / 100} (HALF_UP, scale 2) for a {@code PERCENT} benefit when price and value are present;</li>
 *   <li>{@code benefitValue} for a {@code FIXED_AMOUNT} benefit when present (even when no price is known);</li>
 *   <li>otherwise null.</li>
 * </ol>
 *
 * Savings are labelled estimates by the API contract.
 */
public final class WeekendPricing {

    private WeekendPricing() {}

    public static BigDecimal estimatedCost(OfferSummary offer) {
        if (offer == null) {
            return null;
        }
        return validNonNegative(offer.price());
    }

    public static BigDecimal estimatedSaving(OfferSummary offer) {
        if (offer == null) {
            return null;
        }
        BigDecimal price = validNonNegative(offer.price());
        BigDecimal originalPrice = validNonNegative(offer.originalPrice());
        if (price != null && originalPrice != null && originalPrice.compareTo(price) > 0) {
            return originalPrice.subtract(price);
        }
        BigDecimal value = validNonNegative(offer.benefitValue());
        if (value == null) {
            return null;
        }
        if (offer.benefitType() == OfferBenefitType.PERCENT && price != null && value.signum() > 0) {
            return price.multiply(value).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        if (offer.benefitType() == OfferBenefitType.FIXED_AMOUNT && value.signum() > 0) {
            return value;
        }
        return null;
    }

    private static BigDecimal validNonNegative(BigDecimal value) {
        return value == null || value.signum() < 0 ? null : value;
    }
}

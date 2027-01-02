package com.okta.developer.mfg.service.me;

import com.okta.developer.mfg.service.timing.TimingAnswer;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Pure v1 suggestion rules for a favourited or watched offer. The verdict answers "is right now a good time to buy?"
 * using only data already loaded for the offer, deterministically, with no external calls.
 *
 * <p>Precedence, first match wins:
 * <ol>
 *   <li>Offer status is known and not {@code ACTIVE} → {@code UNKNOWN} / {@code OFFER_UNAVAILABLE}.</li>
 *   <li>Discount of at least {@link #DISCOUNT_THRESHOLD_PERCENT}% (computed from {@code originalPrice} and
 *       {@code price}, or taken from a {@code PERCENT} benefit value when no strike-through price exists) →
 *       {@code GOOD_NOW} / {@code DISCOUNT_THRESHOLD}.</li>
 *   <li>An active offer window ends within {@link #EXPIRING_SOON_DAYS} days (inclusive of today) →
 *       {@code GOOD_NOW} / {@code OFFER_EXPIRING_SOON}.</li>
 *   <li>Timing answer is {@code BUY_NOW} → {@code GOOD_NOW} / {@code TIMING_BUY_NOW}.</li>
 *   <li>Timing answer is {@code WAIT_UNTIL} → {@code WAIT} / {@code TIMING_WAIT} with the timing wait date.</li>
 *   <li>Otherwise → {@code UNKNOWN} / {@code NO_SIGNAL}.</li>
 * </ol>
 */
@Component
public class FavouriteSuggestionRules {

    public static final BigDecimal DISCOUNT_THRESHOLD_PERCENT = new BigDecimal("20");
    public static final int EXPIRING_SOON_DAYS = 3;

    private static final int DISCOUNT_SCALE = 10;

    public GoodTime evaluate(OfferSnapshot offer, TimingAnswerView timing, LocalDate windowEndsOn, LocalDate today) {
        if (offer == null) {
            return new GoodTime(false, GoodTimeVerdict.UNKNOWN, GoodTimeReason.NO_SIGNAL, null, windowEndsOn);
        }
        if (offer.status() != null && !"ACTIVE".equals(offer.status())) {
            return new GoodTime(false, GoodTimeVerdict.UNKNOWN, GoodTimeReason.OFFER_UNAVAILABLE, null, windowEndsOn);
        }
        BigDecimal discountPercent = discountPercent(offer);
        if (discountPercent != null && discountPercent.compareTo(DISCOUNT_THRESHOLD_PERCENT) >= 0) {
            return new GoodTime(true, GoodTimeVerdict.GOOD_NOW, GoodTimeReason.DISCOUNT_THRESHOLD, null, windowEndsOn);
        }
        if (isExpiringSoon(windowEndsOn, today)) {
            return new GoodTime(true, GoodTimeVerdict.GOOD_NOW, GoodTimeReason.OFFER_EXPIRING_SOON, null, windowEndsOn);
        }
        if (timing != null && timing.answer() == TimingAnswer.BUY_NOW) {
            return new GoodTime(true, GoodTimeVerdict.GOOD_NOW, GoodTimeReason.TIMING_BUY_NOW, null, windowEndsOn);
        }
        if (timing != null && timing.answer() == TimingAnswer.WAIT_UNTIL) {
            return new GoodTime(false, GoodTimeVerdict.WAIT, GoodTimeReason.TIMING_WAIT, timing.waitUntil(), windowEndsOn);
        }
        return new GoodTime(false, GoodTimeVerdict.UNKNOWN, GoodTimeReason.NO_SIGNAL, null, windowEndsOn);
    }

    private static BigDecimal discountPercent(OfferSnapshot offer) {
        BigDecimal originalPrice = offer.originalPrice();
        BigDecimal price = offer.price();
        if (originalPrice != null && originalPrice.compareTo(BigDecimal.ZERO) > 0 && price != null) {
            return originalPrice
                .subtract(price)
                .multiply(new BigDecimal("100"))
                .divide(originalPrice, DISCOUNT_SCALE, RoundingMode.HALF_UP);
        }
        if ("PERCENT".equals(offer.benefitType()) && offer.benefitValue() != null) {
            return offer.benefitValue();
        }
        return null;
    }

    private static boolean isExpiringSoon(LocalDate windowEndsOn, LocalDate today) {
        if (windowEndsOn == null || today == null) {
            return false;
        }
        return !windowEndsOn.isBefore(today) && !windowEndsOn.isAfter(today.plusDays(EXPIRING_SOON_DAYS));
    }

    public record OfferSnapshot(String status, BigDecimal price, BigDecimal originalPrice, String benefitType, BigDecimal benefitValue) {}

    public record GoodTime(
        boolean goodTimeNow,
        GoodTimeVerdict verdict,
        GoodTimeReason reason,
        LocalDate waitUntil,
        LocalDate windowEndsOn
    ) {}

    public enum GoodTimeVerdict {
        GOOD_NOW,
        WAIT,
        UNKNOWN,
    }

    public enum GoodTimeReason {
        TIMING_BUY_NOW,
        OFFER_EXPIRING_SOON,
        DISCOUNT_THRESHOLD,
        TIMING_WAIT,
        OFFER_UNAVAILABLE,
        NO_SIGNAL,
    }
}

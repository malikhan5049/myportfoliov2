package com.okta.developer.mfg.service.me;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTime;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTimeReason;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTimeVerdict;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.OfferSnapshot;
import com.okta.developer.mfg.service.timing.TimingAnswer;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FavouriteSuggestionRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 2);
    private static final LocalDate WINDOW_END = LocalDate.of(2027, 1, 10);

    private final FavouriteSuggestionRules rules = new FavouriteSuggestionRules();

    @Test
    void inactive_offer_is_unavailable_regardless_of_other_signals() {
        OfferSnapshot offer = offer("WITHDRAWN", new BigDecimal("50.00"), new BigDecimal("100.00"), "PERCENT", new BigDecimal("50"));
        TimingAnswerView timing = timing(TimingAnswer.BUY_NOW, null);

        GoodTime result = rules.evaluate(offer, timing, TODAY, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.OFFER_UNAVAILABLE);
        assertThat(result.goodTimeNow()).isFalse();
        assertThat(result.waitUntil()).isNull();
        assertThat(result.windowEndsOn()).isEqualTo(TODAY);
    }

    @Test
    void expired_offer_is_unavailable() {
        OfferSnapshot offer = offer("EXPIRED", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.BUY_NOW, null), null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.OFFER_UNAVAILABLE);
    }

    @Test
    void null_status_is_not_treated_as_unavailable() {
        OfferSnapshot offer = offer(null, new BigDecimal("80.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.DISCOUNT_THRESHOLD);
    }

    @Test
    void discount_from_price_and_original_price_at_threshold_is_good_now() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("80.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.WAIT_UNTIL, TODAY.plusDays(10)), WINDOW_END, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.DISCOUNT_THRESHOLD);
        assertThat(result.goodTimeNow()).isTrue();
        assertThat(result.windowEndsOn()).isEqualTo(WINDOW_END);
    }

    @Test
    void discount_just_below_threshold_falls_through_to_next_rule() {
        // 8000.20 / 10000.00 = 19.998% discount, below the 20% threshold.
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("8000.20"), new BigDecimal("10000.00"), null, null);
        TimingAnswerView timing = timing(TimingAnswer.BUY_NOW, null);

        GoodTime result = rules.evaluate(offer, timing, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.TIMING_BUY_NOW);
    }

    @Test
    void discount_just_below_threshold_without_timing_is_no_signal() {
        // 8000.20 / 10000.00 = 19.998% discount, below the 20% threshold.
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("8000.20"), new BigDecimal("10000.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.UNKNOWN, null), null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
    }

    @Test
    void percent_benefit_at_threshold_is_good_now() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("199.00"), null, "PERCENT", new BigDecimal("20"));

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.DISCOUNT_THRESHOLD);
        assertThat(result.goodTimeNow()).isTrue();
    }

    @Test
    void percent_benefit_below_threshold_is_not_a_discount() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("199.00"), null, "PERCENT", new BigDecimal("19.99"));

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
    }

    @Test
    void non_percent_benefit_is_not_treated_as_a_discount_percent() {
        OfferSnapshot offer = offer("ACTIVE", null, null, "FIXED_AMOUNT", new BigDecimal("50"));

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
    }

    @Test
    void strike_through_price_takes_precedence_over_percent_benefit() {
        // Price/original yields 10% discount, while the benefit says 40%; the computed discount wins.
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), "PERCENT", new BigDecimal("40"));

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
    }

    @Test
    void window_ending_today_is_expiring_soon() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.WAIT_UNTIL, TODAY.plusDays(10)), TODAY, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.OFFER_EXPIRING_SOON);
        assertThat(result.goodTimeNow()).isTrue();
        assertThat(result.windowEndsOn()).isEqualTo(TODAY);
    }

    @Test
    void window_ending_in_three_days_is_expiring_soon() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);
        LocalDate windowEnd = TODAY.plusDays(3);

        GoodTime result = rules.evaluate(offer, null, windowEnd, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.OFFER_EXPIRING_SOON);
        assertThat(result.windowEndsOn()).isEqualTo(windowEnd);
    }

    @Test
    void window_ending_in_four_days_is_not_expiring_soon() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);
        LocalDate windowEnd = TODAY.plusDays(4);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.UNKNOWN, null), windowEnd, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
        assertThat(result.windowEndsOn()).isEqualTo(windowEnd);
    }

    @Test
    void past_window_is_not_expiring_soon() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.BUY_NOW, null), TODAY.minusDays(1), TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.TIMING_BUY_NOW);
    }

    @Test
    void timing_buy_now_is_good_now() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.BUY_NOW, null), WINDOW_END, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.TIMING_BUY_NOW);
        assertThat(result.goodTimeNow()).isTrue();
        assertThat(result.windowEndsOn()).isEqualTo(WINDOW_END);
    }

    @Test
    void timing_wait_until_is_wait_with_wait_date() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), new BigDecimal("100.00"), null, null);
        LocalDate waitUntil = TODAY.plusDays(14);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.WAIT_UNTIL, waitUntil), WINDOW_END, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.WAIT);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.TIMING_WAIT);
        assertThat(result.goodTimeNow()).isFalse();
        assertThat(result.waitUntil()).isEqualTo(waitUntil);
        assertThat(result.windowEndsOn()).isEqualTo(WINDOW_END);
    }

    @Test
    void timing_unknown_and_no_window_is_no_signal() {
        OfferSnapshot offer = offer("ACTIVE", null, null, null, null);

        GoodTime result = rules.evaluate(offer, timing(TimingAnswer.UNKNOWN, null), null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
        assertThat(result.goodTimeNow()).isFalse();
        assertThat(result.waitUntil()).isNull();
        assertThat(result.windowEndsOn()).isNull();
    }

    @Test
    void missing_timing_is_no_signal() {
        OfferSnapshot offer = offer("ACTIVE", new BigDecimal("90.00"), null, null, null);

        GoodTime result = rules.evaluate(offer, null, null, TODAY);

        assertThat(result.verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN);
        assertThat(result.reason()).isEqualTo(GoodTimeReason.NO_SIGNAL);
        assertThat(result.goodTimeNow()).isFalse();
    }

    private static OfferSnapshot offer(
        String status,
        BigDecimal price,
        BigDecimal originalPrice,
        String benefitType,
        BigDecimal benefitValue
    ) {
        return new OfferSnapshot(status, price, originalPrice, benefitType, benefitValue);
    }

    private static TimingAnswerView timing(TimingAnswer answer, LocalDate waitUntil) {
        return new TimingAnswerView(1L, answer, waitUntil, null, null, null, null, null, TODAY);
    }
}

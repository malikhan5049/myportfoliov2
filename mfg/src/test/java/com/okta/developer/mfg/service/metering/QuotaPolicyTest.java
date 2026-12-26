package com.okta.developer.mfg.service.metering;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import com.okta.developer.mfg.service.metering.QuotaPolicy.Entitlement;
import com.okta.developer.mfg.service.metering.QuotaPolicy.Period;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class QuotaPolicyTest {

    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant END = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void period_for_december_end_is_the_utc_month() {
        Period period = QuotaPolicy.periodFor(Instant.parse("2026-12-31T23:59:59Z"));

        assertThat(period).isEqualTo(new Period(START, END));
    }

    @Test
    void period_for_month_start_belongs_to_that_month() {
        Period period = QuotaPolicy.periodFor(Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(period).isEqualTo(new Period(START, END));
    }

    @Test
    void period_for_non_leap_january_ends_on_february_first() {
        Period period = QuotaPolicy.periodFor(Instant.parse("2026-01-31T23:59:59Z"));

        assertThat(period).isEqualTo(new Period(Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z")));
    }

    @Test
    void period_for_leap_february_ends_on_march_first() {
        Period period = QuotaPolicy.periodFor(Instant.parse("2024-02-29T23:59:59Z"));

        assertThat(period).isEqualTo(new Period(Instant.parse("2024-02-01T00:00:00Z"), Instant.parse("2024-03-01T00:00:00Z")));
    }

    @Test
    void map_session_credits_are_capped_at_twice_the_limit() {
        CreditSummary credits = new CreditSummary(0, 0, 30L, 0L);

        assertThat(QuotaPolicy.earnedCredits("map_session", credits, 10L)).isEqualTo(20L);
        assertThat(QuotaPolicy.earnedCredits("map_session", credits, 120L)).isEqualTo(30L);
    }

    @Test
    void route_search_credits_are_capped_at_twice_the_limit() {
        CreditSummary credits = new CreditSummary(0, 0, 0L, 10L);

        assertThat(QuotaPolicy.earnedCredits("route_search", credits, 3L)).isEqualTo(6L);
        assertThat(QuotaPolicy.earnedCredits("route_search", credits, 20L)).isEqualTo(10L);
    }

    @Test
    void other_features_earn_no_credits() {
        CreditSummary credits = new CreditSummary(0, 0, 30L, 10L);

        assertThat(QuotaPolicy.earnedCredits("place_search", credits, 60L)).isZero();
        assertThat(QuotaPolicy.earnedCredits("concierge_answer", credits, 10L)).isZero();
    }

    @Test
    void zero_or_negative_limit_earns_no_credits() {
        CreditSummary credits = new CreditSummary(0, 0, 30L, 10L);

        assertThat(QuotaPolicy.earnedCredits("map_session", credits, 0L)).isZero();
        assertThat(QuotaPolicy.earnedCredits("map_session", credits, -5L)).isZero();
    }

    @Test
    void evaluate_adds_credits_and_reports_remaining_and_allowed() {
        CreditSummary credits = new CreditSummary(0, 0, 10L, 0L);

        Entitlement entitlement = QuotaPolicy.evaluate("map_session", 10L, 2, 5L, credits);

        assertThat(entitlement).isEqualTo(new Entitlement("map_session", 10L, 2, 5L, 10L, 20L, 15L, true));
    }

    @Test
    void evaluate_requires_remaining_to_cover_cost_units() {
        CreditSummary noCredits = new CreditSummary(0, 0, 0L, 0L);

        Entitlement exact = QuotaPolicy.evaluate("place_search", 5L, 1, 4L, noCredits);
        Entitlement exhausted = QuotaPolicy.evaluate("place_search", 5L, 1, 5L, noCredits);
        Entitlement insufficient = QuotaPolicy.evaluate("place_search", 5L, 2, 4L, noCredits);

        assertThat(exact.remaining()).isEqualTo(1L);
        assertThat(exact.allowed()).isTrue();
        assertThat(exhausted.remaining()).isZero();
        assertThat(exhausted.allowed()).isFalse();
        assertThat(insufficient.remaining()).isEqualTo(1L);
        assertThat(insufficient.allowed()).isFalse();
    }

    @Test
    void evaluate_never_reports_negative_remaining() {
        CreditSummary noCredits = new CreditSummary(0, 0, 0L, 0L);

        Entitlement entitlement = QuotaPolicy.evaluate("place_search", 5L, 1, 9L, noCredits);

        assertThat(entitlement.allowance()).isEqualTo(5L);
        assertThat(entitlement.remaining()).isZero();
        assertThat(entitlement.allowed()).isFalse();
    }
}

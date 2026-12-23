package com.okta.developer.mfg.service.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import com.okta.developer.mfg.service.ledger.LedgerViews.SavingsEventView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CreditPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Test
    void zero_events_yield_zero_credits() {
        CreditSummary summary = CreditPolicy.summarize(List.of(), NOW);

        assertThat(summary).isEqualTo(new CreditSummary(0, 0, 0L, 0L));
    }

    @Test
    void one_self_reported_event_counts_once() {
        CreditSummary summary = CreditPolicy.summarize(
            List.of(event(1L, SavingsGrade.SELF_REPORTED, "2026-12-10T10:00:00Z")),
            NOW
        );

        assertThat(summary.countingConfirmations()).isEqualTo(1);
        assertThat(summary.selfReportedCounted()).isEqualTo(1);
        assertThat(summary.mapSessionCredits()).isEqualTo(5L);
        assertThat(summary.routeSearchCredits()).isEqualTo(2L);
    }

    @Test
    void three_self_reported_events_are_capped_at_two() {
        CreditSummary summary = CreditPolicy.summarize(
            List.of(
                event(1L, SavingsGrade.SELF_REPORTED, "2026-12-10T10:00:00Z"),
                event(2L, SavingsGrade.SELF_REPORTED, "2026-12-11T10:00:00Z"),
                event(3L, SavingsGrade.SELF_REPORTED, "2026-12-12T10:00:00Z")
            ),
            NOW
        );

        assertThat(summary.countingConfirmations()).isEqualTo(2);
        assertThat(summary.selfReportedCounted()).isEqualTo(2);
        assertThat(summary.mapSessionCredits()).isEqualTo(10L);
        assertThat(summary.routeSearchCredits()).isEqualTo(4L);
    }

    @Test
    void verified_events_count_in_full_alongside_bounded_self_reported() {
        CreditSummary summary = CreditPolicy.summarize(
            List.of(
                event(1L, SavingsGrade.VERIFIED, "2026-12-05T10:00:00Z"),
                event(2L, SavingsGrade.VERIFIED, "2026-12-06T10:00:00Z"),
                event(3L, SavingsGrade.SELF_REPORTED, "2026-12-10T10:00:00Z"),
                event(4L, SavingsGrade.SELF_REPORTED, "2026-12-11T10:00:00Z"),
                event(5L, SavingsGrade.SELF_REPORTED, "2026-12-12T10:00:00Z")
            ),
            NOW
        );

        assertThat(summary.countingConfirmations()).isEqualTo(4);
        assertThat(summary.selfReportedCounted()).isEqualTo(2);
        assertThat(summary.mapSessionCredits()).isEqualTo(20L);
        assertThat(summary.routeSearchCredits()).isEqualTo(8L);
    }

    @Test
    void credits_are_capped_for_many_verified_events() {
        List<SavingsEventView> events = IntStream
            .range(0, 100)
            .mapToObj(i -> event(i, SavingsGrade.VERIFIED, "2026-12-10T10:00:00Z"))
            .toList();

        CreditSummary summary = CreditPolicy.summarize(events, NOW);

        assertThat(summary.countingConfirmations()).isEqualTo(100);
        assertThat(summary.selfReportedCounted()).isZero();
        assertThat(summary.mapSessionCredits()).isEqualTo(240L);
        assertThat(summary.routeSearchCredits()).isEqualTo(40L);
    }

    @Test
    void events_outside_the_utc_month_are_excluded() {
        CreditSummary summary = CreditPolicy.summarize(
            List.of(
                event(1L, SavingsGrade.VERIFIED, "2026-11-30T23:59:59Z"),
                event(2L, SavingsGrade.VERIFIED, "2026-12-01T00:00:00Z"),
                event(3L, SavingsGrade.SELF_REPORTED, "2026-12-31T23:59:59Z"),
                event(4L, SavingsGrade.VERIFIED, "2027-01-01T00:00:00Z")
            ),
            NOW
        );

        assertThat(summary.countingConfirmations()).isEqualTo(2);
        assertThat(summary.selfReportedCounted()).isEqualTo(1);
        assertThat(summary.mapSessionCredits()).isEqualTo(10L);
        assertThat(summary.routeSearchCredits()).isEqualTo(4L);
    }

    private static SavingsEventView event(long id, SavingsGrade grade, String occurredAt) {
        return new SavingsEventView(
            id,
            id,
            null,
            new BigDecimal("10.00"),
            grade,
            Instant.parse(occurredAt)
        );
    }
}

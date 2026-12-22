package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import com.okta.developer.mfg.service.ledger.LedgerViews.SavingsEventView;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Bounds the credits earned by confirmations in the UTC month containing {@code now}. Verified events count in full;
 * self-reported events count at most twice per month; both credit buckets are capped.
 */
public final class CreditPolicy {

    private static final int SELF_REPORTED_MONTHLY_LIMIT = 2;
    private static final long MAP_SESSION_CREDITS_PER_CONFIRMATION = 5L;
    private static final long MAP_SESSION_CREDITS_CAP = 240L;
    private static final long ROUTE_SEARCH_CREDITS_PER_CONFIRMATION = 2L;
    private static final long ROUTE_SEARCH_CREDITS_CAP = 40L;

    private CreditPolicy() {}

    public static CreditSummary summarize(List<SavingsEventView> events, Instant now) {
        if (events == null || events.isEmpty()) {
            return new CreditSummary(0, 0, 0L, 0L);
        }
        YearMonth month = YearMonth.from(now.atZone(ZoneOffset.UTC));
        int verifiedCount = 0;
        int selfReportedCount = 0;
        for (SavingsEventView event : events) {
            if (event == null || event.occurredAt() == null || event.grade() == null) {
                continue;
            }
            YearMonth eventMonth = YearMonth.from(event.occurredAt().atZone(ZoneOffset.UTC));
            if (!month.equals(eventMonth)) {
                continue;
            }
            if (event.grade() == SavingsGrade.VERIFIED) {
                verifiedCount++;
            } else if (event.grade() == SavingsGrade.SELF_REPORTED) {
                selfReportedCount++;
            }
        }
        int selfReportedCounted = Math.min(selfReportedCount, SELF_REPORTED_MONTHLY_LIMIT);
        int countingConfirmations = verifiedCount + selfReportedCounted;
        long mapSessionCredits = Math.min(
            countingConfirmations * MAP_SESSION_CREDITS_PER_CONFIRMATION,
            MAP_SESSION_CREDITS_CAP
        );
        long routeSearchCredits = Math.min(
            countingConfirmations * ROUTE_SEARCH_CREDITS_PER_CONFIRMATION,
            ROUTE_SEARCH_CREDITS_CAP
        );
        return new CreditSummary(countingConfirmations, selfReportedCounted, mapSessionCredits, routeSearchCredits);
    }
}

package com.okta.developer.mfg.service.metering;

import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

/**
 * Pure metering policy: UTC calendar-month periods, credit caps on the feature allowances and entitlement evaluation
 * ({@code remaining = limit + earnedCredits - used}).
 */
public final class QuotaPolicy {

    public static final String MAP_SESSION = "map_session";
    public static final String ROUTE_SEARCH = "route_search";
    private static final long CREDIT_MULTIPLIER = 2L;

    private QuotaPolicy() {}

    public static Period periodFor(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("now is required");
        }
        YearMonth month = YearMonth.from(now.atZone(ZoneOffset.UTC));
        Instant start = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new Period(start, end);
    }

    public static long earnedCredits(String feature, CreditSummary credits, long limit) {
        if (feature == null || credits == null || limit <= 0L) {
            return 0L;
        }
        long raw = switch (feature) {
            case MAP_SESSION -> credits.mapSessionCredits();
            case ROUTE_SEARCH -> credits.routeSearchCredits();
            default -> 0L;
        };
        if (raw <= 0L) {
            return 0L;
        }
        long cap = limit > Long.MAX_VALUE / CREDIT_MULTIPLIER ? Long.MAX_VALUE : limit * CREDIT_MULTIPLIER;
        return Math.min(raw, cap);
    }

    public static Entitlement evaluate(String feature, long limit, int costUnits, long used, CreditSummary credits) {
        long earned = earnedCredits(feature, credits, limit);
        long allowance = limit + earned;
        long remaining = Math.max(0L, allowance - used);
        boolean allowed = remaining >= costUnits;
        return new Entitlement(feature, limit, costUnits, used, earned, allowance, remaining, allowed);
    }

    public record Period(Instant start, Instant end) {}

    public record Entitlement(
        String feature,
        long limit,
        int costUnits,
        long used,
        long earnedCredits,
        long allowance,
        long remaining,
        boolean allowed
    ) {}
}

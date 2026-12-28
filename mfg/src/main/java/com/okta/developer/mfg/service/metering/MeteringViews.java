package com.okta.developer.mfg.service.metering;

import java.time.Instant;
import java.util.List;

/** API views for metered feature entitlements and usage recording. */
public final class MeteringViews {

    private MeteringViews() {}

    public record FeatureEntitlement(
        String feature,
        long limit,
        int costUnits,
        long used,
        long earnedCredits,
        long allowance,
        long remaining,
        boolean allowed
    ) {}

    public record EntitlementsResponse(List<FeatureEntitlement> features, Instant periodStart, Instant periodEnd) {}

    public record UsageRequest(String feature) {}

    public record UsageResponse(
        boolean allowed,
        String feature,
        int costUnits,
        long used,
        long limit,
        long earnedCredits,
        long remaining,
        Instant periodStart,
        Instant periodEnd
    ) {}
}

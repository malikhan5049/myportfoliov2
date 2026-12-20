package com.okta.developer.mfg.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Hard per-IP token-bucket configuration for the allowlisted public GET surface. Applied only to
 * {@link SecurityConfiguration#PUBLIC_GET_PATTERNS}; there are no soft anonymous quotas.
 */
@ConfigurationProperties(prefix = "mfg.rate-limit")
public record PublicRateLimitProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("60") int capacity,
    @DefaultValue("1.0") double refillPerSecond,
    @DefaultValue List<String> trustedProxies,
    @DefaultValue("10000") int maxBuckets,
    @DefaultValue("PT10M") Duration idleExpiry
) {
    public PublicRateLimitProperties {
        if (capacity < 1) {
            throw new IllegalArgumentException("mfg.rate-limit.capacity must be at least 1");
        }
        if (refillPerSecond <= 0) {
            throw new IllegalArgumentException("mfg.rate-limit.refill-per-second must be positive");
        }
        if (maxBuckets < 1) {
            throw new IllegalArgumentException("mfg.rate-limit.max-buckets must be at least 1");
        }
        if (idleExpiry == null || idleExpiry.isZero() || idleExpiry.isNegative()) {
            throw new IllegalArgumentException("mfg.rate-limit.idle-expiry must be positive");
        }
        trustedProxies = trustedProxies == null ? List.of() : List.copyOf(trustedProxies);
    }
}

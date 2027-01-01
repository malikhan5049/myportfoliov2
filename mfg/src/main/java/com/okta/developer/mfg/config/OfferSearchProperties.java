package com.okta.developer.mfg.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for nearby search resilience and observability: the overall search deadline, the bulkhead's maximum
 * number of concurrent searches and the threshold above which a phase is logged as slow.
 */
@ConfigurationProperties(prefix = "mfg.search")
public record OfferSearchProperties(
    @DefaultValue("PT5S") Duration timeout,
    @DefaultValue("32") int maxConcurrent,
    @DefaultValue("PT1S") Duration slowThreshold
) {
    public OfferSearchProperties {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("mfg.search.timeout must be positive");
        }
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("mfg.search.max-concurrent must be at least 1");
        }
        if (slowThreshold == null || slowThreshold.isZero() || slowThreshold.isNegative()) {
            throw new IllegalArgumentException("mfg.search.slow-threshold must be positive");
        }
    }
}

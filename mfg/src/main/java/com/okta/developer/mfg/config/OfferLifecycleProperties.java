package com.okta.developer.mfg.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for the offer lifecycle: the scheduled pass that ingests a ready file-drop CSV, reconciliation that
 * expires offers whose windows are all past and stamps withdrawals on already-withdrawn offers, plus the read-time
 * freshness TTL that keeps stale CORE offers unservable.
 */
@ConfigurationProperties(prefix = "mfg.lifecycle")
public record OfferLifecycleProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("0 0 * * * *") String cron,
    @DefaultValue("") String dropDirectory,
    @DefaultValue("7") int freshnessTtlDays,
    @DefaultValue("3") int maxAttempts,
    @DefaultValue("PT30S") Duration retryBackoff
) {
    public OfferLifecycleProperties {
        if (freshnessTtlDays < 1) {
            throw new IllegalArgumentException("mfg.lifecycle.freshness-ttl-days must be at least 1");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("mfg.lifecycle.max-attempts must be at least 1");
        }
        if (retryBackoff == null || retryBackoff.isZero() || retryBackoff.isNegative()) {
            throw new IllegalArgumentException("mfg.lifecycle.retry-backoff must be positive");
        }
        dropDirectory = dropDirectory == null || dropDirectory.isBlank() ? "" : dropDirectory;
    }
}

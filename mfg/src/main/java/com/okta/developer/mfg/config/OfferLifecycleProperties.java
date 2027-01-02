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
    @DefaultValue("PT30S") Duration retryBackoff,
    @DefaultValue("PT2M") Duration sourceTimeout,
    @DefaultValue("PT10M") Duration staleRunThreshold,
    @DefaultValue("200") int backfillMaxBatches,
    @DefaultValue("PT2M") Duration backfillTimeout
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
        if (sourceTimeout == null || sourceTimeout.isZero() || sourceTimeout.isNegative()) {
            throw new IllegalArgumentException("mfg.lifecycle.source-timeout must be positive");
        }
        if (staleRunThreshold == null || staleRunThreshold.isZero() || staleRunThreshold.isNegative()) {
            throw new IllegalArgumentException("mfg.lifecycle.stale-run-threshold must be positive");
        }
        if (backfillMaxBatches < 1) {
            throw new IllegalArgumentException("mfg.lifecycle.backfill-max-batches must be at least 1");
        }
        if (backfillTimeout == null || backfillTimeout.isZero() || backfillTimeout.isNegative()) {
            throw new IllegalArgumentException("mfg.lifecycle.backfill-timeout must be positive");
        }
        dropDirectory = dropDirectory == null || dropDirectory.isBlank() ? "" : dropDirectory;
    }
}

package com.okta.developer.mfg.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for nearby search and the optional Overpass-backed nearby business matching. Every validation
 * failure names the kebab-case property so an operator can fix the bound configuration directly.
 */
@ConfigurationProperties(prefix = "mfg.nearby")
public record NearbyProperties(
    @DefaultValue("15000") int cityFallbackRadiusMetres,
    OverpassProperties overpass
) {
    public static final String DEFAULT_OVERPASS_URL = "https://overpass-api.de/api/interpreter";

    public record OverpassProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue(DEFAULT_OVERPASS_URL) String url,
        @DefaultValue("24") int cacheTtlHours,
        @DefaultValue("7") int staleRetentionDays,
        @DefaultValue("4000") int timeoutMillis,
        @DefaultValue("1") int maxConcurrentRequests,
        @DefaultValue("2000") long minRequestIntervalMillis,
        @DefaultValue("120") int maxRequestsPerHour
    ) {
        public OverpassProperties {
            if (url == null || url.isBlank()) {
                throw new IllegalArgumentException("mfg.nearby.overpass.url must not be blank");
            }
            url = url.trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                throw new IllegalArgumentException("mfg.nearby.overpass.url must be an http or https URL");
            }
            if (cacheTtlHours < 1) {
                throw new IllegalArgumentException("mfg.nearby.overpass.cache-ttl-hours must be at least 1");
            }
            if (staleRetentionDays < 1) {
                throw new IllegalArgumentException("mfg.nearby.overpass.stale-retention-days must be at least 1");
            }
            if (timeoutMillis < 1) {
                throw new IllegalArgumentException("mfg.nearby.overpass.timeout-millis must be at least 1");
            }
            if (maxConcurrentRequests < 1) {
                throw new IllegalArgumentException("mfg.nearby.overpass.max-concurrent-requests must be at least 1");
            }
            if (minRequestIntervalMillis < 0) {
                throw new IllegalArgumentException("mfg.nearby.overpass.min-request-interval-millis must not be negative");
            }
            if (maxRequestsPerHour < 1) {
                throw new IllegalArgumentException("mfg.nearby.overpass.max-requests-per-hour must be at least 1");
            }
        }
    }

    public NearbyProperties {
        if (cityFallbackRadiusMetres <= 0) {
            throw new IllegalArgumentException("mfg.nearby.city-fallback-radius-metres must be greater than 0");
        }
        overpass = overpass == null
            ? new OverpassProperties(false, DEFAULT_OVERPASS_URL, 24, 7, 4000, 1, 2000L, 120)
            : overpass;
    }
}

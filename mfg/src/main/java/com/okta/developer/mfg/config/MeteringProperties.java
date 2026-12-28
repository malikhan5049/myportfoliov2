package com.okta.developer.mfg.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Server-side metering configuration: per-feature monthly quota limits and the cost units charged per recorded event.
 * Limits and costs are never accepted from the client.
 */
@ConfigurationProperties(prefix = "mfg.metering")
public record MeteringProperties(Map<String, FeatureQuota> features) {
    public MeteringProperties {
        if (features == null) {
            throw new IllegalArgumentException("mfg.metering.features must be configured");
        }
        Map<String, FeatureQuota> copy = new LinkedHashMap<>();
        for (Map.Entry<String, FeatureQuota> entry : features.entrySet()) {
            String name = entry.getKey();
            FeatureQuota quota = entry.getValue();
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("mfg.metering.features keys must not be blank");
            }
            if (quota == null) {
                throw new IllegalArgumentException("mfg.metering.features." + name + " must be configured");
            }
            if (quota.limit() < 0) {
                throw new IllegalArgumentException("mfg.metering.features." + name + ".limit must not be negative");
            }
            if (quota.costUnits() < 1) {
                throw new IllegalArgumentException("mfg.metering.features." + name + ".cost-units must be at least 1");
            }
            copy.put(name, quota);
        }
        features = Collections.unmodifiableMap(copy);
    }

    public Optional<FeatureQuota> quota(String feature) {
        if (feature == null || feature.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(features.get(feature));
    }

    public record FeatureQuota(long limit, int costUnits) {}
}

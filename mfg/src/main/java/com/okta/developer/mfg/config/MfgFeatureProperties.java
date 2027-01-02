package com.okta.developer.mfg.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Feature toggles for the offer-matching taxonomy, nearby business matching and insights surfaces. Every toggle
 * defaults to disabled so a missing or partial configuration never enables an unfinished path.
 */
@ConfigurationProperties(prefix = "mfg.features")
public record MfgFeatureProperties(Toggle taxonomy, Toggle nearbyBusinessMatching, Toggle insights) {
    public record Toggle(@DefaultValue("false") boolean enabled) {}

    public MfgFeatureProperties {
        taxonomy = taxonomy == null ? new Toggle(false) : taxonomy;
        nearbyBusinessMatching = nearbyBusinessMatching == null ? new Toggle(false) : nearbyBusinessMatching;
        insights = insights == null ? new Toggle(false) : insights;
    }

    public boolean taxonomyEnabled() {
        return taxonomy.enabled();
    }

    public boolean nearbyBusinessMatchingEnabled() {
        return nearbyBusinessMatching.enabled();
    }

    public boolean insightsEnabled() {
        return insights.enabled();
    }
}

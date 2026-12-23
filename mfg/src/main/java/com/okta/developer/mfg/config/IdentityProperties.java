package com.okta.developer.mfg.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for anonymous-first identity: the cookie that carries the opaque anonymous token, how the token is
 * generated, and the k-threshold and window used for aggregate social proof.
 */
@ConfigurationProperties(prefix = "mfg.identity")
public record IdentityProperties(
    @DefaultValue("mfg_anon") String anonCookieName,
    @DefaultValue("false") boolean anonCookieSecure,
    @DefaultValue("30d") Duration anonCookieMaxAge,
    @DefaultValue("32") int anonKeyBytes,
    @DefaultValue("10") int socialProofThreshold,
    @DefaultValue("7") int socialProofWindowDays
) {
    public IdentityProperties {
        if (anonCookieName == null || anonCookieName.isBlank()) {
            throw new IllegalArgumentException("mfg.identity.anon-cookie-name must not be blank");
        }
        if (anonCookieMaxAge == null || anonCookieMaxAge.isZero() || anonCookieMaxAge.isNegative()) {
            throw new IllegalArgumentException("mfg.identity.anon-cookie-max-age must be positive");
        }
        if (anonKeyBytes < 16) {
            throw new IllegalArgumentException("mfg.identity.anon-key-bytes must be at least 16");
        }
        if (socialProofThreshold < 1) {
            throw new IllegalArgumentException("mfg.identity.social-proof-threshold must be at least 1");
        }
        if (socialProofWindowDays < 1) {
            throw new IllegalArgumentException("mfg.identity.social-proof-window-days must be at least 1");
        }
    }
}
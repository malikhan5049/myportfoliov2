package com.okta.developer.mfg.service.search;

import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The explicit market semantics shared by search and detail surfaces: resolve a query point (or explicit override)
 * to a market country, and decide whether an offer's {@code market_scope} is visible in that resolved market.
 *
 * <p>{@code GLOBAL} (and a missing scope) is visible everywhere, including an unresolved market. {@code GCC} is
 * visible only when the resolved country is one of the six GCC states, and {@code COUNTRY} only when the offer's
 * country matches the resolved country. An unresolved market therefore sees only {@code GLOBAL} offers.
 */
@Component
public class OfferMarketPolicy {

    public record MarketResolution(boolean marketResolved, String resolvedCountry) {}

    private static final Set<String> GCC_COUNTRIES = Set.of("SA", "AE", "KW", "QA", "BH", "OM");

    private final GeoMarketResolver geoMarketResolver;

    public OfferMarketPolicy(GeoMarketResolver geoMarketResolver) {
        this.geoMarketResolver = geoMarketResolver;
    }

    /**
     * Resolves the market country from an explicit {@code countryCodeOverride} when present, otherwise from the
     * approximate GCC boxes containing the point. The override must be a two-letter ASCII ISO code; it is normalized
     * to uppercase and rejected with an {@link IllegalArgumentException} when malformed.
     */
    public MarketResolution resolve(double latitude, double longitude, String countryCodeOverride) {
        String override = normalizeOverride(countryCodeOverride);
        if (override != null) {
            return new MarketResolution(true, override);
        }
        return geoMarketResolver
            .resolveCountry(latitude, longitude)
            .map(country -> new MarketResolution(true, country))
            .orElseGet(() -> new MarketResolution(false, null));
    }

    /** Whether an offer with the given market scope and country code is visible in the resolved market. */
    public boolean visible(String marketScope, String countryCode, MarketResolution resolution) {
        if (marketScope == null || "GLOBAL".equals(marketScope)) {
            return true;
        }
        String resolved = resolution == null ? null : resolution.resolvedCountry();
        if ("GCC".equals(marketScope)) {
            return resolved != null && GCC_COUNTRIES.contains(resolved);
        }
        if ("COUNTRY".equals(marketScope)) {
            return resolved != null && countryCode != null && countryCode.trim().equalsIgnoreCase(resolved);
        }
        return false;
    }

    private static String normalizeOverride(String countryCodeOverride) {
        if (countryCodeOverride == null) {
            return null;
        }
        String trimmed = countryCodeOverride.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() != 2 || !isAsciiLetter(trimmed.charAt(0)) || !isAsciiLetter(trimmed.charAt(1))) {
            throw new IllegalArgumentException("countryCode must be a 2-letter ISO code");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private static boolean isAsciiLetter(char value) {
        return (value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z');
    }
}

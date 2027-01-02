package com.okta.developer.mfg.service.search;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Resolves the market country of a query point from ordered approximate GCC bounding boxes.
 *
 * <p>The boxes overlap on purpose: a point is resolved to the first matching box in precedence order, so the small
 * Gulf states win over the much larger Saudi box they sit inside or border. The boxes are approximate and deterministic
 * - they gate online market visibility only; nearby and city-scoped offers stay purely proximity-driven.
 */
@Component
public class GeoMarketResolver {

    private record MarketBox(String countryCode, double minLat, double maxLat, double minLon, double maxLon) {
        boolean contains(double latitude, double longitude) {
            return latitude >= minLat && latitude <= maxLat && longitude >= minLon && longitude <= maxLon;
        }
    }

    private static final List<MarketBox> MARKETS = List.of(
        new MarketBox("BH", 25.75, 26.35, 50.35, 50.85),
        new MarketBox("QA", 24.45, 26.2, 50.7, 51.65),
        new MarketBox("KW", 28.5, 30.1, 46.5, 48.5),
        new MarketBox("AE", 22.6, 26.1, 51.5, 56.4),
        new MarketBox("OM", 16.6, 26.4, 52.0, 59.9),
        new MarketBox("SA", 16.0, 32.2, 34.5, 55.7)
    );

    /** Returns the uppercase ISO country code of the first matching GCC box, or empty outside every box. */
    public Optional<String> resolveCountry(double latitude, double longitude) {
        for (MarketBox box : MARKETS) {
            if (box.contains(latitude, longitude)) {
                return Optional.of(box.countryCode());
            }
        }
        return Optional.empty();
    }
}

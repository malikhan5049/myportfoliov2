package com.okta.developer.mfg.service.search.intent;

import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Executes a natural-language offer search: resolves the text through {@link SearchIntentService}, merges parsed
 * intent with explicit request context (parsed location wins over explicit lat/lon, parsed radius wins over explicit
 * radius, otherwise a 10,000 metre default), clamps paging bounds and runs the existing nearby search.
 */
@Service
public class OfferSearchIntentService {

    private static final int DEFAULT_RADIUS_METRES = 10_000;
    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;
    private static final int DEFAULT_OFFSET = 0;
    private static final int MIN_OFFSET = 0;
    private static final int MAX_OFFSET = 2_000;

    private final OfferSearchService searchService;
    private final SearchIntentService intentService;

    public OfferSearchIntentService(OfferSearchService searchService, SearchIntentService intentService) {
        this.searchService = searchService;
        this.intentService = intentService;
    }

    public Mono<OfferSearchIntentResponse> search(
        String text,
        Double lat,
        Double lon,
        Integer radius,
        Integer limit,
        Integer offset,
        String countryCode
    ) {
        String query = text == null ? "" : text.trim();
        return intentService.parse(query).flatMap(parsed -> {
            Double resolvedLat = parsed.latitude() != null ? parsed.latitude() : lat;
            Double resolvedLon = parsed.longitude() != null ? parsed.longitude() : lon;
            if (
                resolvedLat == null ||
                resolvedLon == null ||
                !Double.isFinite(resolvedLat) ||
                !Double.isFinite(resolvedLon) ||
                resolvedLat < -90.0 ||
                resolvedLat > 90.0 ||
                resolvedLon < -180.0 ||
                resolvedLon > 180.0
            ) {
                return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "location_required"));
            }
            int resolvedRadius = resolveRadius(parsed.radiusMetres(), radius);
            int resolvedLimit = clamp(limit == null ? DEFAULT_LIMIT : limit, MIN_LIMIT, MAX_LIMIT);
            int resolvedOffset = clamp(offset == null ? DEFAULT_OFFSET : offset, MIN_OFFSET, MAX_OFFSET);
            String resolvedCountry = resolveCountry(parsed.countryCode(), countryCode);
            String intentCountry = resolvedCountry.isEmpty() ? null : resolvedCountry;

            SearchIntent resolvedIntent = new SearchIntent(
                parsed.categories(),
                parsed.keywords(),
                resolvedLat,
                resolvedLon,
                resolvedRadius,
                parsed.minPrice(),
                parsed.maxPrice(),
                intentCountry
            );

            NearbyQuery nearbyQuery = new NearbyQuery(
                resolvedLat,
                resolvedLon,
                resolvedRadius,
                null,
                null,
                resolvedLimit,
                resolvedIntent.categories(),
                resolvedIntent.keywords(),
                List.of(),
                resolvedCountry,
                Set.of(),
                resolvedOffset,
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                resolvedIntent.minPrice(),
                resolvedIntent.maxPrice()
            );
            return searchService.search(nearbyQuery).map(results -> new OfferSearchIntentResponse(query, resolvedIntent, results));
        });
    }

    private static int resolveRadius(Integer parsedRadius, Integer explicitRadius) {
        int value;
        if (parsedRadius != null) {
            value = parsedRadius;
        } else if (explicitRadius != null) {
            value = explicitRadius;
        } else {
            value = DEFAULT_RADIUS_METRES;
        }
        return clamp(value, MIN_RADIUS_METRES, MAX_RADIUS_METRES);
    }

    private static String resolveCountry(String parsedCountry, String explicitCountry) {
        String country = parsedCountry;
        if (country == null || country.isBlank()) {
            country = explicitCountry;
        }
        if (country == null) {
            return "";
        }
        return country.trim().toUpperCase(Locale.ROOT);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * The nearby offer search endpoint. It is a public GET: {@code SecurityConfiguration.PUBLIC_GET_PATTERNS} permits
 * anonymous {@code GET /api/offers/nearby} (non-GET verbs stay behind the admin pin), so no authentication is
 * configured here. Results are CORE-only ACTIVE offers that are inside their validity window.
 *
 * <p>Input handling follows D4. A radius defaults to 10 km and is clamped into 1-50 km; a limit defaults to 50 and is
 * clamped into 1-200. A request that cannot be clamped - a missing or non-finite coordinate, one outside the globe,
 * or a negative radius - is a 400 rather than a query that silently returns nonsense. Browse filters are optional:
 * {@code categories} (comma-separated or repeated), {@code q} (case-insensitive text search), {@code cardProductIds}
 * (comma-separated or repeated, exact or D22 scope match) and the legacy single {@code cardProductId}. Invalid enum
 * or non-numeric values fail binding as a 400.
 */
@RestController
@RequestMapping("/api/offers")
public class OfferNearbyResource {

    // The defaults live in the @RequestParam defaultValue attributes above; only the clamp bounds are needed here.
    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;

    private final OfferSearchService searchService;

    public OfferNearbyResource(OfferSearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/nearby")
    public Mono<NearbySearchResponse> nearby(
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radius", required = false, defaultValue = "10000") int radius,
        @RequestParam(name = "eligibilityKind", required = false) EligibilityKind eligibilityKind,
        @RequestParam(name = "cardProductId", required = false) Long cardProductId,
        @RequestParam(name = "limit", required = false, defaultValue = "50") int limit,
        @RequestParam(name = "categories", required = false) List<OfferCategory> categories,
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "cardProductIds", required = false) List<Long> cardProductIds
    ) {
        double latitude = require(lat, "lat");
        double longitude = require(lon, "lon");
        if (latitude < -90.0 || latitude > 90.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lat out of range");
        }
        if (longitude < -180.0 || longitude > 180.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lon out of range");
        }
        if (radius < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "radius must not be negative");
        }
        Set<OfferCategory> categorySet = categories == null ? Set.of() : new LinkedHashSet<>(categories);
        return searchService.search(
            new NearbyQuery(
                latitude,
                longitude,
                clamp(radius, MIN_RADIUS_METRES, MAX_RADIUS_METRES),
                eligibilityKind,
                cardProductId,
                clamp(limit, MIN_LIMIT, MAX_LIMIT),
                categorySet,
                q,
                cardProductIds
            )
        );
    }

    private static double require(Double value, String field) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return value;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

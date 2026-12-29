package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferMarketPolicy;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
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
 * configured here. Every active, fresh, unexpired CORE or BACKGROUND offer with a source URL is servable.
 *
 * <p>Input handling follows D4. A radius defaults to 10 km and is clamped into 1-50 km; a limit defaults to 50 and is
 * clamped into 1-200; an offset defaults to 0 and is clamped into 0-2000. A request that cannot be clamped - a
 * missing or non-finite coordinate, one outside the globe, or a negative radius - is a 400 rather than a query that
 * silently returns nonsense. Browse filters are optional: {@code categories} (comma-separated or repeated), {@code q}
 * (case-insensitive text search), {@code cardProductIds} (comma-separated or repeated, exact or D22 scope match), the
 * legacy single {@code cardProductId}, {@code merchantIds}, {@code issuers} and the market override
 * {@code countryCode} (validated as a two-letter ISO code). Invalid enum, non-numeric or malformed override values
 * fail as a 400.
 */
@RestController
@RequestMapping("/api/offers")
public class OfferNearbyResource {

    // The defaults live in the @RequestParam defaultValue attributes; only the clamp bounds are needed here.
    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;
    private static final int MIN_OFFSET = 0;
    private static final int MAX_OFFSET = 2_000;

    private final OfferSearchService searchService;
    private final OfferMarketPolicy marketPolicy;

    public OfferNearbyResource(OfferSearchService searchService, OfferMarketPolicy marketPolicy) {
        this.searchService = searchService;
        this.marketPolicy = marketPolicy;
    }

    @GetMapping("/nearby")
    public Mono<NearbySearchResponse> nearby(
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radius", required = false, defaultValue = "10000") int radius,
        @RequestParam(name = "eligibilityKind", required = false) EligibilityKind eligibilityKind,
        @RequestParam(name = "cardProductId", required = false) Long cardProductId,
        @RequestParam(name = "limit", required = false, defaultValue = "50") int limit,
        @RequestParam(name = "offset", required = false, defaultValue = "0") int offset,
        @RequestParam(name = "categories", required = false) List<OfferCategory> categories,
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "cardProductIds", required = false) List<Long> cardProductIds,
        @RequestParam(name = "merchantIds", required = false) List<Long> merchantIds,
        @RequestParam(name = "issuers", required = false) List<String> issuers,
        @RequestParam(name = "countryCode", required = false) String countryCode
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
        try {
            marketPolicy.resolve(latitude, longitude, countryCode);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        Set<OfferCategory> categorySet = categories == null ? Set.of() : new LinkedHashSet<>(categories);
        Set<Long> merchantIdSet = merchantIds == null ? Set.of() : new LinkedHashSet<>(merchantIds);
        Set<String> issuerSet = issuers == null
            ? Set.of()
            : issuers
                .stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.toCollection(LinkedHashSet::new));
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
                cardProductIds,
                countryCode == null ? "" : countryCode.trim(),
                Set.of(),
                clamp(offset, MIN_OFFSET, MAX_OFFSET),
                Set.of(),
                Set.of(),
                merchantIdSet,
                Set.of(),
                issuerSet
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

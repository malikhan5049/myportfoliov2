package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferMarketPolicy;
import com.okta.developer.mfg.service.search.OfferSearchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import com.okta.developer.mfg.web.rest.errors.FeatureDisabledException;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The nearby offer search endpoint. It is a public GET: {@code SecurityConfiguration.PUBLIC_GET_PATTERNS} permits
 * anonymous {@code GET /api/offers/nearby} (non-GET verbs stay behind the admin pin), so no authentication is
 * configured here. Every active, fresh, unexpired CORE or BACKGROUND offer with a source URL is servable.
 *
 * <p>Input handling follows D4. A radius defaults to 10 km and is clamped into 1-50 km; a limit defaults to 50 and is
 * clamped into 1-200; an offset defaults to 0 and is clamped into 0-2000. A request that cannot be clamped - a
 * missing or non-finite coordinate, one outside the globe, or a negative radius - is a 400 rather than a query that
 * silently returns nonsense. Browse filters are optional: {@code categories} (legacy enum alias, mapped to v1 terms
 * when taxonomy is enabled), {@code category} (taxonomy domain codes, parents expand to descendants), {@code offerTypes}
 * (taxonomy offer-type codes), {@code q} (case-insensitive text search), {@code cardProductIds} (comma-separated or
 * repeated, exact or D22 scope match), the legacy single {@code cardProductId}, {@code merchantIds}, {@code issuers}
 * and the market override {@code countryCode} (validated as a two-letter ISO code). Taxonomy codes are validated
 * against the active catalogue; {@code category}/{@code offerTypes} return 400 {@code taxonomy_disabled} while the
 * taxonomy feature flag is off. Invalid enum, non-numeric or malformed override values fail as a 400.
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

    /** Spec 9.2 default v1 term codes for the deprecated {@link OfferCategory} filter alias. */
    private static final Map<OfferCategory, List<String>> LEGACY_V1_TERMS = Map.ofEntries(
        Map.entry(OfferCategory.DINING, List.of("food_drink.dining")),
        Map.entry(OfferCategory.GROCERY, List.of("food_drink.grocery")),
        Map.entry(OfferCategory.SHOPPING, List.of("shopping.general")),
        Map.entry(OfferCategory.ENTERTAINMENT, List.of("entertainment.general")),
        Map.entry(OfferCategory.TRAVEL, List.of("travel.general")),
        Map.entry(OfferCategory.AUTOMOTIVE, List.of("automotive.general")),
        Map.entry(OfferCategory.TELECOM, List.of("telecom.general")),
        Map.entry(OfferCategory.EDUCATION, List.of("education_family.schools", "education_family.classes")),
        Map.entry(OfferCategory.FINANCE, List.of("finance.general")),
        Map.entry(OfferCategory.HEALTH, List.of("health_beauty.general")),
        Map.entry(OfferCategory.BEAUTY, List.of("health_beauty.personal_care")),
        Map.entry(OfferCategory.HOME, List.of("home_services.home")),
        Map.entry(OfferCategory.FAMILY, List.of("education_family.family_services")),
        Map.entry(OfferCategory.SERVICES, List.of("home_services.general")),
        Map.entry(OfferCategory.OTHER, List.of("other.general"))
    );

    private final OfferSearchService searchService;
    private final OfferMarketPolicy marketPolicy;
    private final OfferTaxonomyService taxonomyService;
    private final TaxonomyRepository taxonomyRepository;
    private final MfgFeatureProperties features;

    public OfferNearbyResource(
        OfferSearchService searchService,
        OfferMarketPolicy marketPolicy,
        OfferTaxonomyService taxonomyService,
        TaxonomyRepository taxonomyRepository,
        MfgFeatureProperties features
    ) {
        this.searchService = searchService;
        this.marketPolicy = marketPolicy;
        this.taxonomyService = taxonomyService;
        this.taxonomyRepository = taxonomyRepository;
        this.features = features;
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
        @RequestParam(name = "category", required = false) List<String> category,
        @RequestParam(name = "offerTypes", required = false) List<String> offerTypes,
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "cardProductIds", required = false) List<Long> cardProductIds,
        @RequestParam(name = "merchantIds", required = false) List<Long> merchantIds,
        @RequestParam(name = "issuers", required = false) List<String> issuers,
        @RequestParam(name = "brandKeys", required = false) List<String> brandKeys,
        @RequestParam(name = "countryCode", required = false) String countryCode,
        @RequestParam(name = "minPrice", required = false) BigDecimal minPrice,
        @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice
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
        if ((minPrice != null && minPrice.signum() < 0) || (maxPrice != null && maxPrice.signum() < 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price bounds must not be negative");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minPrice must not exceed maxPrice");
        }
        try {
            marketPolicy.resolve(latitude, longitude, countryCode);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        boolean taxonomyEnabled = features.taxonomyEnabled();
        if (!taxonomyEnabled && (category != null || offerTypes != null)) {
            throw new FeatureDisabledException("taxonomy_disabled");
        }
        Set<OfferCategory> categorySet = categories == null ? Set.of() : new LinkedHashSet<>(categories);
        Set<Long> merchantIdSet = merchantIds == null ? Set.of() : new LinkedHashSet<>(merchantIds);
        Set<String> brandKeySet = parseBrandKeys(brandKeys);
        Set<String> issuerSet = issuers == null
            ? Set.of()
            : issuers
                .stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> requestedCategoryCodes = taxonomyEnabled ? parseCodes(category) : Set.of();
        Set<String> requestedOfferTypeCodes = taxonomyEnabled ? parseCodes(offerTypes) : Set.of();
        Set<String> legacyMappedCategoryCodes = taxonomyEnabled ? mapLegacyCategories(categorySet) : Set.of();
        Set<OfferCategory> legacyCategories = taxonomyEnabled ? Set.of() : categorySet;
        int clampedRadius = clamp(radius, MIN_RADIUS_METRES, MAX_RADIUS_METRES);
        int clampedLimit = clamp(limit, MIN_LIMIT, MAX_LIMIT);
        int clampedOffset = clamp(offset, MIN_OFFSET, MAX_OFFSET);
        String marketCountry = countryCode == null ? "" : countryCode.trim();
        Mono<Set<String>> expandedCategories = taxonomyEnabled && !requestedCategoryCodes.isEmpty()
            ? taxonomyService.expandCodes(requestedCategoryCodes)
            : Mono.just(Set.of());
        return validateCodes(taxonomyEnabled, requestedCategoryCodes, "DOMAIN", "category")
            .then(validateCodes(taxonomyEnabled, requestedOfferTypeCodes, "OFFER_TYPE", "offerType"))
            .then(expandedCategories)
            .flatMap(expanded -> {
                Set<String> filterCategoryCodes = new LinkedHashSet<>(expanded);
                filterCategoryCodes.addAll(legacyMappedCategoryCodes);
                Set<String> appliedCategoryCodes = new LinkedHashSet<>(requestedCategoryCodes);
                return searchService.search(
                    new NearbyQuery(
                        latitude,
                        longitude,
                        clampedRadius,
                        eligibilityKind,
                        cardProductId,
                        clampedLimit,
                        legacyCategories,
                        q,
                        cardProductIds,
                        marketCountry,
                        Set.of(),
                        clampedOffset,
                        filterCategoryCodes,
                        requestedOfferTypeCodes,
                        merchantIdSet,
                        brandKeySet,
                        issuerSet,
                        appliedCategoryCodes,
                        requestedOfferTypeCodes,
                        minPrice,
                        maxPrice
                    )
                );
            });
    }

    private Mono<Void> validateCodes(boolean taxonomyEnabled, Set<String> codes, String dimension, String label) {
        if (!taxonomyEnabled || codes.isEmpty()) {
            return Mono.empty();
        }
        return Flux.fromIterable(codes)
            .concatMap(code ->
                taxonomyRepository
                    .existsActiveCode(code, dimension)
                    .flatMap(active ->
                        active
                            ? Mono.<Void>empty()
                            : Mono.<Void>error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown " + label + " code: " + code))
                    )
            )
            .then();
    }

    private static Set<String> parseCodes(List<String> values) {
        Set<String> codes = new LinkedHashSet<>();
        if (values == null) {
            return codes;
        }
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String token : value.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    codes.add(trimmed);
                }
            }
        }
        return codes;
    }

    private static Set<String> mapLegacyCategories(Set<OfferCategory> categories) {
        Set<String> codes = new LinkedHashSet<>();
        for (OfferCategory category : categories) {
            codes.addAll(LEGACY_V1_TERMS.getOrDefault(category, List.of()));
        }
        return codes;
    }

    /** Canonical brand keys: comma-separated or repeated, trimmed and lowercased; blank tokens are dropped. */
    private static Set<String> parseBrandKeys(List<String> values) {
        Set<String> keys = new LinkedHashSet<>();
        if (values == null) {
            return keys;
        }
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String token : value.split(",")) {
                String key = token.trim().toLowerCase(Locale.ROOT);
                if (!key.isEmpty()) {
                    keys.add(key);
                }
            }
        }
        return keys;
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

package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.MatchAnchor;
import com.okta.developer.mfg.repository.OfferMatch;
import com.okta.developer.mfg.repository.OfferMatchProfile;
import com.okta.developer.mfg.repository.OfferMatchTermRow;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Evaluates whether one offer matches a nearby search context and picks its single primary anchor. Explicit branch
 * and city restrictions are honoured strictly; without a restriction the nearest place is chosen by signal priority:
 * brand, exact product term, merchant website, then product category compatibility. Generic keywords never produce an
 * anchor.
 */
@Service
public class OfferMatchService {

    private static final double EARTH_RADIUS_METRES = 6_371_000d;

    private static final String RESTRICTION_BRANCH = "BRANCH";
    private static final String RESTRICTION_BRANCH_AND_CITY = "BRANCH_AND_CITY";
    private static final String RESTRICTION_CITY = "CITY";
    private static final String RESTRICTION_NONE = "NONE";
    private static final String CENTRE_PROXIMITY = "CITY_CENTRE_PROXIMITY";
    private static final String ANCHOR_TYPE_NONE = "NONE";
    private static final String ANCHOR_TYPE_BUSINESS = "BUSINESS";
    private static final String ANCHOR_TYPE_BRANCH = "BRANCH";
    private static final String ANCHOR_TYPE_CITY = "CITY";

    private static final BigDecimal CONFIDENCE_BRANCH = new BigDecimal("1.00");
    private static final BigDecimal CONFIDENCE_CITY = new BigDecimal("0.95");
    private static final BigDecimal CONFIDENCE_BRAND = new BigDecimal("0.90");
    private static final BigDecimal CONFIDENCE_PRODUCT_EXACT = new BigDecimal("0.85");
    private static final BigDecimal CONFIDENCE_WEBSITE = new BigDecimal("0.80");
    private static final BigDecimal CONFIDENCE_PRODUCT_CATEGORY = new BigDecimal("0.60");
    private static final BigDecimal CONFIDENCE_KEYWORD = new BigDecimal("0.20");
    private static final BigDecimal CONFIDENCE_NONE = new BigDecimal("0.00");

    private final CityRegistry cities;

    public OfferMatchService(CityRegistry cities) {
        this.cities = cities;
    }

    public OfferMatchOutcome evaluate(OfferSummary offer, OfferMatchProfile profile, MatchContext context) {
        if (offer == null || context == null) {
            return noMatchOutcome(RESTRICTION_NONE);
        }
        boolean explicitBranch = offer.branchId() != null;
        boolean explicitCity = offer.cityKey() != null;
        if (explicitBranch) {
            return evaluateExplicitBranch(offer, context, explicitCity);
        }
        if (explicitCity) {
            return evaluateExplicitCity(offer, profile, context);
        }
        return evaluateNearby(profile, context);
    }

    private OfferMatchOutcome evaluateExplicitBranch(OfferSummary offer, MatchContext context, boolean hasCity) {
        String restriction = hasCity ? RESTRICTION_BRANCH_AND_CITY : RESTRICTION_BRANCH;
        CityResolver.CityResolution resolution = hasCity ? cityResolution(context, offer.cityKey()) : null;
        if (hasCity && (resolution == null || !resolution.insideCity())) {
            return ineligibleOutcome(restriction);
        }
        BusinessPlace branchPlace = places(context)
            .stream()
            .filter(Objects::nonNull)
            .filter(place -> "INTERNAL".equals(place.source()))
            .filter(place -> Objects.equals(place.branchId(), offer.branchId()))
            .findFirst()
            .orElse(null);
        if (branchPlace == null) {
            return ineligibleOutcome(restriction);
        }
        Integer distance = roundedDistance(branchPlace, context);
        MatchAnchor anchor = new MatchAnchor(
            ANCHOR_TYPE_BRANCH,
            null,
            branchPlace.nameEn(),
            branchPlace.nameAr(),
            branchPlace.latitude(),
            branchPlace.longitude(),
            "INTERNAL"
        );
        String restrictionMatch = hasCity && resolution.centreProximity() ? CENTRE_PROXIMITY : null;
        OfferMatch match = new OfferMatch("BRANCH", "EXPLICIT_BRANCH", CONFIDENCE_BRANCH, restriction, restrictionMatch, anchor, distance);
        return new OfferMatchOutcome(true, match, ANCHOR_TYPE_BRANCH, outcomeDistance(distance));
    }

    private OfferMatchOutcome evaluateExplicitCity(OfferSummary offer, OfferMatchProfile profile, MatchContext context) {
        CityResolver.CityResolution resolution = cityResolution(context, offer.cityKey());
        if (resolution == null || !resolution.insideCity()) {
            return ineligibleOutcome(RESTRICTION_CITY);
        }
        String restrictionMatch = resolution.centreProximity() ? CENTRE_PROXIMITY : null;
        Candidate candidate = bestSignalPlace(profile, places(context), context);
        if (candidate != null) {
            BusinessPlace place = candidate.place();
            Integer distance = roundedDistance(place, context);
            OfferMatch match = new OfferMatch(
                "CITY",
                "CITY_OFFER",
                CONFIDENCE_CITY,
                RESTRICTION_CITY,
                restrictionMatch,
                businessAnchor(place),
                distance
            );
            return new OfferMatchOutcome(true, match, ANCHOR_TYPE_BUSINESS, outcomeDistance(distance));
        }
        CityRegistry.City city = cities == null ? null : cities.byKey(offer.cityKey()).orElse(null);
        if (city == null) {
            OfferMatch match = new OfferMatch("CITY", "CITY_OFFER", CONFIDENCE_CITY, RESTRICTION_CITY, restrictionMatch, null, null);
            return new OfferMatchOutcome(true, match, ANCHOR_TYPE_NONE, null);
        }
        MatchAnchor anchor = new MatchAnchor(
            ANCHOR_TYPE_CITY,
            null,
            city.nameEn(),
            city.nameAr(),
            city.latitude(),
            city.longitude(),
            "CITY"
        );
        Integer distance = roundDistance(haversine(context.latitude(), context.longitude(), city.latitude(), city.longitude()));
        OfferMatch match = new OfferMatch("CITY", "CITY_OFFER", CONFIDENCE_CITY, RESTRICTION_CITY, restrictionMatch, anchor, distance);
        return new OfferMatchOutcome(true, match, ANCHOR_TYPE_CITY, outcomeDistance(distance));
    }

    private OfferMatchOutcome evaluateNearby(OfferMatchProfile profile, MatchContext context) {
        Candidate candidate = bestSignalPlace(profile, places(context), context);
        if (candidate != null) {
            Signal signal = candidate.signal();
            BusinessPlace place = candidate.place();
            Integer distance = roundedDistance(place, context);
            OfferMatch match = new OfferMatch(
                signal.method,
                signal.reasonCode,
                signal.confidence,
                RESTRICTION_NONE,
                null,
                businessAnchor(place),
                distance
            );
            return new OfferMatchOutcome(true, match, ANCHOR_TYPE_BUSINESS, outcomeDistance(distance));
        }
        if (onlyKeywordTerms(profile)) {
            OfferMatch match = new OfferMatch("KEYWORD", "KEYWORD_ONLY", CONFIDENCE_KEYWORD, RESTRICTION_NONE, null, null, null);
            return new OfferMatchOutcome(true, match, ANCHOR_TYPE_NONE, null);
        }
        return noMatchOutcome(RESTRICTION_NONE);
    }

    private static OfferMatchOutcome noMatchOutcome(String restriction) {
        OfferMatch match = new OfferMatch("NONE", "NO_MATCH", CONFIDENCE_NONE, restriction, null, null, null);
        return new OfferMatchOutcome(true, match, ANCHOR_TYPE_NONE, null);
    }

    private static OfferMatchOutcome ineligibleOutcome(String restriction) {
        OfferMatch match = new OfferMatch("NONE", "NO_MATCH", CONFIDENCE_NONE, restriction, null, null, null);
        return new OfferMatchOutcome(false, match, ANCHOR_TYPE_NONE, null);
    }

    private static Candidate bestSignalPlace(OfferMatchProfile profile, List<BusinessPlace> places, MatchContext context) {
        if (profile == null || places.isEmpty()) {
            return null;
        }
        for (Signal signal : Signal.values()) {
            Candidate best = null;
            for (BusinessPlace place : places) {
                if (place == null || !matches(signal, place, profile)) {
                    continue;
                }
                Candidate candidate = new Candidate(signal, place, effectiveDistance(place, context));
                if (better(candidate, best)) {
                    best = candidate;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private static boolean matches(Signal signal, BusinessPlace place, OfferMatchProfile profile) {
        return switch (signal) {
            case BRAND -> sameBrand(profile.brandKey(), place.brandKey());
            case PRODUCT_EXACT -> productExact(profile, place);
            case WEBSITE -> sameWebsite(profile.merchantWebsiteHost(), place.websiteHost());
            case PRODUCT_CATEGORY -> productCategory(profile, place);
        };
    }

    private static boolean sameBrand(String profileBrand, String placeBrand) {
        if (profileBrand == null || placeBrand == null) {
            return false;
        }
        String left = profileBrand.trim();
        String right = placeBrand.trim();
        return !left.isEmpty() && left.equalsIgnoreCase(right);
    }

    private static boolean productExact(OfferMatchProfile profile, BusinessPlace place) {
        Set<String> placeTokens = placeTokens(place);
        if (placeTokens.isEmpty()) {
            return false;
        }
        for (OfferMatchTermRow term : safeTerms(profile)) {
            if (!isProductOrBrandTerm(term)) {
                continue;
            }
            String norm = normalizeTerm(term.termNorm());
            if (!norm.isEmpty() && placeTokens.contains(norm)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> placeTokens(BusinessPlace place) {
        Set<String> tokens = new LinkedHashSet<>();
        addTokens(tokens, place.normalizedName());
        addTokens(tokens, place.brandKey());
        return tokens;
    }

    private static void addTokens(Set<String> tokens, String raw) {
        if (raw == null) {
            return;
        }
        String normalized = BrandNormalizer.normalize(raw);
        if (normalized.isEmpty()) {
            return;
        }
        for (String token : normalized.split("\\s+")) {
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
    }

    private static boolean sameWebsite(String profileHost, String placeHost) {
        String left = normalizeHost(profileHost);
        String right = normalizeHost(placeHost);
        return !left.isEmpty() && left.equals(right);
    }

    private static String normalizeHost(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return BrandNormalizer.websiteHost(trimmed).trim().toLowerCase(Locale.ROOT);
    }

    private static boolean productCategory(OfferMatchProfile profile, BusinessPlace place) {
        String category = place.categoryCode();
        if (category == null || category.isBlank()) {
            return false;
        }
        for (OfferMatchTermRow term : safeTerms(profile)) {
            if ("PRODUCT".equals(term.termType()) && ProductCategoryRules.compatible(term.termNorm(), category)) {
                return true;
            }
        }
        return false;
    }

    private static boolean onlyKeywordTerms(OfferMatchProfile profile) {
        List<OfferMatchTermRow> terms = safeTerms(profile);
        if (terms.isEmpty()) {
            return false;
        }
        for (OfferMatchTermRow term : terms) {
            if (!"KEYWORD".equals(term.termType())) {
                return false;
            }
        }
        return true;
    }

    private static List<OfferMatchTermRow> safeTerms(OfferMatchProfile profile) {
        if (profile == null || profile.terms() == null) {
            return List.of();
        }
        return profile.terms().stream().filter(Objects::nonNull).toList();
    }

    private static boolean isProductOrBrandTerm(OfferMatchTermRow term) {
        return "PRODUCT".equals(term.termType()) || "BRAND".equals(term.termType());
    }

    private static String normalizeTerm(String termNorm) {
        return termNorm == null ? "" : BrandNormalizer.normalize(termNorm);
    }

    private static boolean better(Candidate candidate, Candidate current) {
        if (current == null) {
            return true;
        }
        int byDistance = compareNullable(candidate.distance(), current.distance());
        if (byDistance != 0) {
            return byDistance < 0;
        }
        int byId = compareNullable(candidate.place().id(), current.place().id());
        if (byId != 0) {
            return byId < 0;
        }
        int byName = compareNullable(candidate.place().nameEn(), current.place().nameEn());
        if (byName != 0) {
            return byName < 0;
        }
        return compareNullable(candidate.place().nameAr(), current.place().nameAr()) < 0;
    }

    private static <T extends Comparable<? super T>> int compareNullable(T left, T right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return left.compareTo(right);
    }

    private static MatchAnchor businessAnchor(BusinessPlace place) {
        return new MatchAnchor(
            ANCHOR_TYPE_BUSINESS,
            place.id(),
            place.nameEn(),
            place.nameAr(),
            place.latitude(),
            place.longitude(),
            place.source()
        );
    }

    private static Double effectiveDistance(BusinessPlace place, MatchContext context) {
        if (place.distanceMetres() != null) {
            return place.distanceMetres();
        }
        if (place.latitude() == null || place.longitude() == null) {
            return null;
        }
        return haversine(context.latitude(), context.longitude(), place.latitude(), place.longitude());
    }

    private static Integer roundedDistance(BusinessPlace place, MatchContext context) {
        Double distance = effectiveDistance(place, context);
        return distance == null ? null : roundDistance(distance);
    }

    private static Integer roundDistance(double metres) {
        if (Double.isNaN(metres) || Double.isInfinite(metres)) {
            return null;
        }
        return (int) Math.round(metres);
    }

    private static Double outcomeDistance(Integer distance) {
        return distance == null ? null : distance.doubleValue();
    }

    private static double haversine(double latitude1, double longitude1, double latitude2, double longitude2) {
        double dLat = Math.toRadians(latitude2 - latitude1);
        double dLon = Math.toRadians(longitude2 - longitude1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1.0d, Math.sqrt(a)));
    }

    private static List<BusinessPlace> places(MatchContext context) {
        return context.places() == null ? List.of() : context.places();
    }

    private static CityResolver.CityResolution cityResolution(MatchContext context, String cityKey) {
        Map<String, CityResolver.CityResolution> resolutions = context.cityResolutions();
        return resolutions == null || cityKey == null ? null : resolutions.get(cityKey);
    }

    private enum Signal {
        BRAND("BRAND", "NEARBY_BRAND", CONFIDENCE_BRAND),
        PRODUCT_EXACT("PRODUCT_EXACT", "NEARBY_PRODUCT", CONFIDENCE_PRODUCT_EXACT),
        WEBSITE("WEBSITE", "NEARBY_WEBSITE", CONFIDENCE_WEBSITE),
        PRODUCT_CATEGORY("PRODUCT_CATEGORY", "PRODUCT_CATEGORY", CONFIDENCE_PRODUCT_CATEGORY);

        private final String method;
        private final String reasonCode;
        private final BigDecimal confidence;

        Signal(String method, String reasonCode, BigDecimal confidence) {
            this.method = method;
            this.reasonCode = reasonCode;
            this.confidence = confidence;
        }
    }

    private record Candidate(Signal signal, BusinessPlace place, Double distance) {}
}

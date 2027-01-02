package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.WeekendOfferWindow;
import com.okta.developer.mfg.repository.WeekendOfferWindowRepository;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Orchestrates Weekend Family Mode: validates the request, resolves the weekend window from the injected
 * {@link Clock} when omitted, fetches currently live verified offers through {@link OfferSearchService}, filters them
 * by the requested window (offer validity dates plus {@code offer_window} recurrence), classifies them into the five
 * v1 categories, and delegates deterministic clustering and stacking to {@link WeekendPlanGenerator}.
 *
 * <p>Owner defaults implemented here:
 * <ul>
 *   <li>2-3 plans (default 3, clamped 2..3), each 2-4 stops (default 3, clamped 2..4).</li>
 *   <li>radius default 10 km, clamped 1..50 km (consistent with issue #115).</li>
 *   <li>v1 categories only: DINING, KIDS, CINEMA, SHOPPING, PARKS; car wash and groceries tokens are rejected with 400.</li>
 *   <li>family profile inputs are request-scoped only (familySize, kidsAgeBands) and echoed back; no server persistence.</li>
 *   <li>default weekend window is the current/upcoming Friday 00:00 UTC through Sunday 00:00 UTC (covers Fri+Sat);
 *       an explicit window must have {@code windowEnd > windowStart} or the request is a 400.</li>
 *   <li>offers without branch/business coordinates cannot be outing stops and are excluded.</li>
 *   <li>offers expiring before the requested window ends are excluded; offers whose validity ends inside the window
 *       are kept and labelled {@code expiresDuringWindow=true}.</li>
 *   <li>missing prices are never invented: {@code estimatedCost} stays null and totals carry completeness flags.</li>
 * </ul>
 */
@Service
public class WeekendPlanService {

    private static final int DEFAULT_RADIUS_KM = 10;
    private static final int MIN_RADIUS_KM = 1;
    private static final int MAX_RADIUS_KM = 50;
    private static final int DEFAULT_PLAN_COUNT = 3;
    private static final int MIN_PLAN_COUNT = 2;
    private static final int MAX_PLAN_COUNT = 3;
    private static final int DEFAULT_STOPS_PER_PLAN = 3;
    private static final int MIN_STOPS_PER_PLAN = 2;
    private static final int MAX_STOPS_PER_PLAN = 4;
    private static final int SEARCH_LIMIT = 200;
    private static final Set<String> KIDS_AGE_BANDS = Set.of("AGE_0_3", "AGE_4_7", "AGE_8_12", "AGE_13_PLUS");

    private final OfferSearchService searchService;
    private final WeekendOfferWindowRepository windowRepository;
    private final WeekendPlanGenerator generator;
    private final Clock clock;

    public WeekendPlanService(
        OfferSearchService searchService,
        WeekendOfferWindowRepository windowRepository,
        WeekendPlanGenerator generator,
        Clock clock
    ) {
        this.searchService = searchService;
        this.windowRepository = windowRepository;
        this.generator = generator;
        this.clock = clock;
    }

    public Mono<WeekendPlanResponse> plans(WeekendRequest request) {
        if (request == null) {
            throw badRequest("request is required");
        }
        double latitude = requireCoordinate(request.latitude(), "lat", -90d, 90d);
        double longitude = requireCoordinate(request.longitude(), "lon", -180d, 180d);
        int radiusKm = clamp(request.radiusKm() == null ? DEFAULT_RADIUS_KM : request.radiusKm(), MIN_RADIUS_KM, MAX_RADIUS_KM);
        int planCount = clamp(
            request.planCount() == null ? DEFAULT_PLAN_COUNT : request.planCount(),
            MIN_PLAN_COUNT,
            MAX_PLAN_COUNT
        );
        int stopsPerPlan = clamp(
            request.stopsPerPlan() == null ? DEFAULT_STOPS_PER_PLAN : request.stopsPerPlan(),
            MIN_STOPS_PER_PLAN,
            MAX_STOPS_PER_PLAN
        );
        if (request.budget() != null && request.budget().signum() < 0) {
            throw badRequest("budget must not be negative");
        }
        if (request.familySize() != null && request.familySize() < 1) {
            throw badRequest("familySize must be at least 1");
        }
        List<WeekendCategory> requestedCategories = parseCategories(request.categories());
        List<String> kidsAgeBands = parseKidsAgeBands(request.kidsAgeBands());
        Instant now = clock.instant();
        Instant[] window = resolveWindow(request.windowStart(), request.windowEnd(), now);
        Instant windowStart = window[0];
        Instant windowEnd = window[1];
        int radiusMetres = radiusKm * 1000;

        NearbyQuery query = new NearbyQuery(
            latitude,
            longitude,
            radiusMetres,
            null,
            null,
            SEARCH_LIMIT,
            Set.of(),
            null,
            List.of(),
            "",
            Set.of(),
            0,
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of()
        );

        return searchService.search(query).flatMap(response -> {
            List<OfferSummary> offers = collectOffers(response);
            List<OfferSummary> geolocated = offers
                .stream()
                .filter(WeekendPlanService::hasCoordinates)
                .toList();
            if (geolocated.isEmpty()) {
                return Mono.just(
                    buildResponse(
                        now,
                        windowStart,
                        windowEnd,
                        radiusKm,
                        requestedCategories,
                        request,
                        kidsAgeBands,
                        List.of(),
                        List.of()
                    )
                );
            }
            List<Long> ids = geolocated.stream().map(OfferSummary::id).distinct().toList();
            return windowRepository
                .findByOfferIds(ids)
                .defaultIfEmpty(Map.<Long, List<WeekendOfferWindow>>of())
                .map(windowsByOffer -> {
                    List<WeekendCandidate> candidates = buildCandidates(
                        geolocated,
                        windowsByOffer,
                        requestedCategories,
                        windowStart,
                        windowEnd
                    );
                    List<WeekendPlanResponse.Plan> plans = generator.generate(
                        candidates,
                        requestedCategories,
                        latitude,
                        longitude,
                        radiusKm,
                        planCount,
                        stopsPerPlan,
                        request.budget()
                    );
                    return buildResponse(
                        now,
                        windowStart,
                        windowEnd,
                        radiusKm,
                        requestedCategories,
                        request,
                        kidsAgeBands,
                        candidates,
                        plans
                    );
                });
        });
    }

    private static List<OfferSummary> collectOffers(NearbySearchResponse response) {
        Map<Long, OfferSummary> byId = new LinkedHashMap<>();
        if (response != null) {
            addOffers(byId, response.nearby());
            addOffers(byId, response.online());
            addOffers(byId, response.unmatched());
        }
        return new ArrayList<>(byId.values());
    }

    private static void addOffers(Map<Long, OfferSummary> byId, List<OfferSummary> offers) {
        if (offers == null) {
            return;
        }
        for (OfferSummary offer : offers) {
            if (offer != null && offer.id() != null) {
                byId.putIfAbsent(offer.id(), offer);
            }
        }
    }

    private static boolean hasCoordinates(OfferSummary offer) {
        Double latitude = offer.branchLatitude();
        Double longitude = offer.branchLongitude();
        return (
            latitude != null &&
            longitude != null &&
            Double.isFinite(latitude) &&
            Double.isFinite(longitude) &&
            latitude >= -90d &&
            latitude <= 90d &&
            longitude >= -180d &&
            longitude <= 180d
        );
    }

    private static List<WeekendCandidate> buildCandidates(
        List<OfferSummary> offers,
        Map<Long, List<WeekendOfferWindow>> windowsByOffer,
        List<WeekendCategory> requestedCategories,
        Instant windowStart,
        Instant windowEnd
    ) {
        Set<WeekendCategory> requested = EnumSet.noneOf(WeekendCategory.class);
        requested.addAll(requestedCategories);
        List<WeekendCandidate> candidates = new ArrayList<>();
        for (OfferSummary offer : offers) {
            List<WeekendOfferWindow> windows = windowsByOffer.getOrDefault(offer.id(), List.of());
            if (!WeekendWindowEvaluator.isValidForWindow(windows, windowStart, windowEnd)) {
                continue;
            }
            Boolean expiresDuringWindow = expiresDuringWindowOrNull(offer, windowStart, windowEnd);
            if (expiresDuringWindow == null) {
                continue;
            }
            Optional<WeekendCategory> category = WeekendCategory.classify(offer);
            if (category.isEmpty() || !requested.contains(category.get())) {
                continue;
            }
            Integer distance = offer.distanceMetres() == null ? null : (int) Math.round(offer.distanceMetres());
            candidates.add(
                new WeekendCandidate(
                    offer,
                    category.get(),
                    WeekendPricing.estimatedCost(offer),
                    WeekendPricing.estimatedSaving(offer),
                    offer.currency(),
                    expiresDuringWindow,
                    offer.branchLatitude(),
                    offer.branchLongitude(),
                    distance
                )
            );
        }
        return candidates;
    }

    /** Returns whether the offer ends during the window, or null when it does not cover the window and is excluded. */
    static Boolean expiresDuringWindowOrNull(OfferSummary offer, Instant windowStart, Instant windowEnd) {
        Instant offerStart = offer.validFrom() == null
            ? null
            : offer.validFrom().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant offerEnd = offer.validTo() == null
            ? null
            : offer.validTo().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        if (offerEnd != null && offerEnd.isBefore(windowEnd)) {
            return null;
        }
        if (offerStart != null && !offerStart.isBefore(windowEnd)) {
            return null;
        }
        return offerEnd != null && !offerEnd.isAfter(windowEnd) && offerEnd.isAfter(windowStart);
    }

    private WeekendPlanResponse buildResponse(
        Instant now,
        Instant windowStart,
        Instant windowEnd,
        int radiusKm,
        List<WeekendCategory> requestedCategories,
        WeekendRequest request,
        List<String> kidsAgeBands,
        List<WeekendCandidate> candidates,
        List<WeekendPlanResponse.Plan> plans
    ) {
        List<String> categories = requestedCategories.stream().map(Enum::name).toList();
        List<String> missing = requestedCategories
            .stream()
            .filter(category -> candidates.stream().noneMatch(candidate -> candidate.category() == category))
            .map(Enum::name)
            .toList();
        Boolean withinBudget = topLevelWithinBudget(plans, request.budget());
        return new WeekendPlanResponse(
            now,
            windowStart,
            windowEnd,
            radiusKm,
            categories,
            missing,
            request.budget(),
            withinBudget,
            request.familySize(),
            kidsAgeBands,
            plans
        );
    }

    private static Boolean topLevelWithinBudget(List<WeekendPlanResponse.Plan> plans, BigDecimal budget) {
        if (budget == null || plans == null || plans.isEmpty()) {
            return null;
        }
        boolean anyDeterminate = false;
        for (WeekendPlanResponse.Plan plan : plans) {
            if (plan.withinBudget() != null) {
                anyDeterminate = true;
                if (plan.withinBudget()) {
                    return Boolean.TRUE;
                }
            }
        }
        return anyDeterminate ? Boolean.FALSE : null;
    }

    private static Instant[] resolveWindow(String rawStart, String rawEnd, Instant now) {
        Instant start = parseInstant(rawStart, "windowStart");
        Instant end = parseInstant(rawEnd, "windowEnd");
        if ((start == null) != (end == null)) {
            throw badRequest("windowStart and windowEnd must be provided together");
        }
        if (start != null) {
            if (!end.isAfter(start)) {
                throw badRequest("windowEnd must be after windowStart");
            }
            return new Instant[] { start, end };
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        DayOfWeek day = today.getDayOfWeek();
        LocalDate friday;
        if (day == DayOfWeek.FRIDAY) {
            friday = today;
        } else if (day == DayOfWeek.SATURDAY) {
            friday = today.minusDays(1);
        } else {
            friday = today.plusDays((DayOfWeek.FRIDAY.getValue() - day.getValue() + 7) % 7);
        }
        Instant windowStart = friday.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant windowEnd = friday.plusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new Instant[] { windowStart, windowEnd };
    }

    private static Instant parseInstant(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw badRequest(field + " must be an ISO-8601 instant");
        }
    }

    private static List<WeekendCategory> parseCategories(List<String> raw) {
        List<String> tokens = parseTokens(raw);
        if (tokens.isEmpty()) {
            return WeekendCategory.all();
        }
        Set<WeekendCategory> selected = EnumSet.noneOf(WeekendCategory.class);
        for (String token : tokens) {
            String normalized = token.toUpperCase(Locale.ROOT);
            if (WeekendCategory.UNSUPPORTED_V1_TOKENS.contains(normalized)) {
                throw badRequest("category not supported in v1: " + normalized);
            }
            try {
                selected.add(WeekendCategory.valueOf(normalized));
            } catch (IllegalArgumentException e) {
                throw badRequest("unknown category: " + normalized);
            }
        }
        return WeekendCategory.all().stream().filter(selected::contains).toList();
    }

    private static List<String> parseKidsAgeBands(List<String> raw) {
        List<String> tokens = parseTokens(raw);
        if (tokens.isEmpty()) {
            return List.of();
        }
        Set<String> bands = new LinkedHashSet<>();
        for (String token : tokens) {
            String normalized = token.toUpperCase(Locale.ROOT);
            if (!KIDS_AGE_BANDS.contains(normalized)) {
                throw badRequest("unknown kidsAgeBand: " + normalized);
            }
            bands.add(normalized);
        }
        return List.copyOf(bands);
    }

    private static List<String> parseTokens(List<String> raw) {
        List<String> tokens = new ArrayList<>();
        if (raw == null) {
            return tokens;
        }
        for (String value : raw) {
            if (value == null) {
                continue;
            }
            for (String part : value.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    tokens.add(trimmed);
                }
            }
        }
        return tokens;
    }

    private static double requireCoordinate(Double value, String field, double min, double max) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            throw badRequest(field + " is required");
        }
        if (value < min || value > max) {
            throw badRequest(field + " out of range");
        }
        return value;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }
}

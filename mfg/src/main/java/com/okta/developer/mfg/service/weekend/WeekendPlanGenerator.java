package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.weekend.StackingPolicy.StackingDecision;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Pure deterministic weekend plan generator.
 *
 * <p>Pipeline: offers are grouped by (weekend category, merchant, branch) and resolved through {@link StackingPolicy}.
 * For each plan, the generator evaluates every unused candidate as a seed, greedily adds up to {@code stopsPerPlan}
 * distinct-category stops whose distance to the growing cluster centroid stays within
 * {@code min(radiusKm * 1000, 5000)} metres, and keeps the seed whose cluster has the most stops (tie-break: total
 * saving desc, total user distance asc, seed rank). Selected offers are marked used globally so plans differ and no
 * offer repeats across plans. Stops are ordered by brute-force path minimisation from the user's location (<= 4 stops)
 * with a deterministic offer-id tie-break; {@code totalDistanceMetres} sums the user-to-first-stop leg plus consecutive
 * stop legs. Missing prices never become invented costs; totals sum known values and carry completeness flags.
 */
@Component
public class WeekendPlanGenerator {

    static final double MAX_CLUSTER_RADIUS_METRES = 5_000d;
    private static final double EARTH_RADIUS_METRES = 6_371_000d;
    private static final double TIE_EPSILON = 1e-6;

    private static final Comparator<StackingDecision> OPTION_RANK = Comparator
        .<StackingDecision, BigDecimal>comparing(decision -> decision.primary().estimatedSaving(), Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(decision -> decision.primary().distanceFromUserMetres(), Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(decision -> decision.primary().offer().id(), Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(decision -> decision.primary().offer().offerKey(), Comparator.nullsLast(Comparator.naturalOrder()));

    public List<WeekendPlanResponse.Plan> generate(
        List<WeekendCandidate> candidates,
        List<WeekendCategory> requestedCategories,
        double userLatitude,
        double userLongitude,
        int radiusKm,
        int planCount,
        int stopsPerPlan,
        BigDecimal budget
    ) {
        if (candidates == null || candidates.isEmpty() || requestedCategories == null || requestedCategories.isEmpty()) {
            return List.of();
        }
        List<WeekendCandidate> orderedCandidates = new ArrayList<>();
        for (WeekendCandidate candidate : candidates) {
            if (candidate != null && requestedCategories.contains(candidate.category())) {
                orderedCandidates.add(candidate);
            }
        }
        orderedCandidates.sort(
            Comparator
                .comparing((WeekendCandidate candidate) -> candidate.category().ordinal())
                .thenComparing(candidate -> candidate.offer().id(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(candidate -> candidate.offer().offerKey(), Comparator.nullsLast(Comparator.naturalOrder()))
        );
        Map<GroupKey, List<WeekendCandidate>> groups = new LinkedHashMap<>();
        for (WeekendCandidate candidate : orderedCandidates) {
            GroupKey key = new GroupKey(candidate.category(), merchantKey(candidate.offer()), candidate.offer().branchId());
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(candidate);
        }
        List<StackingDecision> options = new ArrayList<>(groups.size());
        for (List<WeekendCandidate> group : groups.values()) {
            options.add(StackingPolicy.decide(group));
        }
        if (options.isEmpty()) {
            return List.of();
        }

        double clusterThreshold = Math.min(radiusKm * 1000d, MAX_CLUSTER_RADIUS_METRES);
        Set<String> usedOffers = new HashSet<>();
        List<WeekendPlanResponse.Plan> plans = new ArrayList<>();
        for (int planNumber = 1; planNumber <= planCount; planNumber++) {
            List<StackingDecision> available = options
                .stream()
                .filter(option -> isAvailable(option, usedOffers))
                .sorted(OPTION_RANK)
                .toList();
            if (available.isEmpty()) {
                break;
            }
            Cluster bestCluster = null;
            for (StackingDecision seed : available) {
                Cluster candidateCluster = buildCluster(seed, available, stopsPerPlan, clusterThreshold);
                if (bestCluster == null || isBetterCluster(candidateCluster, bestCluster)) {
                    bestCluster = candidateCluster;
                }
            }
            if (bestCluster == null || bestCluster.stops().isEmpty()) {
                break;
            }
            for (StackingDecision decision : bestCluster.stops()) {
                for (WeekendCandidate candidate : decision.combined()) {
                    usedOffers.add(offerToken(candidate));
                }
            }
            List<StackingDecision> route = orderStops(bestCluster.stops(), userLatitude, userLongitude);
            List<WeekendPlanResponse.Stop> stops = toStops(route, userLatitude, userLongitude);
            int totalDistanceMetres = routeDistanceMetres(route, userLatitude, userLongitude);
            plans.add(toPlan(planNumber, stops, totalDistanceMetres, budget));
        }
        return List.copyOf(plans);
    }

    private static boolean isAvailable(StackingDecision decision, Set<String> usedOffers) {
        if (decision.combined() == null || decision.combined().isEmpty()) {
            return false;
        }
        for (WeekendCandidate candidate : decision.combined()) {
            if (usedOffers.contains(offerToken(candidate))) {
                return false;
            }
        }
        return true;
    }

    private static String offerToken(WeekendCandidate candidate) {
        if (candidate.offer().id() != null) {
            return "id:" + candidate.offer().id();
        }
        return "key:" + candidate.offer().offerKey() + ":" + candidate.latitude() + ":" + candidate.longitude();
    }

    private static String merchantKey(OfferSummary offer) {
        if (offer.merchantSlug() != null && !offer.merchantSlug().isBlank()) {
            return offer.merchantSlug();
        }
        if (offer.merchantNameEn() != null && !offer.merchantNameEn().isBlank()) {
            return offer.merchantNameEn();
        }
        return "offer:" + (offer.id() != null ? offer.id() : offer.offerKey());
    }

    private static Cluster buildCluster(
        StackingDecision seed,
        List<StackingDecision> available,
        int stopsPerPlan,
        double thresholdMetres
    ) {
        List<StackingDecision> stops = new ArrayList<>();
        stops.add(seed);
        Set<WeekendCategory> categories = new HashSet<>();
        categories.add(seed.primary().category());
        double sumLatitude = seed.primary().latitude();
        double sumLongitude = seed.primary().longitude();
        while (stops.size() < stopsPerPlan) {
            double centroidLatitude = sumLatitude / stops.size();
            double centroidLongitude = sumLongitude / stops.size();
            StackingDecision bestNext = null;
            double bestDistance = Double.MAX_VALUE;
            for (StackingDecision option : available) {
                WeekendCategory category = option.primary().category();
                if (categories.contains(category)) {
                    continue;
                }
                double distance = haversineMetres(
                    centroidLatitude,
                    centroidLongitude,
                    option.primary().latitude(),
                    option.primary().longitude()
                );
                if (distance > thresholdMetres) {
                    continue;
                }
                boolean closer = bestNext == null || distance < bestDistance - TIE_EPSILON;
                boolean tieBetter = bestNext != null &&
                    Math.abs(distance - bestDistance) <= TIE_EPSILON &&
                    OPTION_RANK.compare(option, bestNext) < 0;
                if (closer || tieBetter) {
                    bestNext = option;
                    bestDistance = distance;
                }
            }
            if (bestNext == null) {
                if (stops.size() >= 2) {
                    break;
                }
                // Issue #116 minimum: with at least two available categories, a one-stop cluster must fall back to
                // the nearest remaining-category offer even when it lies beyond the cluster threshold.
                for (StackingDecision option : available) {
                    WeekendCategory category = option.primary().category();
                    if (categories.contains(category)) {
                        continue;
                    }
                    double distance = haversineMetres(
                        centroidLatitude,
                        centroidLongitude,
                        option.primary().latitude(),
                        option.primary().longitude()
                    );
                    boolean closer = bestNext == null || distance < bestDistance - TIE_EPSILON;
                    boolean tieBetter = bestNext != null &&
                        Math.abs(distance - bestDistance) <= TIE_EPSILON &&
                        OPTION_RANK.compare(option, bestNext) < 0;
                    if (closer || tieBetter) {
                        bestNext = option;
                        bestDistance = distance;
                    }
                }
                if (bestNext == null) {
                    break;
                }
            }
            stops.add(bestNext);
            categories.add(bestNext.primary().category());
            sumLatitude += bestNext.primary().latitude();
            sumLongitude += bestNext.primary().longitude();
        }
        return new Cluster(List.copyOf(stops));
    }

    private static boolean isBetterCluster(Cluster candidate, Cluster current) {
        if (candidate.stops().size() != current.stops().size()) {
            return candidate.stops().size() > current.stops().size();
        }
        int savingCompare = savingSum(candidate.stops()).compareTo(savingSum(current.stops()));
        if (savingCompare != 0) {
            return savingCompare > 0;
        }
        double candidateDistance = userDistanceSum(candidate.stops());
        double currentDistance = userDistanceSum(current.stops());
        if (Math.abs(candidateDistance - currentDistance) > TIE_EPSILON) {
            return candidateDistance < currentDistance;
        }
        return OPTION_RANK.compare(candidate.stops().get(0), current.stops().get(0)) < 0;
    }

    private static BigDecimal savingSum(List<StackingDecision> stops) {
        BigDecimal total = BigDecimal.ZERO;
        for (StackingDecision stop : stops) {
            if (stop.estimatedSaving() != null) {
                total = total.add(stop.estimatedSaving());
            }
        }
        return total;
    }

    private static double userDistanceSum(List<StackingDecision> stops) {
        double total = 0;
        for (StackingDecision stop : stops) {
            Integer distance = stop.primary().distanceFromUserMetres();
            if (distance != null) {
                total += distance;
            }
        }
        return total;
    }

    private static List<StackingDecision> orderStops(List<StackingDecision> stops, double userLatitude, double userLongitude) {
        int size = stops.size();
        if (size <= 1) {
            return List.copyOf(stops);
        }
        int[] indices = new int[size];
        for (int i = 0; i < size; i++) {
            indices[i] = i;
        }
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        do {
            double distance = routeDistanceMetresDouble(stops, indices, userLatitude, userLongitude);
            boolean better = best == null || distance < bestDistance - TIE_EPSILON;
            boolean tieBetter = best != null &&
                Math.abs(distance - bestDistance) <= TIE_EPSILON &&
                compareRoute(stops, indices, best) < 0;
            if (better || tieBetter) {
                best = indices.clone();
                bestDistance = distance;
            }
        } while (nextPermutation(indices));
        List<StackingDecision> ordered = new ArrayList<>(size);
        for (int index : best) {
            ordered.add(stops.get(index));
        }
        return List.copyOf(ordered);
    }

    private static double routeDistanceMetresDouble(
        List<StackingDecision> stops,
        int[] indices,
        double userLatitude,
        double userLongitude
    ) {
        double total = 0;
        double previousLatitude = userLatitude;
        double previousLongitude = userLongitude;
        for (int index : indices) {
            WeekendCandidate candidate = stops.get(index).primary();
            total += haversineMetres(previousLatitude, previousLongitude, candidate.latitude(), candidate.longitude());
            previousLatitude = candidate.latitude();
            previousLongitude = candidate.longitude();
        }
        return total;
    }

    private static int routeDistanceMetres(List<StackingDecision> ordered, double userLatitude, double userLongitude) {
        double total = 0;
        double previousLatitude = userLatitude;
        double previousLongitude = userLongitude;
        for (StackingDecision stop : ordered) {
            WeekendCandidate candidate = stop.primary();
            total += haversineMetres(previousLatitude, previousLongitude, candidate.latitude(), candidate.longitude());
            previousLatitude = candidate.latitude();
            previousLongitude = candidate.longitude();
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.round(total));
    }

    private static int compareRoute(List<StackingDecision> stops, int[] left, int[] right) {
        for (int i = 0; i < left.length; i++) {
            int compare = compareOffers(stops.get(left[i]).primary().offer(), stops.get(right[i]).primary().offer());
            if (compare != 0) {
                return compare;
            }
        }
        return 0;
    }

    private static int compareOffers(OfferSummary left, OfferSummary right) {
        int idCompare = compareNullable(left.id(), right.id());
        if (idCompare != 0) {
            return idCompare;
        }
        return compareNullable(left.offerKey(), right.offerKey());
    }

    private static <T extends Comparable<T>> int compareNullable(T left, T right) {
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

    private static boolean nextPermutation(int[] values) {
        int i = values.length - 2;
        while (i >= 0 && values[i] >= values[i + 1]) {
            i--;
        }
        if (i < 0) {
            return false;
        }
        int j = values.length - 1;
        while (values[j] <= values[i]) {
            j--;
        }
        int temp = values[i];
        values[i] = values[j];
        values[j] = temp;
        int left = i + 1;
        int right = values.length - 1;
        while (left < right) {
            temp = values[left];
            values[left] = values[right];
            values[right] = temp;
            left++;
            right--;
        }
        return true;
    }

    private static List<WeekendPlanResponse.Stop> toStops(
        List<StackingDecision> route,
        double userLatitude,
        double userLongitude
    ) {
        List<WeekendPlanResponse.Stop> stops = new ArrayList<>(route.size());
        for (int i = 0; i < route.size(); i++) {
            StackingDecision decision = route.get(i);
            WeekendCandidate primary = decision.primary();
            OfferSummary offer = primary.offer();
            int distanceFromUser = primary.distanceFromUserMetres() != null
                ? primary.distanceFromUserMetres()
                : (int) Math.round(haversineMetres(userLatitude, userLongitude, primary.latitude(), primary.longitude()));
            Integer distanceFromPrevious = null;
            if (i > 0) {
                WeekendCandidate previous = route.get(i - 1).primary();
                distanceFromPrevious = (int) Math.round(
                    haversineMetres(previous.latitude(), previous.longitude(), primary.latitude(), primary.longitude())
                );
            }
            stops.add(
                new WeekendPlanResponse.Stop(
                    i + 1,
                    primary.category(),
                    offer.id(),
                    offer.offerKey(),
                    offer.titleEn(),
                    offer.titleAr(),
                    offer.summaryEn(),
                    offer.summaryAr(),
                    offer.merchantSlug(),
                    offer.merchantNameEn(),
                    offer.merchantNameAr(),
                    offer.branchId(),
                    offer.branchAddressEn(),
                    offer.branchCity(),
                    primary.latitude(),
                    primary.longitude(),
                    distanceFromUser,
                    distanceFromPrevious,
                    offer.validFrom(),
                    offer.validTo(),
                    decision.expiresDuringWindow(),
                    offer.lastVerifiedAt(),
                    offer.sourceUrl(),
                    offer.deepLink(),
                    decision.estimatedCost(),
                    decision.estimatedSaving(),
                    decision.currency(),
                    offer.eligibilityKind() == null ? null : offer.eligibilityKind().name(),
                    offer.eligibilityTextEn(),
                    offer.eligibilityTextAr(),
                    decision.stackable(),
                    decision.stackingNote(),
                    decision.stackingNoteCode(),
                    decision.stackedOfferKeys()
                )
            );
        }
        return List.copyOf(stops);
    }

    private static WeekendPlanResponse.Plan toPlan(
        int planNumber,
        List<WeekendPlanResponse.Stop> stops,
        int totalDistanceMetres,
        BigDecimal budget
    ) {
        BigDecimal totalCost = null;
        BigDecimal totalSaving = null;
        boolean allCost = true;
        boolean allSaving = true;
        Set<String> currencies = new LinkedHashSet<>();
        for (WeekendPlanResponse.Stop stop : stops) {
            if (stop.estimatedCost() != null) {
                totalCost = totalCost == null ? stop.estimatedCost() : totalCost.add(stop.estimatedCost());
            } else {
                allCost = false;
            }
            if (stop.estimatedSaving() != null) {
                totalSaving = totalSaving == null ? stop.estimatedSaving() : totalSaving.add(stop.estimatedSaving());
            } else {
                allSaving = false;
            }
            if (stop.currency() != null && !stop.currency().isBlank()) {
                currencies.add(stop.currency());
            }
        }
        boolean costComplete = !stops.isEmpty() && allCost;
        boolean savingComplete = !stops.isEmpty() && allSaving;
        Boolean withinBudget = null;
        if (budget != null && costComplete && totalCost != null) {
            withinBudget = totalCost.compareTo(budget) <= 0;
        }
        String currency = currencies.size() == 1 ? currencies.iterator().next() : null;
        return new WeekendPlanResponse.Plan(
            planNumber,
            stops,
            totalCost,
            totalSaving,
            totalDistanceMetres,
            costComplete,
            savingComplete,
            withinBudget,
            currency
        );
    }

    static double haversineMetres(double latitude1, double longitude1, double latitude2, double longitude2) {
        double dLat = Math.toRadians(latitude2 - latitude1);
        double dLon = Math.toRadians(longitude2 - longitude1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1d, Math.sqrt(a)));
    }

    private record GroupKey(WeekendCategory category, String merchantKey, Long branchId) {}

    private record Cluster(List<StackingDecision> stops) {}
}

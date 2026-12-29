package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BranchSpatialRepository;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Runs one nearby search: resolves the market country and city scope from the centre, queries branch-matched,
 * city-scoped and online offers, then dedupes, ranks and limits each group.
 *
 * <p>Online offers are market-gated: when the centre resolves to no GCC country the online group is empty. Nearby
 * offers are purely proximity-driven - branch-matched and city-scoped rows are not market-filtered, so a user near a
 * border still sees the closest in-store offers. City-scoped rows have no branch coordinates, so their distance and
 * city name are taken from the registry city centroid.
 *
 * <p>The repository is over-fetched (up to three times the requested limit, capped at 600) so dedupe and ranking can
 * drop duplicates without starving the final list.
 */
@Service
public class OfferSearchService {

    private static final double EARTH_RADIUS_METRES = 6_371_000d;
    private static final int DEFAULT_SOURCE_PRIORITY = 100;
    private static final int MAX_WIDENED_LIMIT = 600;

    /** Lower source priority wins; ties break on freshness, closeness and id. */
    private static final Comparator<OfferSummary> RANK_ORDER = Comparator
        .comparingInt((OfferSummary offer) -> offer.sourcePriority() == null ? DEFAULT_SOURCE_PRIORITY : offer.sourcePriority())
        .thenComparing(OfferSummary::lastVerifiedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(OfferSummary::distanceMetres, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private static final Comparator<OfferSummary> NEARBY_ORDER = Comparator
        .comparing(OfferSummary::distanceMetres, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private static final Comparator<OfferSummary> ONLINE_ORDER = Comparator
        .comparing(OfferSummary::lastVerifiedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private final BranchSpatialRepository spatial;
    private final OfferLifecycleProperties properties;
    private final GeoMarketResolver marketResolver;
    private final CityRegistry cityRegistry;

    public OfferSearchService(
        BranchSpatialRepository spatial,
        OfferLifecycleProperties properties,
        GeoMarketResolver marketResolver,
        CityRegistry cityRegistry
    ) {
        this.spatial = spatial;
        this.properties = properties;
        this.marketResolver = marketResolver;
        this.cityRegistry = cityRegistry;
    }

    public Mono<NearbySearchResponse> search(NearbyQuery query) {
        String country = marketResolver.resolveCountry(query.latitude(), query.longitude()).orElse("");
        Set<String> cityKeys = cityKeysWithin(query);
        NearbyQuery enriched = new NearbyQuery(
            query.latitude(),
            query.longitude(),
            query.radiusMetres(),
            query.eligibilityKind(),
            query.cardProductId(),
            query.limit(),
            query.categories(),
            query.q(),
            query.cardProductIds(),
            country,
            cityKeys
        );
        NearbyQuery widened = enriched.withLimit(widenedLimit(query.limit()));
        int ttl = properties.freshnessTtlDays();
        int limit = query.limit();

        Flux<OfferSummary> branch = spatial.findNearby(widened, ttl);
        Flux<OfferSummary> cityScoped = cityKeys.isEmpty()
            ? Flux.empty()
            : spatial.findCityScoped(widened, ttl).map(row -> withCityScope(row, query));
        Mono<List<OfferSummary>> nearbyMono = branch
            .concatWith(cityScoped)
            .collectList()
            .map(list -> finalizeNearby(list, limit));

        Mono<List<OfferSummary>> onlineMono = country.isBlank()
            ? Mono.just(List.of())
            : spatial.findOnline(widened, ttl).collectList().map(list -> finalizeOnline(list, limit));

        return Mono.zip(
            nearbyMono,
            onlineMono,
            (nearby, online) ->
                new NearbySearchResponse(nearby, online, query.latitude(), query.longitude(), query.radiusMetres())
        );
    }

    private Set<String> cityKeysWithin(NearbyQuery query) {
        Set<String> keys = new LinkedHashSet<>();
        for (CityRegistry.City city : cityRegistry.cities()) {
            if (
                haversineMetres(query.latitude(), query.longitude(), city.latitude(), city.longitude()) <=
                query.radiusMetres()
            ) {
                keys.add(city.key());
            }
        }
        return keys;
    }

    private static int widenedLimit(int limit) {
        long widened = Math.max((long) limit, (long) limit * 3L);
        return (int) Math.min(MAX_WIDENED_LIMIT, widened);
    }

    private OfferSummary withCityScope(OfferSummary row, NearbyQuery query) {
        CityRegistry.City city = row.cityKey() == null ? null : cityRegistry.byKey(row.cityKey()).orElse(null);
        if (city == null) {
            return row;
        }
        double distance = haversineMetres(query.latitude(), query.longitude(), city.latitude(), city.longitude());
        return new OfferSummary(
            row.id(),
            row.offerKey(),
            row.titleEn(),
            row.titleAr(),
            row.summaryEn(),
            row.summaryAr(),
            row.category(),
            row.channel(),
            row.condition(),
            row.price(),
            row.originalPrice(),
            row.currency(),
            row.flyerUrl(),
            row.flyerPages(),
            row.merchantSlug(),
            row.merchantNameEn(),
            row.merchantNameAr(),
            row.branchId(),
            row.branchAddressEn(),
            city.nameEn(),
            distance,
            row.sourceUrl(),
            row.lastVerifiedAt(),
            row.confidence(),
            row.deepLink(),
            row.eligibilityKind(),
            row.eligibilityTextEn(),
            row.eligibilityTextAr(),
            row.validFrom(),
            row.validTo(),
            row.branchLatitude(),
            row.branchLongitude(),
            row.promoCode(),
            row.benefitType(),
            row.benefitValue(),
            row.countryCode(),
            row.marketScope(),
            row.cityKey(),
            row.sourceName(),
            row.sourceLicense(),
            row.sourceAttributionUrl(),
            row.sourcePriority(),
            row.dedupeKey(),
            row.lastObservedAt(),
            row.sourceId()
        );
    }

    private static List<OfferSummary> finalizeNearby(List<OfferSummary> rows, int limit) {
        List<OfferSummary> deduped = dedupeByRank(rows);
        deduped.sort(NEARBY_ORDER);
        return limit(deduped, limit);
    }

    private static List<OfferSummary> finalizeOnline(List<OfferSummary> rows, int limit) {
        List<OfferSummary> deduped = dedupeByRank(rows);
        deduped.sort(ONLINE_ORDER);
        return limit(deduped, limit);
    }

    /**
     * Picks one winner per dedupe key: the row that sorts first under {@link #RANK_ORDER}. Returns the winners as a
     * mutable list for the caller's final ordering; the caller sorts them deterministically.
     */
    private static List<OfferSummary> dedupeByRank(List<OfferSummary> rows) {
        List<OfferSummary> ranked = new ArrayList<>(rows);
        ranked.sort(RANK_ORDER);
        Map<String, OfferSummary> winners = new LinkedHashMap<>();
        for (OfferSummary row : ranked) {
            winners.putIfAbsent(dedupeKey(row), row);
        }
        return new ArrayList<>(winners.values());
    }

    private static List<OfferSummary> limit(List<OfferSummary> rows, int limit) {
        if (limit >= 0 && rows.size() > limit) {
            return List.copyOf(rows.subList(0, limit));
        }
        return List.copyOf(rows);
    }

    private static String dedupeKey(OfferSummary offer) {
        String key = offer.dedupeKey();
        if (key != null && !key.isBlank()) {
            return key.trim();
        }
        return "id:" + offer.id();
    }

    private static double haversineMetres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1d, Math.sqrt(a)));
    }
}

package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Nearby business lookup for business matching. Internal branches are read from the live tables and, when the
 * Overpass provider is enabled, merged with Overpass places from {@link OverpassPlaceService}. An OSM place that is
 * equivalent to an internal branch (same brand key or normalized name within 150 metres) is dropped in favour of the
 * internal row, and the merged result is sorted by distance ascending.
 *
 * <p>The lookup is advisory: a provider or database failure must never fail the caller's search, so errors are
 * replaced with whatever source still succeeded, or an empty list.
 */
@Service
public class NearbyBusinessService {

    private static final double EQUIVALENCE_RADIUS_METRES = 150.0;
    private static final double EARTH_RADIUS_METRES = 6_371_000.0;

    private static final Comparator<BusinessPlace> BY_DISTANCE = Comparator.comparing(
        BusinessPlace::distanceMetres,
        Comparator.nullsLast(Comparator.naturalOrder())
    );

    private final NearbyBusinessRepository repository;
    private final NearbyProperties properties;
    private final OverpassPlaceService overpassPlaceService;

    public NearbyBusinessService(
        NearbyBusinessRepository repository,
        NearbyProperties properties,
        OverpassPlaceService overpassPlaceService
    ) {
        this.repository = repository;
        this.properties = properties;
        this.overpassPlaceService = overpassPlaceService;
    }

    /**
     * Returns the nearby business places within {@code radiusMetres}, nearest first. Always completes with a list:
     * an empty list when there are no places or when every lookup fails.
     */
    public Mono<List<BusinessPlace>> findWithin(double latitude, double longitude, int radiusMetres) {
        Mono<List<BusinessPlace>> internal = Flux
            .defer(() -> repository.findInternalBranches(latitude, longitude, radiusMetres))
            .collectList()
            .onErrorResume(error -> Mono.just(List.of()));
        Mono<List<BusinessPlace>> overpass = properties.overpass().enabled()
            ? overpassPlaceService
                .findPlaces(latitude, longitude, radiusMetres)
                .onErrorResume(error -> Mono.just(List.of()))
            : Mono.just(List.of());
        return Mono.zip(internal, overpass)
            .map(tuple -> merge(tuple.getT1(), tuple.getT2(), latitude, longitude, radiusMetres))
            .onErrorResume(error -> Mono.just(List.of()));
    }

    /**
     * Returns only the internal branches within {@code radiusMetres}, nearest first. Never calls the Overpass provider,
     * so it is safe on request paths where an external lookup must not add latency.
     */
    public Mono<List<BusinessPlace>> findWithinLocalBranches(double latitude, double longitude, int radiusMetres) {
        return Flux
            .defer(() -> repository.findInternalBranches(latitude, longitude, radiusMetres))
            .collectList()
            .map(internal -> merge(internal, List.of(), latitude, longitude, radiusMetres))
            .onErrorResume(error -> Mono.just(List.of()));
    }

    private static List<BusinessPlace> merge(
        List<BusinessPlace> internal,
        List<BusinessPlace> overpass,
        double latitude,
        double longitude,
        int radiusMetres
    ) {
        List<BusinessPlace> merged = new ArrayList<>(internal);
        for (BusinessPlace osm : overpass) {
            BusinessPlace located = withDistance(osm, latitude, longitude, radiusMetres);
            if (located == null) {
                continue;
            }
            boolean equivalent = internal.stream().anyMatch(branch -> isEquivalent(branch, located));
            if (!equivalent) {
                merged.add(located);
            }
        }
        merged.sort(BY_DISTANCE);
        return List.copyOf(merged);
    }

    private static BusinessPlace withDistance(BusinessPlace place, double latitude, double longitude, int radiusMetres) {
        if (place.latitude() == null || place.longitude() == null) {
            return place;
        }
        double distance = haversineMetres(latitude, longitude, place.latitude(), place.longitude());
        if (distance > radiusMetres) {
            return null;
        }
        return new BusinessPlace(
            place.id(),
            place.branchId(),
            place.osmType(),
            place.osmId(),
            place.nameEn(),
            place.nameAr(),
            place.normalizedName(),
            place.brandKey(),
            place.categoryCode(),
            place.websiteHost(),
            place.addressText(),
            place.cityKey(),
            place.latitude(),
            place.longitude(),
            place.source(),
            distance
        );
    }

    private static boolean isEquivalent(BusinessPlace internal, BusinessPlace osm) {
        boolean sameBrand =
            internal.brandKey() != null &&
            !internal.brandKey().isBlank() &&
            osm.brandKey() != null &&
            !osm.brandKey().isBlank() &&
            internal.brandKey().equalsIgnoreCase(osm.brandKey());
        boolean sameName =
            internal.normalizedName() != null &&
            !internal.normalizedName().isBlank() &&
            osm.normalizedName() != null &&
            !osm.normalizedName().isBlank() &&
            internal.normalizedName().equalsIgnoreCase(osm.normalizedName());
        if (!sameBrand && !sameName) {
            return false;
        }
        if (
            internal.latitude() == null ||
            internal.longitude() == null ||
            osm.latitude() == null ||
            osm.longitude() == null
        ) {
            return false;
        }
        return (
            haversineMetres(internal.latitude(), internal.longitude(), osm.latitude(), osm.longitude()) <=
            EQUIVALENCE_RADIUS_METRES
        );
    }

    private static double haversineMetres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double sinLat = Math.sin(dLat / 2);
        double sinLon = Math.sin(dLon / 2);
        double a =
            sinLat * sinLat + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * sinLon * sinLon;
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}

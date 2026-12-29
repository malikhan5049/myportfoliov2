package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.CityBoundaryRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Resolves whether a point lies inside a city. When the city has a stored boundary, point-in-polygon decides and the
 * centre fallback is never used; otherwise the nearest {@link CityRegistry} centre is measured with the haversine
 * distance and the point counts as inside when that nearest city is the requested one and lies within
 * {@code mfg.nearby.city-fallback-radius-metres}.
 */
@Service
public class CityResolver {

    private static final double EARTH_RADIUS_METRES = 6_371_000d;

    private final CityBoundaryRepository boundaries;
    private final CityRegistry cities;
    private final NearbyProperties properties;

    public CityResolver(CityBoundaryRepository boundaries, CityRegistry cities, NearbyProperties properties) {
        this.boundaries = boundaries;
        this.cities = cities;
        this.properties = properties;
    }

    public Mono<CityResolution> resolve(String cityKey, double latitude, double longitude) {
        return boundaries
            .findCityKeysWithBoundary()
            .any(existing -> existing.equals(cityKey))
            .defaultIfEmpty(false)
            .flatMap(hasBoundary -> {
                if (hasBoundary) {
                    return boundaries
                        .isInsideCity(cityKey, latitude, longitude)
                        .map(inside -> new CityResolution(cityKey, Boolean.TRUE.equals(inside), false));
                }
                return Mono.just(resolveByCentre(cityKey, latitude, longitude));
            });
    }

    private CityResolution resolveByCentre(String cityKey, double latitude, double longitude) {
        CityRegistry.City nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (CityRegistry.City city : cities.cities()) {
            double distance = haversineMetres(latitude, longitude, city.latitude(), city.longitude());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = city;
            }
        }
        boolean inside =
            nearest != null && nearest.key().equals(cityKey) && nearestDistance <= properties.cityFallbackRadiusMetres();
        return new CityResolution(cityKey, inside, inside);
    }

    static double haversineMetres(double latitude1, double longitude1, double latitude2, double longitude2) {
        double dLat = Math.toRadians(latitude2 - latitude1);
        double dLon = Math.toRadians(longitude2 - longitude1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(latitude1)) *
                    Math.cos(Math.toRadians(latitude2)) *
                    Math.sin(dLon / 2) *
                    Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1.0d, Math.sqrt(a)));
    }

    public record CityResolution(String cityKey, boolean insideCity, boolean centreProximity) {}
}

package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.service.importer.CityRegistry.City;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Shared placement rules for the nationwide per-city CORE floor: a physical CORE offer counts for a target city only
 * when its city equals the registry English name and its coordinates sit within 10 km of the city centre, or when a
 * merchant-wide offer's merchant has a verified branch in that exact city. Matching-city placement keeps adjacent
 * cities such as Khobar and Dhahran from cross-counting.
 */
public final class SeedPlacement {

    public static final double MAX_DISTANCE_M = 10_000d;
    private static final double EARTH_RADIUS_M = 6_371_000d;

    private SeedPlacement() {}

    public static double distanceMetres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return EARTH_RADIUS_M * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static boolean isVerifiedBranch(CsvRow branch, City target, CityRegistry registry) {
        String city = branch.get("city").trim();
        if (!registry.isValidNameEn(city) || !city.equals(target.nameEn())) {
            return false;
        }
        if (branch.get("source_url").trim().isEmpty()) {
            return false;
        }
        double[] coords = coords(branch);
        return coords != null && distanceMetres(coords[0], coords[1], target.latitude(), target.longitude()) <= MAX_DISTANCE_M;
    }

    public static boolean physicalCountsForCity(
        String rowCity,
        Double latitude,
        Double longitude,
        String merchantSlug,
        City target,
        List<CsvRow> branchRows,
        CityRegistry registry
    ) {
        if (latitude != null || longitude != null) {
            if (latitude == null || longitude == null) {
                return false;
            }
            String city = rowCity == null ? null : rowCity.trim();
            return target.nameEn().equals(city) && distanceMetres(latitude, longitude, target.latitude(), target.longitude()) <= MAX_DISTANCE_M;
        }
        if (merchantSlug == null) {
            return false;
        }
        return branchRows
            .stream()
            .filter(branch -> branch.get("merchant_slug").trim().equals(merchantSlug))
            .anyMatch(branch -> isVerifiedBranch(branch, target, registry));
    }

    public static boolean countsForCity(OfferDraft row, City target, CityRegistry registry, List<CsvRow> branchRows) {
        if (row.channel() == OfferChannel.ONLINE) {
            return true;
        }
        return physicalCountsForCity(row.city(), row.latitude(), row.longitude(), row.merchantSlug(), target, branchRows, registry);
    }

    public static boolean isPlaceableIn(OfferDraft row, City target, CityRegistry registry, List<CsvRow> branchRows) {
        if (row.channel() == OfferChannel.ONLINE) {
            return false;
        }
        return physicalCountsForCity(row.city(), row.latitude(), row.longitude(), row.merchantSlug(), target, branchRows, registry);
    }

    public static Optional<City> placeableCity(OfferDraft row, CityRegistry registry, List<CsvRow> branchRows) {
        return registry.cities().stream().filter(city -> isPlaceableIn(row, city, registry, branchRows)).findFirst();
    }

    public static Map<String, Integer> servableCounts(CityRegistry registry, List<OfferDraft> core, List<CsvRow> branchRows) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (City city : registry.cities()) {
            int count = (int) core.stream().filter(row -> countsForCity(row, city, registry, branchRows)).count();
            counts.put(city.key(), count);
        }
        return counts;
    }

    public static Map<String, Integer> physicalCounts(CityRegistry registry, List<OfferDraft> core, List<CsvRow> branchRows) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (City city : registry.cities()) {
            int count = (int) core.stream().filter(row -> isPlaceableIn(row, city, registry, branchRows)).count();
            counts.put(city.key(), count);
        }
        return counts;
    }

    private static double[] coords(CsvRow branch) {
        String lat = branch.get("latitude").trim();
        String lon = branch.get("longitude").trim();
        if (lat.isEmpty() || lon.isEmpty()) {
            return null;
        }
        try {
            double latitude = Double.parseDouble(lat);
            double longitude = Double.parseDouble(lon);
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
                return null;
            }
            return new double[] { latitude, longitude };
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

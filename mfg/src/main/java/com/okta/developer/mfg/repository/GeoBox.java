package com.okta.developer.mfg.repository;

/**
 * The latitude/longitude prefilter box around a search centre. It is a superset of the radius circle at every
 * latitude except the poles, which is what lets the bounding-box operator narrow the index scan while
 * {@code ST_DWithin} stays the exact filter.
 *
 * <p>The longitude delta is divided by {@code cos(latitude)}: a degree of longitude is shorter than a degree of
 * latitude away from the equator, so a box built from one degree value would only be about 9 km wide in longitude
 * at Riyadh's latitude and silently drop branches between 9 and 10 km east or west.
 */
public record GeoBox(double minLat, double maxLat, double minLon, double maxLon) {
    private static final double METRES_PER_DEGREE_LATITUDE = 111_320.0;

    public static GeoBox around(double latitude, double longitude, int radiusMetres) {
        double latDelta = radiusMetres / METRES_PER_DEGREE_LATITUDE;
        double lonDelta = radiusMetres / (METRES_PER_DEGREE_LATITUDE * Math.cos(Math.toRadians(latitude)));
        return new GeoBox(latitude - latDelta, latitude + latDelta, longitude - lonDelta, longitude + lonDelta);
    }
}

package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GeoBoxTest {

    @Test
    void a_ten_km_box_contains_a_point_nine_point_nine_km_due_east() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double lonNinePointNineKmEast = 46.6753 + 9_900.0 / (111_320.0 * Math.cos(Math.toRadians(24.7136)));
        assertThat(lonNinePointNineKmEast).isBetween(box.minLon(), box.maxLon());
    }

    @Test
    void a_ten_km_box_excludes_a_point_ten_point_one_km_due_east() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double lonTenPointOneKmEast = 46.6753 + 10_100.0 / (111_320.0 * Math.cos(Math.toRadians(24.7136)));
        assertThat(lonTenPointOneKmEast).isGreaterThan(box.maxLon());
    }

    @Test
    void latitude_and_longitude_deltas_differ_at_this_latitude() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double latDelta = box.maxLat() - 24.7136;
        double lonDelta = box.maxLon() - 46.6753;
        assertThat(lonDelta).isGreaterThan(latDelta);
    }
}

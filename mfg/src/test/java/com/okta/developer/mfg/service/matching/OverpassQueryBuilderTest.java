package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.repository.GeoBox;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class OverpassQueryBuilderTest {

    private static final GeoBox RIYADH_BOX = new GeoBox(24.6, 24.8, 46.5, 46.8);
    private static final String RIYADH_BBOX = "(24.6,46.5,24.8,46.8)";

    @Test
    void builds_overpass_ql_for_all_location_categories_and_bbox() {
        String query = OverpassQueryBuilder.build(RIYADH_BOX);

        assertThat(query).startsWith("[out:json][timeout:4];");
        assertThat(query).contains("nwr[\"name\"][\"shop\"]" + RIYADH_BBOX + ";");
        assertThat(query).contains(
            "nwr[\"name\"][\"amenity\"~\"restaurant|cafe|fast_food|school|college|cinema|pharmacy|fuel\"]" + RIYADH_BBOX + ";"
        );
        assertThat(query).contains("nwr[\"name\"][\"office\"]" + RIYADH_BBOX + ";");
        assertThat(query).contains("nwr[\"name\"][\"leisure\"]" + RIYADH_BBOX + ";");
        assertThat(query).contains("nwr[\"name\"][\"craft\"]" + RIYADH_BBOX + ";");
        assertThat(query).contains("(\n").contains(");\nout center tags;");
        assertThat(query).endsWith("out center tags;");
    }

    @Test
    void formats_bbox_with_locale_independent_decimal_separator() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);

            String query = OverpassQueryBuilder.build(RIYADH_BOX);

            assertThat(query).contains(RIYADH_BBOX).doesNotContain("24,6");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void orders_bbox_coordinates_as_south_west_north_east() {
        String query = OverpassQueryBuilder.build(new GeoBox(10.1, 10.9, 20.2, 20.8));

        assertThat(query).contains("(10.1,20.2,10.9,20.8)");
    }

    @Test
    void rejects_null_box() {
        assertThatThrownBy(() -> OverpassQueryBuilder.build(null)).isInstanceOf(IllegalArgumentException.class);
    }
}

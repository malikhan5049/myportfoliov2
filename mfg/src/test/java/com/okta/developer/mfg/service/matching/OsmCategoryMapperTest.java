package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OsmCategoryMapperTest {

    private static Stream<Arguments> mappings() {
        return Stream.of(
            Arguments.of(Map.of("shop", "supermarket"), "food_drink.grocery"),
            Arguments.of(Map.of("shop", "convenience"), "food_drink.grocery"),
            Arguments.of(Map.of("shop", "bakery"), "food_drink.bakery"),
            Arguments.of(Map.of("amenity", "restaurant"), "food_drink.dining"),
            Arguments.of(Map.of("amenity", "fast_food"), "food_drink.dining"),
            Arguments.of(Map.of("amenity", "cafe"), "food_drink.cafe"),
            Arguments.of(Map.of("shop", "electronics"), "shopping.electronics"),
            Arguments.of(Map.of("shop", "mobile_phone"), "shopping.electronics"),
            Arguments.of(Map.of("shop", "clothes"), "shopping.fashion"),
            Arguments.of(Map.of("shop", "mall"), "shopping.general"),
            Arguments.of(Map.of("shop", "department_store"), "shopping.general"),
            Arguments.of(Map.of("shop", "furniture"), "shopping.home_goods"),
            Arguments.of(Map.of("shop", "toys"), "shopping.kids_products"),
            Arguments.of(Map.of("shop", "car_repair"), "automotive.maintenance"),
            Arguments.of(Map.of("shop", "car"), "automotive.car_deals"),
            Arguments.of(Map.of("amenity", "fuel"), "automotive.fuel"),
            Arguments.of(Map.of("amenity", "school"), "education_family.schools"),
            Arguments.of(Map.of("amenity", "college"), "education_family.classes"),
            Arguments.of(Map.of("amenity", "pharmacy"), "health_beauty.pharmacy"),
            Arguments.of(Map.of("amenity", "cinema"), "entertainment.cinema"),
            Arguments.of(Map.of("office", "bank"), "finance.banking"),
            Arguments.of(Map.of("office", "telecom"), "telecom.general"),
            Arguments.of(Map.of("leisure", "fitness_centre"), "health_beauty.fitness"),
            Arguments.of(Map.of("shop", "travel_agency"), "travel.general"),
            Arguments.of(Map.of("craft", "carpenter"), "home_services.maintenance")
        );
    }

    @ParameterizedTest
    @MethodSource("mappings")
    void maps_known_osm_tags_to_taxonomy_v1_domain_codes(Map<String, String> tags, String expected) {
        assertThat(OsmCategoryMapper.toTaxonomyCode(tags)).isEqualTo(expected);
    }

    @Test
    void every_known_mapping_returns_a_taxonomy_v1_domain_code_shape() {
        mappings()
            .map(arguments -> (String) arguments.get()[1])
            .forEach(code -> assertThat(code).matches("^[a-z_]+\\.[a-z_]+$"));
    }

    @Test
    void craft_values_all_map_to_home_services_maintenance() {
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("craft", "electrician"))).isEqualTo("home_services.maintenance");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("craft", "plumber"))).isEqualTo("home_services.maintenance");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("craft", "tailor"))).isEqualTo("home_services.maintenance");
    }

    @Test
    void unknown_shop_value_falls_back_to_other_general() {
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("shop", "unknown_shop"))).isEqualTo("other.general");
    }

    @Test
    void empty_null_or_unmapped_tags_fall_back_to_other_general() {
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of())).isEqualTo("other.general");
        assertThat(OsmCategoryMapper.toTaxonomyCode(null)).isEqualTo("other.general");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("amenity", "place_of_worship"))).isEqualTo("other.general");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("shop", " "))).isEqualTo("other.general");
    }

    @Test
    void checks_keys_in_priority_order_shop_then_amenity_then_office_then_leisure_then_craft() {
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("shop", "supermarket", "amenity", "restaurant")))
            .isEqualTo("food_drink.grocery");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("amenity", "cafe", "office", "bank"))).isEqualTo("food_drink.cafe");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("office", "bank", "leisure", "fitness_centre")))
            .isEqualTo("finance.banking");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("leisure", "fitness_centre", "craft", "carpenter")))
            .isEqualTo("health_beauty.fitness");
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("shop", "unknown_shop", "amenity", "cafe")))
            .isEqualTo("food_drink.cafe");
    }

    @Test
    void trims_and_ignores_case_of_tag_values() {
        assertThat(OsmCategoryMapper.toTaxonomyCode(Map.of("amenity", " Restaurant "))).isEqualTo("food_drink.dining");
    }
}

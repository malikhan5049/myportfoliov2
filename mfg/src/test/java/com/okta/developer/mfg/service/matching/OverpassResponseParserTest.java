package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.repository.OsmPlaceRow;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class OverpassResponseParserTest {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private final OverpassResponseParser parser = new OverpassResponseParser(MAPPER);

    private static String fixture() {
        try (InputStream in = OverpassResponseParserTest.class.getResourceAsStream("/fixtures/offers/overpass-riyadh.json")) {
            assertThat(in).as("overpass-riyadh.json fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void parses_nodes_ways_and_relations_from_recorded_riyadh_fixture() {
        List<OsmPlaceRow> places = parser.parse(fixture());

        assertThat(places).hasSize(9);
        assertThat(places).extracting(OsmPlaceRow::osmType).contains("N", "W", "R");

        Map<Long, OsmPlaceRow> byId = places.stream().collect(Collectors.toMap(OsmPlaceRow::osmId, Function.identity()));

        OsmPlaceRow lulu = byId.get(1001L);
        assertThat(lulu).isNotNull();
        assertThat(lulu.osmType()).isEqualTo("N");
        assertThat(lulu.name()).isEqualTo("Lulu Hypermarket");
        assertThat(lulu.nameEn()).isEqualTo("Lulu Hypermarket");
        assertThat(lulu.nameAr()).isEqualTo("لولو هايبرماركت");
        assertThat(lulu.website()).isEqualTo("https://www.luluhypermarket.com");
        assertThat(lulu.addressText()).isEqualTo("King Fahd Road 12, Riyadh");
        assertThat(lulu.categoryCode()).isEqualTo("food_drink.grocery");
        assertThat(lulu.latitude()).isEqualTo(24.7136);
        assertThat(lulu.longitude()).isEqualTo(46.6753);

        OsmPlaceRow restaurant = byId.get(2001L);
        assertThat(restaurant).isNotNull();
        assertThat(restaurant.osmType()).isEqualTo("W");
        assertThat(restaurant.latitude()).isEqualTo(24.72);
        assertThat(restaurant.longitude()).isEqualTo(46.68);
        assertThat(restaurant.website()).isEqualTo("https://albaik.com");
        assertThat(restaurant.addressText()).isEqualTo("Olaya Street, Riyadh");
        assertThat(restaurant.categoryCode()).isEqualTo("food_drink.dining");

        OsmPlaceRow jarir = byId.get(2002L);
        assertThat(jarir).isNotNull();
        assertThat(jarir.osmType()).isEqualTo("W");
        assertThat(jarir.latitude()).isEqualTo(24.74);
        assertThat(jarir.longitude()).isEqualTo(46.70);
        assertThat(jarir.website()).isEqualTo("https://www.jarir.com");
        assertThat(jarir.categoryCode()).isEqualTo("shopping.electronics");

        OsmPlaceRow school = byId.get(3001L);
        assertThat(school).isNotNull();
        assertThat(school.osmType()).isEqualTo("R");
        assertThat(school.latitude()).isEqualTo(24.75);
        assertThat(school.longitude()).isEqualTo(46.71);
        assertThat(school.categoryCode()).isEqualTo("education_family.schools");

        assertThat(byId.get(1002L).categoryCode()).isEqualTo("food_drink.cafe");
        assertThat(byId.get(1003L).categoryCode()).isEqualTo("health_beauty.pharmacy");
        assertThat(byId.get(1004L).categoryCode()).isEqualTo("automotive.maintenance");
        assertThat(byId.get(2003L).categoryCode()).isEqualTo("shopping.fashion");
        assertThat(byId.get(1005L).categoryCode()).isEqualTo("shopping.general");
    }

    @Test
    void skips_malformed_records_without_throwing() {
        List<OsmPlaceRow> places = parser.parse(fixture());

        assertThat(places).hasSize(9);
        assertThat(places)
            .extracting(OsmPlaceRow::osmId)
            .containsExactlyInAnyOrder(1001L, 1002L, 1003L, 1004L, 1005L, 2001L, 2002L, 2003L, 3001L);
        assertThat(places)
            .noneMatch(place ->
                place.osmId() == 2004L ||
                place.osmId() == 1006L ||
                place.osmId() == 1007L ||
                place.osmId() == 1008L ||
                place.osmId() == 3002L ||
                place.osmId() == 4001L
            );
    }

    @Test
    void skips_non_object_and_other_malformed_elements_without_throwing() {
        String body = """
            {"elements":[
              "not-an-object",
              {},
              {"type":"node","id":"not-a-number","lat":24.7,"lon":46.7,"tags":{"name":"Bad Id","shop":"bakery"}},
              {"type":"node","id":1,"lat":"24.7","lon":46.7,"tags":{"name":"String Geometry","shop":"bakery"}},
              {"type":"node","id":2,"lat":24.7,"lon":46.7,"tags":{"name":"   ","shop":"bakery"}},
              {"type":"node","id":3,"lat":24.7,"lon":46.7,"tags":{"name":"Valid Bakery","shop":"bakery"}}
            ]}
            """;

        List<OsmPlaceRow> places = parser.parse(body);

        assertThat(places).hasSize(1);
        assertThat(places.get(0).osmId()).isEqualTo(3L);
        assertThat(places.get(0).name()).isEqualTo("Valid Bakery");
        assertThat(places.get(0).categoryCode()).isEqualTo("food_drink.bakery");
        assertThat(places.get(0).nameEn()).isNull();
        assertThat(places.get(0).nameAr()).isNull();
        assertThat(places.get(0).website()).isNull();
        assertThat(places.get(0).addressText()).isNull();
    }

    @Test
    void throws_overpass_response_exception_on_non_json_body() {
        assertThatThrownBy(() -> parser.parse("<html>bad gateway</html>")).isInstanceOf(OverpassResponseException.class);
    }

    @Test
    void throws_overpass_response_exception_when_body_is_blank_or_elements_missing() {
        assertThatThrownBy(() -> parser.parse("")).isInstanceOf(OverpassResponseException.class);
        assertThatThrownBy(() -> parser.parse(null)).isInstanceOf(OverpassResponseException.class);
        assertThatThrownBy(() -> parser.parse("[]")).isInstanceOf(OverpassResponseException.class);
        assertThatThrownBy(() -> parser.parse("{\"version\":0.6}")).isInstanceOf(OverpassResponseException.class);
    }
}

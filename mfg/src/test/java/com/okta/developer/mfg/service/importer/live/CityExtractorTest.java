package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.service.importer.CityRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CityExtractorTest {

    private final CityExtractor extractor = new CityExtractor(new CityRegistry());

    private static String fixture(String name) {
        try (InputStream in = CityExtractorTest.class.getResourceAsStream("/fixtures/offers/" + name)) {
            assertThat(in).as("%s fixture on classpath", name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void oroodtoday_titles_yield_expected_cities() {
        List<RssItem> items = RssFeedParser.parse(fixture("oroodtoday.xml"));

        assertThat(extractor.findCities(items.get(0).title())).containsExactly("Dammam");
        assertThat(extractor.findCities(items.get(1).title())).containsExactlyInAnyOrder("Riyadh", "Al Ahsa", "Khobar");
        assertThat(extractor.findCities(items.get(2).title())).isEmpty();
    }

    @Test
    void saudi_car_english_titles_yield_no_city() {
        List<RssItem> items = RssFeedParser.parse(fixture("saudicaroffers.xml"));

        assertThat(extractor.findCities(items.get(0).title())).isEmpty();
        assertThat(extractor.findCities(items.get(1).title())).isEmpty();
    }

    @Test
    void matches_english_city_names_on_word_boundaries() {
        assertThat(extractor.findCities("Riyadh")).containsExactly("Riyadh");
        assertThat(extractor.findCities("Find offers in Riyadh today")).containsExactly("Riyadh");
        assertThat(extractor.findCities("Riyadhus")).isEmpty();
    }

    @Test
    void matches_arabic_city_in_description_and_curated_aliases() {
        List<RssItem> saudiOffers = RssFeedParser.parse(fixture("saudioffers.xml"));

        assertThat(extractor.findCities(saudiOffers.get(0).description())).containsExactly("Dammam");
        assertThat(extractor.findCities("عروض جيزان")).containsExactly("Jazan");
        assertThat(extractor.findCities("عروض في مَكَّة")).containsExactly("Mecca");
        assertThat(extractor.findCities("الاحساء")).containsExactly("Al Ahsa");
    }

    @Test
    void normalizes_arabic_and_returns_distinct_ordered_cities() {
        assertThat(extractor.findCities("الـدمـام")).containsExactly("Dammam");
        assertThat(extractor.findCities("مدينة الرياض", "عروض الرياض")).containsExactly("Riyadh");
        assertThat(extractor.findCities("الرياض والدمام")).containsExactly("Riyadh", "Dammam");
    }

    @Test
    void ignores_places_not_in_the_registry() {
        assertThat(extractor.findCities("عروض في حفر الباطن")).isEmpty();
        assertThat(extractor.findCities("عروض القصيم")).isEmpty();
    }
}

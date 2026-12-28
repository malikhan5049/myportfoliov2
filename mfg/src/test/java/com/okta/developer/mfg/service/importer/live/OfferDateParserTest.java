package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class OfferDateParserTest {

    private static String fixture(String name) {
        try (InputStream in = OfferDateParserTest.class.getResourceAsStream("/fixtures/offers/" + name)) {
            assertThat(in).as("%s fixture on classpath", name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void parses_arabic_date_after_arabic_expiry_keyword() {
        assertThat(OfferDateParser.parseEndDate("تنتهي العروض يوم الثلاثاء 29 ديسمبر 2026")).contains(LocalDate.of(2026, 12, 29));
    }

    @Test
    void parses_numeric_date_after_arabic_keyword() {
        assertThat(OfferDateParser.parseEndDate("ينتهي العرض حتى 31-12-2026")).contains(LocalDate.of(2026, 12, 31));
    }

    @Test
    void parses_iso_date_after_english_keyword() {
        assertThat(OfferDateParser.parseEndDate("ends 2027-01-15")).contains(LocalDate.of(2027, 1, 15));
    }

    @Test
    void requires_an_expiry_keyword_before_the_date() {
        assertThat(OfferDateParser.parseEndDate("28 ديسمبر 2026")).isEmpty();
        assertThat(OfferDateParser.parseEndDate("عروض 27-12-2026")).isEmpty();
        assertThat(OfferDateParser.parseEndDate("28 ديسمبر 2026 تنتهي")).isEmpty();
    }

    @Test
    void invalid_dates_yield_empty() {
        assertThat(OfferDateParser.parseEndDate("ends 31-02-2026")).isEmpty();
        assertThat(OfferDateParser.parseEndDate("ends 2026-02-30")).isEmpty();
        assertThat(OfferDateParser.parseEndDate("تنتهي 32 ديسمبر 2026")).isEmpty();
    }

    @Test
    void supports_other_formats_and_prefers_last_date_in_a_range() {
        assertThat(OfferDateParser.parseEndDate("expires 5/1/2027")).contains(LocalDate.of(2027, 1, 5));
        assertThat(OfferDateParser.parseEndDate("valid until 15 January 2027")).contains(LocalDate.of(2027, 1, 15));
        assertThat(OfferDateParser.parseEndDate("ينتهي العرض من 1 ديسمبر 2026 إلى 15 ديسمبر 2026")).contains(LocalDate.of(2026, 12, 15));
    }

    @Test
    void english_keywords_need_word_boundaries() {
        assertThat(OfferDateParser.parseEndDate("weekends 2027-01-15")).isEmpty();
    }

    @Test
    void reads_second_text_when_first_has_no_expiry() {
        assertThat(OfferDateParser.parseEndDate("عروض بنده", "ينتهي العرض حتى 31-12-2026")).contains(LocalDate.of(2026, 12, 31));
        assertThat(OfferDateParser.parseEndDate((String[]) null)).isEmpty();
    }

    @Test
    void extracts_all_dates_in_textual_order() {
        assertThat(OfferDateParser.extractDates("من 1 ديسمبر 2026 إلى 15 ديسمبر 2026")).containsExactly(
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 15)
        );
        assertThat(OfferDateParser.extractDates("ends 2026-02-30")).isEmpty();
        assertThat(OfferDateParser.extractDates("لا يوجد تاريخ")).isEmpty();
    }

    @Test
    void parses_fixture_description_validity() {
        List<RssItem> items = RssFeedParser.parse(fixture("oroodtoday.xml"));

        assertThat(OfferDateParser.parseEndDate(items.get(0).title(), items.get(0).description())).contains(LocalDate.of(2026, 12, 29));
        assertThat(OfferDateParser.parseEndDate(items.get(1).title(), items.get(1).description())).isEmpty();
        assertThat(OfferDateParser.parseEndDate(items.get(2).title(), items.get(2).description())).isEmpty();
    }
}

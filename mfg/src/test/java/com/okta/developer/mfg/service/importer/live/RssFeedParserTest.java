package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class RssFeedParserTest {

    private static String fixture(String name) {
        try (InputStream in = RssFeedParserTest.class.getResourceAsStream("/fixtures/offers/" + name)) {
            assertThat(in).as("%s fixture on classpath", name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void parses_oroodtoday_feed_items_with_cdata_description_and_categories() {
        List<RssItem> items = RssFeedParser.parse(fixture("oroodtoday.xml"));

        assertThat(items).hasSize(3);

        RssItem first = items.get(0);
        assertThat(first.index()).isZero();
        assertThat(first.title()).isEqualTo("عروض الدانوب الدمام الاثنين 28 ديسمبر 2026 | عروض ليومين فقط");
        assertThat(first.link()).isEqualTo(
            "https://www.3orod.today/saudi-arabia-offers/offers-danube-khobar/offers-danube-27-12-2026.html"
        );
        assertThat(first.guid()).isEqualTo("https://www.3orod.today/?p=567581");
        assertThat(first.pubDate()).isEqualTo("Sun, 27 Dec 2026 19:47:00 +0000");
        assertThat(first.categories()).containsExactly("عروض الدانوب الدمام", "عروض الدانوب الرياض");
        assertThat(first.description()).isEqualTo(
            "<p>عروض الدانوب الاثنين 28 ديسمبر 2026 لمدة يومين فقط وتضم تلفزيون سامسونج بسعر 1999 ريال. تنتهي العروض يوم الثلاثاء 29 ديسمبر 2026.</p>"
        );
        assertThat(OfferSourceSupport.plain(first.description())).doesNotContain("<p>").contains("عروض الدانوب");

        RssItem second = items.get(1);
        assertThat(second.index()).isEqualTo(1);
        assertThat(second.title()).isEqualTo("عروض مارك اند سيف الرياض والاحساء والخبر الاحد 27-12-2026 لمدة 3 ايام | اشتر بالجملة");
        assertThat(second.categories()).containsExactly("عروض مارك اند سيف السعودية");

        RssItem third = items.get(2);
        assertThat(third.index()).isEqualTo(2);
        assertThat(third.title()).isEqualTo("عروض بنده الاثنين 28 ديسمبر 2026 اليوم فقط | خلاط برايم بـ 49 ريال");
        assertThat(third.link()).isEqualTo("https://www.3orod.today/saudi-arabia-offers/panda/panda-offers-daily.html");
        assertThat(third.guid()).isEqualTo("https://www.3orod.today/?p=565844");
        assertThat(third.pubDate()).isEqualTo("Mon, 28 Dec 2026 08:10:13 +0000");
        assertThat(third.categories()).containsExactly("عروض بنده");
        assertThat(third.description()).isEqualTo(
            "<p>عروض بنده علي خلاط برايم بسعر 49 ريال بدلا من 129 ريال يوم الاثنين 28 ديسمبر 2026.</p>"
        );
    }

    @Test
    void parses_saudi_car_feed() {
        List<RssItem> items = RssFeedParser.parse(fixture("saudicaroffers.xml"));

        assertThat(items).hasSize(2);

        RssItem first = items.get(0);
        assertThat(first.index()).isZero();
        assertThat(first.title()).isEqualTo("Li Auto L9 Offer in Saudi Arabia");
        assertThat(first.link()).isEqualTo("https://saudicaroffers.com/li-auto-l9-offer-in-saudi-arabia/");
        assertThat(first.guid()).isEqualTo("https://saudicaroffers.com/?p=3216");
        assertThat(first.pubDate()).isEqualTo("Sat, 26 Dec 2026 01:24:49 +0000");
        assertThat(first.categories()).containsExactly("Li Auto");
        assertThat(first.description()).isEqualTo(
            "<p>Explore the 2026 Li Auto L9 in Saudi Arabia. Contact the dealer for the latest confirmed monthly instalment and finance terms.</p>"
        );

        RssItem second = items.get(1);
        assertThat(second.index()).isEqualTo(1);
        assertThat(second.title()).isEqualTo("Polestar 4 Offer in Saudi Arabia");
        assertThat(second.categories()).containsExactly("Polestar");
        assertThat(second.description()).isEqualTo("<p>Explore the 2026 Polestar 4 in Saudi Arabia.</p><p>SAR 242000 cash price only.</p>");
    }

    @Test
    void parses_saudi_offers_feed() {
        List<RssItem> items = RssFeedParser.parse(fixture("saudioffers.xml"));

        assertThat(items).hasSize(2);
        assertThat(items.get(0).title()).isEqualTo("عروض رامز الدمام الاثنين بصفحة واحدة 28 ديسمبر 2026 عروض طازجة");
        assertThat(items.get(0).categories()).containsExactly("عروض رامز الدمام");
        assertThat(items.get(1).title()).isEqualTo("عروض العثيم اليوم 28 ديسمبر 2026 – مهرجان الاثنين الطازج");
    }

    @Test
    void empty_channel_returns_empty_list() {
        assertThat(RssFeedParser.parse("<rss version=\"2.0\"><channel><title>Empty</title></channel></rss>")).isEmpty();
    }

    @Test
    void malformed_xml_throws_illegal_argument() {
        assertThatThrownBy(() -> RssFeedParser.parse("<rss><channel><item><title>broken</item></channel></rss>"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid RSS XML");
    }

    @Test
    void doctype_and_external_entities_are_rejected() {
        String xml =
            "<?xml version=\"1.0\"?>\n" +
            "<!DOCTYPE rss [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>\n" +
            "<rss version=\"2.0\"><channel><item><title>&xxe;</title></item></channel></rss>";

        assertThatThrownBy(() -> RssFeedParser.parse(xml))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid RSS XML");
    }

    @Test
    void rejects_blank_xml_missing_channel_and_non_rss_root() {
        assertThatThrownBy(() -> RssFeedParser.parse(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RssFeedParser.parse("<rss version=\"2.0\"></rss>")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RssFeedParser.parse("<feed><entry/></feed>")).isInstanceOf(IllegalArgumentException.class);
    }
}

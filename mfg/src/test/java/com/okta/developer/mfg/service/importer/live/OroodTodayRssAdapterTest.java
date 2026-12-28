package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SourceDescriptor;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.WarningCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

class OroodTodayRssAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://www.3orod.today/feed/";

    private static SourceConfig config() {
        SourceConfig config = new SourceConfig();
        config.setUrl(FEED_URL);
        config.setPriority(0);
        return config;
    }

    private static String fixture() {
        try (
            InputStream in = OroodTodayRssAdapterTest.class.getResourceAsStream("/fixtures/offers/oroodtoday.xml")
        ) {
            assertThat(in).as("oroodtoday fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static OroodTodayRssAdapter adapter(FeedHttpClient http) {
        return new OroodTodayRssAdapter(config(), http, CityRegistry.load(), CLOCK);
    }

    private static String rss(String items) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel><title>test</title>" +
            "<link>https://www.3orod.today</link><language>ar</language>" +
            items +
            "</channel></rss>";
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub(rss(""))).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("OROOD_TODAY");
        assertThat(defaults.displayName()).isEqualTo("3orod.today KSA Offers");
        assertThat(defaults.license()).isEqualTo("Public RSS");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://www.3orod.today/"));
        assertThat(defaults.priority()).isEqualTo(60);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new OroodTodayRssAdapter(
            configured,
            stub(rss("")),
            CityRegistry.load(),
            CLOCK
        )
            .descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_adapter() {
        OroodTodayRssSourceProvider provider = new OroodTodayRssSourceProvider(
            stub(fixture()),
            CityRegistry.load(),
            CLOCK
        );
        assertThat(provider.type()).isEqualTo("oroodtoday");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("OROOD_TODAY");

        OroodTodayRssSourceProvider fallback = new OroodTodayRssSourceProvider(stub(fixture()), null, null);
        assertThat(fallback.create(config()).descriptor().sourceId()).isEqualTo("OROOD_TODAY");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2, 3);
        assertThat(rows.get(0)).isInstanceOf(SourceRow.Valid.class);
        assertThat(rows.get(1)).isInstanceOf(SourceRow.Rejected.class);
        assertThat(rows.get(2)).isInstanceOf(SourceRow.Valid.class);

        SourceRow.Valid danube = (SourceRow.Valid) rows.get(0);
        OfferDraft danubeDraft = danube.draft();
        assertThat(danubeDraft.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("OROOD_TODAY", "https://www.3orod.today/?p=567581")
        );
        assertThat(danubeDraft.offerKey()).matches("orood-today:[0-9a-f]{24}");
        assertThat(danubeDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(danubeDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(danubeDraft.channel()).isEqualTo(OfferChannel.IN_STORE);
        assertThat(danubeDraft.countryCode()).isEqualTo("SA");
        assertThat(danubeDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(danubeDraft.currency()).isEqualTo("SAR");
        assertThat(danubeDraft.category()).isEqualTo(OfferCategory.GROCERY);
        assertThat(danubeDraft.sourceUrl()).isEqualTo(
            URI.create(
                "https://www.3orod.today/saudi-arabia-offers/offers-danube-khobar/offers-danube-27-12-2026.html"
            )
        );
        assertThat(danubeDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(danubeDraft.validTo()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(danubeDraft.validFrom()).isNull();
        assertThat(danubeDraft.city()).isEqualTo("Dammam");
        assertThat(danubeDraft.merchantSlug()).isEqualTo("danube");
        assertThat(danubeDraft.merchantNameEn()).isEqualTo("Danube");
        assertThat(danubeDraft.merchantNameAr()).isEqualTo("الدانوب");
        assertThat(danubeDraft.titleAr()).contains("الدانوب");
        assertThat(danubeDraft.titleEn()).isEqualTo(danubeDraft.titleAr());
        assertThat(danubeDraft.summaryEn()).contains("تنتهي العروض").doesNotContain("<p>");
        assertThat(danubeDraft.summaryAr()).isEqualTo(danubeDraft.summaryEn());
        assertThat(danubeDraft.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(danubeDraft.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(danubeDraft.priceSar()).isNull();
        assertThat(danubeDraft.flyerUrl()).isNull();
        assertThat(danubeDraft.latitude()).isNull();
        assertThat(danubeDraft.longitude()).isNull();
        assertThat(danubeDraft.promoCode()).isNull();
        assertThat(danubeDraft.benefitType()).isNull();
        assertThat(danubeDraft.benefitValue()).isNull();
        assertThat(danube.warnings()).isEmpty();

        SourceRow.Rejected multiCity = (SourceRow.Rejected) rows.get(1);
        assertThat(multiCity.reasons()).contains("AMBIGUOUS_CITY");
        assertThat(multiCity.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(multiCity.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("OROOD_TODAY", "https://www.3orod.today/?p=567541")
        );

        SourceRow.Valid panda = (SourceRow.Valid) rows.get(2);
        OfferDraft pandaDraft = panda.draft();
        assertThat(pandaDraft.city()).isNull();
        assertThat(pandaDraft.merchantSlug()).isEqualTo("panda");
        assertThat(pandaDraft.validTo()).isNull();
        assertThat(pandaDraft.category()).isEqualTo(OfferCategory.GROCERY);
        assertThat(pandaDraft.sourceUrl()).isEqualTo(
            URI.create("https://www.3orod.today/saudi-arabia-offers/panda/panda-offers-daily.html")
        );
        assertThat(pandaDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(pandaDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(pandaDraft.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(panda.warnings()).isEmpty();
    }

    @Test
    void rejects_expired_rows() {
        String body = rss(
            "<item><title>عروض الدانوب الدمام</title>" +
                "<link>https://www.3orod.today/saudi-arabia-offers/danube/offers-danube.html</link>" +
                "<guid>https://www.3orod.today/?p=7001</guid>" +
                "<pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate>" +
                "<description><![CDATA[<p>عروض الدانوب تنتهي العروض 20 ديسمبر 2020.</p>]]></description></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Rejected expired = (SourceRow.Rejected) rows.get(0);
        assertThat(expired.reasons()).containsExactly("EXPIRED");
        assertThat(expired.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
    }

    @Test
    void non_specific_link_stays_background_with_warning() {
        String body = rss(
            "<item><title>عروض بنده الرياض</title>" +
                "<link>https://www.3orod.today/</link>" +
                "<guid>https://www.3orod.today/?p=7002</guid>" +
                "<pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate>" +
                "<description><![CDATA[<p>عروض بنده.</p>]]></description></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(valid.draft().confidence()).isEqualTo(OfferConfidence.LOW);
        assertThat(valid.draft().sourceUrl()).isEqualTo(URI.create("https://www.3orod.today/"));
        assertThat(valid.draft().city()).isEqualTo("Riyadh");
        assertThat(valid.draft().merchantSlug()).isEqualTo("panda");
        assertThat(valid.warnings()).contains(WarningCode.NON_SPECIFIC_SOURCE_URL);
        assertThat(valid.warnings()).doesNotContain(WarningCode.MISSING_ARABIC);
    }

    @Test
    void english_only_title_warns_missing_arabic() {
        String body = rss(
            "<item><title>Panda offers 20% off today</title>" +
                "<link>https://www.3orod.today/saudi-arabia-offers/panda/panda-offers-daily.html</link>" +
                "<guid>https://www.3orod.today/?p=7003</guid>" +
                "<pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate>" +
                "<description>Panda weekly offers.</description></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().titleEn()).isEqualTo("Panda offers 20% off today");
        assertThat(valid.draft().titleAr()).isNull();
        assertThat(valid.draft().merchantSlug()).isEqualTo("panda");
        assertThat(valid.draft().city()).isNull();
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(valid.warnings()).contains(WarningCode.MISSING_ARABIC);
        assertThat(valid.warnings()).doesNotContain(WarningCode.NON_SPECIFIC_SOURCE_URL);
    }

    @Test
    void rejects_missing_title_invalid_pubdate_and_bad_links() {
        String body = rss(
            "<item><link>https://www.3orod.today/saudi-arabia-offers/a.html</link>" +
                "<guid>p1</guid><pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate></item>" +
                "<item><title>عروض بنده</title>" +
                "<link>https://www.3orod.today/saudi-arabia-offers/b.html</link>" +
                "<guid>p2</guid><pubDate>not a date</pubDate></item>" +
                "<item><title>عروض بنده</title><guid>p3</guid>" +
                "<pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate></item>" +
                "<item><title>عروض بنده</title><link>not a url</link>" +
                "<guid>p4</guid><pubDate>Mon, 28 Dec 2026 08:10:13 +0000</pubDate></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(4);
        assertThat(rows).allMatch(SourceRow.Rejected.class::isInstance);
        assertThat(((SourceRow.Rejected) rows.get(0)).reasons()).contains("MISSING_TITLE");
        assertThat(((SourceRow.Rejected) rows.get(0)).offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("OROOD_TODAY", "p1")
        );
        assertThat(((SourceRow.Rejected) rows.get(1)).reasons()).contains("INVALID_PUB_DATE");
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).contains("MISSING_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(3)).reasons()).contains("INVALID_SOURCE_URL");
    }

    @Test
    void malformed_xml_errors_the_stream() {
        Throwable malformed = catchThrowable(() ->
            adapter(stub("<rss><channel><item><title>oops</channel></rss>")).fetch().collectList().block()
        );
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("Invalid RSS XML");
    }

    @Test
    void http_errors_propagate() {
        FeedHttpClient failing = (url, timeout, maxBytes) -> Mono.error(new WebFeedClient.FeedHttpException(503, url));

        Throwable thrown = catchThrowable(() -> adapter(failing).fetch().collectList().block());

        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedHttpException.class);
    }
}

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

class SaudiOffersRssAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://saudi-offers.net/feed/";

    private static SourceConfig config() {
        SourceConfig config = new SourceConfig();
        config.setUrl(FEED_URL);
        config.setPriority(0);
        return config;
    }

    private static String fixture() {
        try (InputStream in = SaudiOffersRssAdapterTest.class.getResourceAsStream("/fixtures/offers/saudioffers.xml")) {
            assertThat(in).as("saudioffers fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static SaudiOffersRssAdapter adapter(FeedHttpClient http) {
        return new SaudiOffersRssAdapter(config(), http, CityRegistry.load(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("SAUDI_OFFERS");
        assertThat(defaults.displayName()).isEqualTo("Saudi Offers RSS");
        assertThat(defaults.license()).isEqualTo("Public RSS");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://saudi-offers.net/"));
        assertThat(defaults.priority()).isEqualTo(65);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new SaudiOffersRssAdapter(configured, stub(""), CityRegistry.load(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_adapter() {
        SaudiOffersRssSourceProvider provider = new SaudiOffersRssSourceProvider(stub(fixture()), CityRegistry.load(), CLOCK);
        assertThat(provider.type()).isEqualTo("saudioffers");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("SAUDI_OFFERS");

        SaudiOffersRssSourceProvider fallback = new SaudiOffersRssSourceProvider(stub(fixture()), null, null);
        assertThat(fallback.create(config()).descriptor().sourceId()).isEqualTo("SAUDI_OFFERS");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);

        SourceRow.Valid ramez = (SourceRow.Valid) rows.get(0);
        OfferDraft ramezDraft = ramez.draft();
        assertThat(ramezDraft.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("SAUDI_OFFERS", "https://saudi-offers.net/?p=901"));
        assertThat(ramezDraft.offerKey()).matches("saudi-offers:[0-9a-f]{24}");
        assertThat(ramezDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(ramezDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(ramezDraft.channel()).isEqualTo(OfferChannel.IN_STORE);
        assertThat(ramezDraft.countryCode()).isEqualTo("SA");
        assertThat(ramezDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(ramezDraft.currency()).isEqualTo("SAR");
        assertThat(ramezDraft.category()).isEqualTo(OfferCategory.GROCERY);
        assertThat(ramezDraft.validTo()).isNull();
        assertThat(ramezDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(ramezDraft.city()).isEqualTo("Dammam");
        assertThat(ramezDraft.merchantSlug()).isEqualTo("ramez");
        assertThat(ramezDraft.merchantNameEn()).isEqualTo("Ramez");
        assertThat(ramezDraft.sourceUrl()).isEqualTo(
            URI.create(
                "https://saudi-offers.net/saudi-offers/ramez-dammam-offers/%d8%b9%d8%b1%d9%88%d8%b6-%d8%b1%d8%a7%d9%85%d8%b2-%d8%a7%d9%84%d8%af%d9%85%d8%a7%d9%85-%d8%a7%d9%84%d8%a7%d8%ab%d9%86%d9%8a%d9%86-3/.html"
            )
        );
        assertThat(ramezDraft.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(ramezDraft.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(ramez.warnings()).isEmpty();

        SourceRow.Valid othaim = (SourceRow.Valid) rows.get(1);
        OfferDraft othaimDraft = othaim.draft();
        assertThat(othaimDraft.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("SAUDI_OFFERS", "https://saudi-offers.net/?p=902"));
        assertThat(othaimDraft.city()).isNull();
        assertThat(othaimDraft.merchantSlug()).isEqualTo("othaim");
        assertThat(othaimDraft.category()).isEqualTo(OfferCategory.GROCERY);
        assertThat(othaimDraft.validTo()).isNull();
        assertThat(othaimDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(othaimDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(othaimDraft.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(othaimDraft.sourceUrl()).isEqualTo(
            URI.create(
                "https://saudi-offers.net/saudi-offers/othaim-offers/%d8%b9%d8%b1%d9%88%d8%b6-%d8%a7%d9%84%d8%b9%d8%ab%d9%8a%d9%85-66/.html"
            )
        );
        assertThat(othaim.warnings()).isEmpty();
    }

    @Test
    void malformed_xml_errors_the_stream() {
        Throwable malformed = catchThrowable(() ->
            adapter(stub("<rss><channel><item><title>oops</channel></rss>")).fetch().collectList().block()
        );
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("Invalid RSS XML");
    }
}

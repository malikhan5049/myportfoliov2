package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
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
import reactor.core.publisher.Mono;

class SaudiCarOffersRssAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://saudicaroffers.com/feed/";

    private static SourceConfig config() {
        SourceConfig config = new SourceConfig();
        config.setUrl(FEED_URL);
        config.setPriority(0);
        return config;
    }

    private static String fixture() {
        try (InputStream in = SaudiCarOffersRssAdapterTest.class.getResourceAsStream("/fixtures/offers/saudicaroffers.xml")) {
            assertThat(in).as("saudicaroffers fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String redirectFixture() {
        try (InputStream in = SaudiCarOffersRssAdapterTest.class.getResourceAsStream("/fixtures/offers/saudicar-redirect.rss")) {
            assertThat(in).as("saudicar-redirect fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static SaudiCarOffersRssAdapter adapter(FeedHttpClient http) {
        return new SaudiCarOffersRssAdapter(config(), http, CityRegistry.load(), CLOCK);
    }

    private static String rss(String items) {
        return (
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel><title>test</title>" +
            "<link>https://saudicaroffers.com</link><language>en-SA</language>" +
            items +
            "</channel></rss>"
        );
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("SAUDI_CAR_OFFERS");
        assertThat(defaults.displayName()).isEqualTo("Saudi Car Offers RSS");
        assertThat(defaults.license()).isEqualTo("Public RSS");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://saudicaroffers.com/"));
        assertThat(defaults.priority()).isEqualTo(70);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new SaudiCarOffersRssAdapter(configured, stub(""), CityRegistry.load(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_adapter() {
        SaudiCarOffersRssSourceProvider provider = new SaudiCarOffersRssSourceProvider(stub(fixture()), CityRegistry.load(), CLOCK);
        assertThat(provider.type()).isEqualTo("saudicaroffers");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("SAUDI_CAR_OFFERS");

        SaudiCarOffersRssSourceProvider fallback = new SaudiCarOffersRssSourceProvider(stub(fixture()), null, null);
        assertThat(fallback.create(config()).descriptor().sourceId()).isEqualTo("SAUDI_CAR_OFFERS");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);

        SourceRow.Valid liAuto = (SourceRow.Valid) rows.get(0);
        OfferDraft liAutoDraft = liAuto.draft();
        assertThat(liAutoDraft.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("SAUDI_CAR_OFFERS", "https://saudicaroffers.com/?p=3216")
        );
        assertThat(liAutoDraft.offerKey()).matches("saudi-car-offers:[0-9a-f]{24}");
        assertThat(liAutoDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(liAutoDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(liAutoDraft.channel()).isEqualTo(OfferChannel.IN_STORE);
        assertThat(liAutoDraft.countryCode()).isEqualTo("SA");
        assertThat(liAutoDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(liAutoDraft.currency()).isEqualTo("SAR");
        assertThat(liAutoDraft.category()).isEqualTo(OfferCategory.AUTOMOTIVE);
        assertThat(liAutoDraft.merchantSlug()).isEqualTo("li-auto");
        assertThat(liAutoDraft.merchantNameEn()).isEqualTo("Li Auto");
        assertThat(liAutoDraft.merchantNameAr()).isEqualTo("Li Auto");
        assertThat(liAutoDraft.city()).isNull();
        assertThat(liAutoDraft.titleEn()).isEqualTo("Li Auto L9 Offer in Saudi Arabia");
        assertThat(liAutoDraft.titleAr()).isNull();
        assertThat(liAutoDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 26));
        assertThat(liAutoDraft.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(liAutoDraft.sourceUrl()).isEqualTo(URI.create("https://saudicaroffers.com/li-auto-l9-offer-in-saudi-arabia/"));
        assertThat(liAuto.warnings()).contains(WarningCode.MISSING_ARABIC);

        SourceRow.Valid polestar = (SourceRow.Valid) rows.get(1);
        OfferDraft polestarDraft = polestar.draft();
        assertThat(polestarDraft.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("SAUDI_CAR_OFFERS", "https://saudicaroffers.com/?p=3207")
        );
        assertThat(polestarDraft.category()).isEqualTo(OfferCategory.AUTOMOTIVE);
        assertThat(polestarDraft.merchantSlug()).isEqualTo("polestar");
        assertThat(polestarDraft.merchantNameEn()).isEqualTo("Polestar");
        assertThat(polestarDraft.merchantNameAr()).isEqualTo("Polestar");
        assertThat(polestarDraft.city()).isNull();
        assertThat(polestarDraft.titleEn()).isEqualTo("Polestar 4 Offer in Saudi Arabia");
        assertThat(polestarDraft.titleAr()).isNull();
        assertThat(polestarDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 26));
        assertThat(polestarDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(polestar.warnings()).contains(WarningCode.MISSING_ARABIC);
    }

    @Test
    void maps_recorded_301_then_200_body_fixture() {
        List<SourceRow> rows = adapter(stub(redirectFixture())).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);
        List<OfferDraft> drafts = rows.stream().map(row -> ((SourceRow.Valid) row).draft()).toList();
        assertThat(drafts).allSatisfy(draft -> {
            assertThat(draft.sourceUrl()).isNotNull();
            assertThat(draft.sourceUrl().toString()).isNotBlank();
            assertThat(draft.titleEn()).isNotBlank();
        });
        assertThat(drafts.get(0).sourceUrl()).isEqualTo(URI.create("https://saudicaroffers.com/li-auto-l9-offer-in-saudi-arabia/"));
        assertThat(drafts.get(0).titleEn()).isEqualTo("Li Auto L9 Offer in Saudi Arabia");
        assertThat(drafts.get(1).sourceUrl()).isEqualTo(URI.create("https://saudicaroffers.com/polestar-4-offer-in-saudi-arabia/"));
        assertThat(drafts.get(1).titleEn()).isEqualTo("Polestar 4 Offer in Saudi Arabia");
    }

    @Test
    void derives_merchant_from_title_when_category_is_missing() {
        String body = rss(
            "<item><title>Li Auto L9 Offer in Saudi Arabia</title>" +
                "<link>https://saudicaroffers.com/li-auto-l9-offer-in-saudi-arabia/</link>" +
                "<guid>https://saudicaroffers.com/?p=4001</guid>" +
                "<pubDate>Sat, 26 Dec 2026 01:24:49 +0000</pubDate>" +
                "<description>Explore the 2026 Li Auto L9 in Saudi Arabia.</description></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().merchantSlug()).isEqualTo("li-auto");
        assertThat(valid.draft().merchantNameEn()).isEqualTo("Li Auto");
        assertThat(valid.draft().merchantNameAr()).isEqualTo("Li Auto");
        assertThat(valid.draft().category()).isEqualTo(OfferCategory.AUTOMOTIVE);
    }

    @Test
    void falls_back_to_base_merchant_when_category_and_title_yield_nothing() {
        String body = rss(
            "<item><title>2026 Offer in Saudi Arabia</title>" +
                "<link>https://saudicaroffers.com/2026-offer-in-saudi-arabia/</link>" +
                "<guid>https://saudicaroffers.com/?p=4002</guid>" +
                "<pubDate>Sat, 26 Dec 2026 01:24:49 +0000</pubDate>" +
                "<description>Explore the 2026 offer in Saudi Arabia.</description></item>"
        );

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().merchantSlug()).isEqualTo("saudi-car-offers");
        assertThat(valid.draft().merchantNameEn()).isEqualTo("Saudi Car Offers RSS");
        assertThat(valid.draft().merchantNameAr()).isEqualTo("Saudi Car Offers RSS");
    }
}

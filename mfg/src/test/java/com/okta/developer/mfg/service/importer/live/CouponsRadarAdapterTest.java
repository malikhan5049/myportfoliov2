package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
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
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class CouponsRadarAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://couponsradar.com/datasets/v1/offers.json";

    private static SourceConfig config() {
        SourceConfig config = new SourceConfig();
        config.setUrl(FEED_URL);
        config.setPriority(0);
        return config;
    }

    private static ObjectMapper mapper() {
        return JsonMapper.builder().build();
    }

    private static String fixture() {
        try (InputStream in = CouponsRadarAdapterTest.class.getResourceAsStream("/fixtures/offers/couponsradar.json")) {
            assertThat(in).as("couponsradar fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static CouponsRadarAdapter adapter(FeedHttpClient http) {
        return new CouponsRadarAdapter(config(), http, mapper(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("{}")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("COUPONS_RADAR");
        assertThat(defaults.displayName()).isEqualTo("Coupons Radar");
        assertThat(defaults.license()).isEqualTo("CC BY 4.0");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://couponsradar.com/"));
        assertThat(defaults.priority()).isEqualTo(40);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(25);
        SourceDescriptor overridden = new CouponsRadarAdapter(configured, stub("{}"), mapper(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(25);
    }

    @Test
    void maps_gcc_rows_skips_non_gcc_and_rejects_expired() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2, 3);

        assertThat(rows.get(0)).isInstanceOf(SourceRow.Valid.class);
        SourceRow.Valid sa = (SourceRow.Valid) rows.get(0);
        OfferDraft saDraft = sa.draft();
        assertThat(saDraft.offerKey()).matches("coupons-radar:[0-9a-f]{24}");
        assertThat(saDraft.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONS_RADAR", "1001"));
        assertThat(saDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(saDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(saDraft.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(saDraft.countryCode()).isEqualTo("SA");
        assertThat(saDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(saDraft.currency()).isEqualTo("SAR");
        assertThat(saDraft.promoCode()).isEqualTo("NEW20");
        assertThat(saDraft.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(saDraft.benefitValue()).isEqualByComparingTo("20");
        assertThat(saDraft.validFrom()).isNull();
        assertThat(saDraft.validTo()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(saDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(saDraft.sourceUrl()).isEqualTo(
            URI.create("https://couponsradar.com/stores/amazon/saudi-arabia/#o-1001")
        );
        assertThat(saDraft.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(saDraft.confidence()).isEqualTo(OfferConfidence.LOW);
        assertThat(saDraft.merchantSlug()).isEqualTo("amazon");
        assertThat(saDraft.merchantNameEn()).isEqualTo("Amazon");
        assertThat(saDraft.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(saDraft.titleEn()).isEqualTo("20% off the first order (max SAR 30)");
        assertThat(saDraft.titleAr()).isNotBlank();
        assertThat(saDraft.summaryEn()).isEqualTo("First order on a new account; max SAR 30.");
        assertThat(saDraft.eligibilityTextEn())
            .contains("First order on a new account")
            .contains("New customers only")
            .contains("Maximum discount 30 SAR");
        assertThat(sa.warnings()).doesNotContain(WarningCode.NON_SPECIFIC_SOURCE_URL);

        assertThat(rows.get(1)).isInstanceOf(SourceRow.Valid.class);
        SourceRow.Valid ae = (SourceRow.Valid) rows.get(1);
        OfferDraft aeDraft = ae.draft();
        assertThat(aeDraft.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONS_RADAR", "1002"));
        assertThat(aeDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(aeDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(aeDraft.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(aeDraft.countryCode()).isEqualTo("AE");
        assertThat(aeDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(aeDraft.currency()).isEqualTo("AED");
        assertThat(aeDraft.promoCode()).isEqualTo("NN26");
        assertThat(aeDraft.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(aeDraft.benefitValue()).isEqualByComparingTo("25");
        assertThat(aeDraft.validTo()).isNull();
        assertThat(aeDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(aeDraft.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(aeDraft.confidence()).isEqualTo(OfferConfidence.LOW);

        assertThat(rows.get(2)).isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected kw = (SourceRow.Rejected) rows.get(2);
        assertThat(kw.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONS_RADAR", "1003"));
        assertThat(kw.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(kw.reasons()).contains("EXPIRED");
    }

    @Test
    void malformed_json_errors_the_stream() {
        Throwable malformed = catchThrowable(() -> adapter(stub("{not json")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("not valid JSON");

        Throwable missingOffers = catchThrowable(() ->
            adapter(stub("{\"publisher\":\"Coupons Radar\"}")).fetch().collectList().block()
        );
        assertThat(Exceptions.unwrap(missingOffers)).hasMessageContaining("offers");
    }

    @Test
    void http_errors_propagate() {
        FeedHttpClient failing = (url, timeout, maxBytes) -> Mono.error(new WebFeedClient.FeedHttpException(503, url));

        Throwable thrown = catchThrowable(() -> adapter(failing).fetch().collectList().block());

        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedHttpException.class);
    }

    @Test
    void non_specific_source_page_stays_background_with_warning() {
        String body =
            """
            {"offers":[{"id":9001,"store":"noon","store_name":"noon","country":"qa","code":"QA10","title_en":"10% off","terms_en":"Selected items.","kind":"reported","type":"instant","who":"all","channel":"all","pct":10,"currency":"QAR","ends":null,"evidence":"unverified","last_checked":"2026-12-29","page":"https://couponsradar.com/offers"}]}
            """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().countryCode()).isEqualTo("QA");
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(valid.warnings()).contains(WarningCode.NON_SPECIFIC_SOURCE_URL);
    }

    @Test
    void rejects_rows_with_missing_fields_invalid_urls_and_invalid_dates() {
        String body =
            """
            {"offers":[
              {"country":"sa","title_en":"No id or page","type":"instant","pct":10},
              {"id":2,"country":"ae","title_en":"Bad url","page":"not a url","type":"instant","pct":10},
              {"id":3,"country":"kw","title_en":"Bad date","page":"https://couponsradar.com/stores/x/kuwait/#o-3","ends":"bad-date","type":"instant","pct":10},
              {"id":4,"country":"bh","page":"https://couponsradar.com/stores/x/bahrain/#o-4","type":"instant","pct":10}
            ]}
            """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(4);
        assertThat(((SourceRow.Rejected) rows.get(0)).reasons()).contains("MISSING_ID", "MISSING_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(1)).reasons()).contains("INVALID_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).contains("INVALID_DATE");
        assertThat(((SourceRow.Rejected) rows.get(3)).reasons()).contains("MISSING_TITLE");
    }
}

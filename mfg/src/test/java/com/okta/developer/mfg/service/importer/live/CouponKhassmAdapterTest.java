package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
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

class CouponKhassmAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://couponkhassm.com/datasets/v1/codes.json";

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
        try (
            InputStream in = CouponKhassmAdapterTest.class.getResourceAsStream("/fixtures/offers/couponkhassm.json")
        ) {
            assertThat(in).as("couponkhassm fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static CouponKhassmAdapter adapter(FeedHttpClient http) {
        return new CouponKhassmAdapter(config(), http, mapper(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("{\"codes\":[]}")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("COUPONKHASSM");
        assertThat(defaults.displayName()).isEqualTo("CouponKhassm");
        assertThat(defaults.license()).isEqualTo("CC BY 4.0");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://couponkhassm.com/en/developers/"));
        assertThat(defaults.priority()).isEqualTo(35);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new CouponKhassmAdapter(configured, stub("{\"codes\":[]}"), mapper(), CLOCK)
            .descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_adapter() {
        CouponKhassmSourceProvider provider = new CouponKhassmSourceProvider(stub(fixture()), mapper(), CLOCK);
        assertThat(provider.type()).isEqualTo("couponkhassm");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("COUPONKHASSM");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(6);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);

        OfferDraft tee50Sa = ((SourceRow.Valid) rows.get(0)).draft();
        assertThat(tee50Sa.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONKHASSM", "TEE50|sa"));
        assertThat(tee50Sa.offerKey()).matches("couponkhassm:[0-9a-f]{24}");
        assertThat(tee50Sa.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(tee50Sa.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(tee50Sa.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(tee50Sa.countryCode()).isEqualTo("SA");
        assertThat(tee50Sa.marketScope()).isEqualTo("COUNTRY");
        assertThat(tee50Sa.currency()).isEqualTo("SAR");
        assertThat(tee50Sa.promoCode()).isEqualTo("TEE50");
        assertThat(tee50Sa.benefitType()).isEqualTo(OfferBenefitType.CASHBACK);
        assertThat(tee50Sa.benefitValue()).isEqualByComparingTo("10");
        assertThat(tee50Sa.sourceUrl()).isEqualTo(URI.create(FEED_URL));
        assertThat(tee50Sa.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(tee50Sa.validFrom()).isNull();
        assertThat(tee50Sa.validTo()).isNull();
        assertThat(tee50Sa.category()).isNotNull();
        assertThat(tee50Sa.merchantSlug()).isEqualTo("noon");
        assertThat(tee50Sa.merchantNameEn()).isEqualTo("noon");
        assertThat(tee50Sa.merchantNameAr()).isEqualTo("نون");
        assertThat(tee50Sa.titleEn()).contains("first order").contains("(max SAR 75)");
        assertThat(tee50Sa.titleAr()).isNotBlank();
        assertThat(tee50Sa.summaryEn()).contains("Wallet credit after delivery");
        assertThat(tee50Sa.summaryAr()).isNotBlank();
        assertThat(tee50Sa.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(tee50Sa.eligibilityTextEn())
            .contains("10% on first order")
            .contains("5% for existing customers")
            .contains("75")
            .contains("wallet_credit_after_delivery");
        assertThat(tee50Sa.eligibilityTextAr()).contains("75").isNotBlank();
        assertThat(tee50Sa.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(((SourceRow.Valid) rows.get(0)).warnings()).doesNotContain(WarningCode.MISSING_ARABIC);

        OfferDraft tee50Ae = ((SourceRow.Valid) rows.get(1)).draft();
        assertThat(tee50Ae.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONKHASSM", "TEE50|ae"));
        assertThat(tee50Ae.countryCode()).isEqualTo("AE");
        assertThat(tee50Ae.currency()).isEqualTo("AED");
        assertThat(tee50Ae.benefitType()).isEqualTo(OfferBenefitType.CASHBACK);
        assertThat(tee50Ae.benefitValue()).isEqualByComparingTo("10");
        assertThat(tee50Ae.eligibilityTextEn()).contains("Maximum discount AED 50");

        OfferDraft hww5Kw = ((SourceRow.Valid) rows.get(2)).draft();
        assertThat(hww5Kw.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONKHASSM", "HWW5|kw"));
        assertThat(hww5Kw.countryCode()).isEqualTo("KW");
        assertThat(hww5Kw.currency()).isEqualTo("KWD");
        assertThat(hww5Kw.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(hww5Kw.benefitValue()).isEqualByComparingTo("25");
        assertThat(hww5Kw.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(hww5Kw.eligibilityTextEn()).contains("6.32").contains("16.86").contains("KWD");

        OfferDraft hww5Qa = ((SourceRow.Valid) rows.get(3)).draft();
        assertThat(hww5Qa.countryCode()).isEqualTo("QA");
        assertThat(hww5Qa.currency()).isEqualTo("QAR");

        OfferDraft hww5Om = ((SourceRow.Valid) rows.get(4)).draft();
        assertThat(hww5Om.countryCode()).isEqualTo("OM");
        assertThat(hww5Om.currency()).isEqualTo("OMR");

        OfferDraft hww5Bh = ((SourceRow.Valid) rows.get(5)).draft();
        assertThat(hww5Bh.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONKHASSM", "HWW5|bh"));
        assertThat(hww5Bh.countryCode()).isEqualTo("BH");
        assertThat(hww5Bh.currency()).isEqualTo("BHD");
        assertThat(hww5Bh.eligibilityTextEn()).contains("Maximum discount BHD 7.68").contains("Minimum order BHD 20.48");
    }

    @Test
    void rejects_inactive_missing_terms_and_missing_code_per_row() {
        String body = """
        {"basis":{"en":"test"},"codes":[
          {"code":"OLD","markets":["sa"],"status":"expired","listed_on":"2026-12-28","terms":{"sa":{"first_order_pct":10,"currency":"SAR"}}},
          {"code":"NOTERMS","markets":["sa"],"status":"accredited_active","listed_on":"2026-12-28","terms":{"ae":{"first_order_pct":10,"currency":"AED"}}},
          {"markets":["sa"],"status":"accredited_active","listed_on":"2026-12-28","terms":{"sa":{"first_order_pct":10,"currency":"SAR"}}},
          {"code":"NOMKT","markets":[],"status":"accredited_active","listed_on":"2026-12-28","terms":{}}
        ]}
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(4);
        assertThat(rows).allMatch(SourceRow.Rejected.class::isInstance);
        assertThat(((SourceRow.Rejected) rows.get(0)).reasons()).containsExactly("INACTIVE");
        SourceRow.Rejected missingTerms = (SourceRow.Rejected) rows.get(1);
        assertThat(missingTerms.reasons()).containsExactly("MISSING_TERMS");
        assertThat(missingTerms.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("COUPONKHASSM", "NOTERMS|sa"));
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).containsExactly("MISSING_CODE");
        assertThat(((SourceRow.Rejected) rows.get(3)).reasons()).containsExactly("MISSING_MARKET");
    }

    @Test
    void skips_non_gcc_markets_and_clamps_future_listed_on() {
        String body = """
        {"basis":{"en":"test"},"codes":[
          {"code":"GCC1","markets":["eg","sa"],"status":"accredited_active","listed_on":"2027-01-05","terms":{"sa":{"first_order_pct":10,"existing_pct":5,"cap":75,"currency":"SAR","mechanism":"wallet_credit_after_delivery"}}},
          {"code":"GCC2","markets":["ae"],"status":"accredited_active","terms":{"ae":{"first_order_pct":10,"currency":"AED"}}}
        ]}
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);
        OfferDraft first = ((SourceRow.Valid) rows.get(0)).draft();
        assertThat(first.countryCode()).isEqualTo("SA");
        assertThat(first.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 29));
        OfferDraft second = ((SourceRow.Valid) rows.get(1)).draft();
        assertThat(second.countryCode()).isEqualTo("AE");
        assertThat(second.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 29));
    }

    @Test
    void malformed_json_and_non_object_root_error_the_stream() {
        Throwable malformed = catchThrowable(() -> adapter(stub("{not json")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("not valid JSON");

        Throwable notObject = catchThrowable(() -> adapter(stub("[]")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(notObject)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(notObject)).hasMessageContaining("JSON object");
    }

    @Test
    void http_errors_propagate() {
        FeedHttpClient failing = (url, timeout, maxBytes) -> Mono.error(new WebFeedClient.FeedHttpException(503, url));

        Throwable thrown = catchThrowable(() -> adapter(failing).fetch().collectList().block());

        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedHttpException.class);
    }
}

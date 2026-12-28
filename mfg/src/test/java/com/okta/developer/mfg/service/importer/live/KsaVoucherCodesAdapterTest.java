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

class KsaVoucherCodesAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://ksa-voucher.com/datasets/v1/voucher-codes.json";
    private static final String NOON_PAGE = "https://ksa-voucher.com/en/noon-voucher-codes/#d1";
    private static final String NAMSHI_PAGE = "https://ksa-voucher.com/en/namshi-voucher-codes/#d5";
    private static final String NOON_SHIPPING_PAGE = "https://ksa-voucher.com/en/noon-voucher-codes/#d43";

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
        try (InputStream in = KsaVoucherCodesAdapterTest.class.getResourceAsStream("/fixtures/offers/ksavoucher-codes.json")) {
            assertThat(in).as("ksavoucher-codes fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static KsaVoucherCodesAdapter adapter(FeedHttpClient http) {
        return new KsaVoucherCodesAdapter(config(), http, mapper(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("[]")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("KSA_VOUCHER_CODES");
        assertThat(defaults.displayName()).isEqualTo("KSA Voucher Codes");
        assertThat(defaults.license()).isEqualTo("CC BY 4.0");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://ksa-voucher.com/en/"));
        assertThat(defaults.priority()).isEqualTo(20);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new KsaVoucherCodesAdapter(configured, stub("[]"), mapper(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_codes_adapter() {
        KsaVoucherCodesSourceProvider provider = new KsaVoucherCodesSourceProvider(stub(fixture()), mapper(), CLOCK);
        assertThat(provider.type()).isEqualTo("ksavouchercodes");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("KSA_VOUCHER_CODES");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2, 3);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);

        OfferDraft cashback = ((SourceRow.Valid) rows.get(0)).draft();
        assertThat(cashback.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("KSA_VOUCHER_CODES", "1"));
        assertThat(cashback.offerKey()).matches("ksa-voucher-codes:[0-9a-f]{24}");
        assertThat(cashback.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(cashback.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(cashback.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(cashback.countryCode()).isEqualTo("SA");
        assertThat(cashback.marketScope()).isEqualTo("COUNTRY");
        assertThat(cashback.currency()).isEqualTo("SAR");
        assertThat(cashback.promoCode()).isEqualTo("AUC64");
        assertThat(cashback.benefitType()).isEqualTo(OfferBenefitType.CASHBACK);
        assertThat(cashback.benefitValue()).isEqualByComparingTo("10");
        assertThat(cashback.validFrom()).isNull();
        assertThat(cashback.validTo()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(cashback.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(cashback.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(cashback.sourceUrl()).isEqualTo(URI.create(NOON_PAGE));
        assertThat(cashback.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(cashback.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(cashback.merchantSlug()).isEqualTo("noon");
        assertThat(cashback.merchantNameEn()).isEqualTo("noon");
        assertThat(cashback.titleEn()).isEqualTo("10% cashback (max SAR 150)");
        assertThat(cashback.titleAr()).isNotBlank();
        assertThat(cashback.summaryEn()).contains("store credit");
        assertThat(cashback.summaryAr()).isEqualTo(cashback.summaryEn());
        assertThat(cashback.eligibilityTextEn())
            .contains("The amount comes back as store credit after delivery")
            .contains("SAR 150 maximum discount");
        assertThat(cashback.eligibilityTextAr()).isEqualTo(cashback.eligibilityTextEn());

        OfferDraft percent = ((SourceRow.Valid) rows.get(1)).draft();
        assertThat(percent.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("KSA_VOUCHER_CODES", "2"));
        assertThat(percent.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(percent.promoCode()).isEqualTo("ANP9");
        assertThat(percent.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(percent.benefitValue()).isEqualByComparingTo("20");
        assertThat(percent.validTo()).isNull();
        assertThat(percent.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(percent.sourceUrl()).isEqualTo(URI.create(NAMSHI_PAGE));
        assertThat(percent.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(percent.merchantSlug()).isEqualTo("namshi");
        assertThat(percent.eligibilityTextEn()).contains("SAR 50 maximum discount");

        OfferDraft freeDelivery = ((SourceRow.Valid) rows.get(2)).draft();
        assertThat(freeDelivery.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("KSA_VOUCHER_CODES", "43"));
        assertThat(freeDelivery.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(freeDelivery.promoCode()).isNull();
        assertThat(freeDelivery.benefitType()).isEqualTo(OfferBenefitType.FREE_DELIVERY);
        assertThat(freeDelivery.benefitValue()).isNull();
        assertThat(freeDelivery.validTo()).isNull();
        assertThat(freeDelivery.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(freeDelivery.sourceUrl()).isEqualTo(URI.create(NOON_SHIPPING_PAGE));
        assertThat(freeDelivery.confidence()).isEqualTo(OfferConfidence.MEDIUM);
        assertThat(freeDelivery.eligibilityTextEn()).contains("SAR 50 minimum order");
    }

    @Test
    void rejects_expired_missing_and_invalid_rows() {
        String body = """
        [
          {"id":90,"store":"noon","code":"OLD1","title_en":"10% off","type":"instant","percent":10,"ends":"2026-12-01","evidence":"own","evidence_date":"2026-12-28","page":"https://ksa-voucher.com/en/noon-voucher-codes/#d90"},
          {"id":91,"store":"noon","code":"NOPAGE","title_en":"10% off","type":"instant","percent":10,"ends":"2027-01-31","evidence":"own","evidence_date":"2026-12-28"},
          {"id":92,"store":"noon","code":"BADPAGE","title_en":"10% off","type":"instant","percent":10,"ends":"2027-01-31","evidence":"own","evidence_date":"2026-12-28","page":"not a url"},
          {"id":93,"store":"noon","code":"NOTITLE","title_en":null,"type":"instant","percent":10,"ends":"2027-01-31","evidence":"own","evidence_date":"2026-12-28","page":"https://ksa-voucher.com/en/noon-voucher-codes/#d93"},
          {"id":94,"store":"noon","code":"BADDATE","title_en":"10% off","type":"instant","percent":10,"ends":"2026-13-45","evidence":"own","evidence_date":"2026-12-28","page":"https://ksa-voucher.com/en/noon-voucher-codes/#d94"}
        ]
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(5);
        assertThat(rows).allMatch(SourceRow.Rejected.class::isInstance);
        SourceRow.Rejected expired = (SourceRow.Rejected) rows.get(0);
        assertThat(expired.offerKey()).isEqualTo(OfferSourceSupport.stableOfferKey("KSA_VOUCHER_CODES", "90"));
        assertThat(expired.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(expired.reasons()).containsExactly("EXPIRED");
        assertThat(((SourceRow.Rejected) rows.get(1)).reasons()).containsExactly("MISSING_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).containsExactly("INVALID_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(3)).reasons()).containsExactly("MISSING_TITLE");
        assertThat(((SourceRow.Rejected) rows.get(4)).reasons()).containsExactly("INVALID_DATE");
    }

    @Test
    void non_specific_page_stays_background_and_clamps_future_evidence_date() {
        String body = """
        [{"id":95,"store":"noon","code":"X1","title_en":"10% cashback","title_ar":null,"terms_en":null,"type":"cashback","audience":"new","channel":"app","percent":10,"amount_sar":null,"cap_sar":null,"min_order_sar":null,"ends":null,"evidence":"own","evidence_label":"Verified","evidence_date":"2027-01-05","page":"https://ksa-voucher.com/"}]
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(valid.draft().lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(valid.draft().confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(valid.draft().titleAr()).isNull();
        assertThat(valid.draft().eligibilityTextEn()).contains("New customers").contains("App only");
        assertThat(valid.warnings()).contains(WarningCode.NON_SPECIFIC_SOURCE_URL, WarningCode.MISSING_ARABIC);
    }

    @Test
    void malformed_json_errors_the_stream() {
        Throwable malformed = catchThrowable(() -> adapter(stub("{not json")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("not valid JSON");

        Throwable notArray = catchThrowable(() -> adapter(stub("{\"offers\":[]}")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(notArray)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(notArray)).hasMessageContaining("JSON array");
    }

    @Test
    void http_errors_propagate() {
        FeedHttpClient failing = (url, timeout, maxBytes) -> Mono.error(new WebFeedClient.FeedHttpException(503, url));

        Throwable thrown = catchThrowable(() -> adapter(failing).fetch().collectList().block());

        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedHttpException.class);
    }
}

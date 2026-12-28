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

class SaudiTawfeerAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://sauditawfeer.com/api/coupons.json";
    private static final String NOON_PAGE = "https://sauditawfeer.com/en/stores/noon/#coupon-noon-ta95";
    private static final String KEETA_PAGE = "https://sauditawfeer.com/en/stores/keeta/#coupon-keeta-v64";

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
        try (InputStream in = SaudiTawfeerAdapterTest.class.getResourceAsStream("/fixtures/offers/sauditawfeer.json")) {
            assertThat(in).as("sauditawfeer fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static SaudiTawfeerAdapter adapter(FeedHttpClient http) {
        return new SaudiTawfeerAdapter(config(), http, mapper(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("{}")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("SAUDI_TAWFEER");
        assertThat(defaults.displayName()).isEqualTo("Saudi Tawfeer");
        assertThat(defaults.license()).isEqualTo("CC-BY-4.0");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://sauditawfeer.com/"));
        assertThat(defaults.priority()).isEqualTo(30);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(12);
        SourceDescriptor overridden = new SaudiTawfeerAdapter(configured, stub("{}"), mapper(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(12);
    }

    @Test
    void provider_exposes_type_and_creates_adapter() {
        SaudiTawfeerSourceProvider provider = new SaudiTawfeerSourceProvider(stub(fixture()), mapper(), CLOCK);
        assertThat(provider.type()).isEqualTo("sauditawfeer");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("SAUDI_TAWFEER");
    }

    @Test
    void maps_fixture_rows() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);

        OfferDraft cashback = ((SourceRow.Valid) rows.get(0)).draft();
        assertThat(cashback.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("SAUDI_TAWFEER", "noon|TA95|" + NOON_PAGE)
        );
        assertThat(cashback.offerKey()).matches("saudi-tawfeer:[0-9a-f]{24}");
        assertThat(cashback.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(cashback.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(cashback.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(cashback.countryCode()).isEqualTo("SA");
        assertThat(cashback.marketScope()).isEqualTo("COUNTRY");
        assertThat(cashback.currency()).isEqualTo("SAR");
        assertThat(cashback.promoCode()).isEqualTo("TA95");
        assertThat(cashback.benefitType()).isEqualTo(OfferBenefitType.CASHBACK);
        assertThat(cashback.benefitValue()).isEqualByComparingTo("10");
        assertThat(cashback.validFrom()).isNull();
        assertThat(cashback.validTo()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(cashback.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(cashback.sourceUrl()).isEqualTo(URI.create(NOON_PAGE));
        assertThat(cashback.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(cashback.eligibilityKind()).isEqualTo(EligibilityKind.NONE);
        assertThat(cashback.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(cashback.merchantSlug()).isEqualTo("noon");
        assertThat(cashback.merchantNameEn()).isEqualTo("noon");
        assertThat(cashback.merchantNameAr()).isNotBlank();
        assertThat(cashback.titleEn()).isEqualTo("10% cashback credit up to SAR 75");
        assertThat(cashback.titleAr()).isNotBlank();
        assertThat(cashback.summaryEn()).contains("10% cashback");
        assertThat(cashback.eligibilityTextEn())
            .contains("All customers")
            .contains("SAR 75 maximum discount")
            .contains("TA95");
        assertThat(cashback.eligibilityTextAr()).isNotBlank();
        assertThat(((SourceRow.Valid) rows.get(0)).warnings()).isEmpty();

        OfferDraft percent = ((SourceRow.Valid) rows.get(1)).draft();
        assertThat(percent.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey("SAUDI_TAWFEER", "keeta|V64|" + KEETA_PAGE)
        );
        assertThat(percent.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(percent.promoCode()).isEqualTo("V64");
        assertThat(percent.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(percent.benefitValue()).isEqualByComparingTo("35");
        assertThat(percent.validTo()).isNull();
        assertThat(percent.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(percent.sourceUrl()).isEqualTo(URI.create(KEETA_PAGE));
        assertThat(percent.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(percent.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(percent.eligibilityTextEn())
            .contains("New customers / first order")
            .contains("SAR 90 minimum order")
            .contains("V64");
        assertThat(((SourceRow.Valid) rows.get(1)).warnings()).isEmpty();
    }

    @Test
    void rejects_expired_paused_and_missing_page_rows() {
        String body = """
        {"coupons":[
          {"store":"noon","store_name":{"ar":"ar","en":"noon"},"code":"OLD1","offer":{"ar":"ar","en":"10% off"},"fits":"every_order","test":{"result":"discount_applied","last_tested":"2026-12-28","needs_retest":false},"percent":10,"amount":null,"max_discount":null,"min_order":null,"currency":"SAR","terms":[],"added":"2026-11-24","ends":"2026-12-01","page":{"ar":"https://sauditawfeer.com/stores/noon/#coupon-noon-old1","en":"https://sauditawfeer.com/en/stores/noon/#coupon-noon-old1"}},
          {"store":"noon","store_name":{"ar":"ar","en":"noon"},"code":"PAUSE1","offer":{"ar":"ar","en":"10% off"},"fits":"every_order","test":{"result":"temporarily_paused","last_tested":"2026-12-28","needs_retest":false},"percent":10,"amount":null,"max_discount":null,"min_order":null,"currency":"SAR","terms":[],"added":"2026-11-24","ends":null,"page":{"ar":"https://sauditawfeer.com/stores/noon/#coupon-noon-pause1","en":"https://sauditawfeer.com/en/stores/noon/#coupon-noon-pause1"}},
          {"store":"noon","store_name":{"ar":"ar","en":"noon"},"code":"NOPAGE","offer":{"ar":"ar","en":"10% off"},"fits":"every_order","test":{"result":"discount_applied","last_tested":"2026-12-28","needs_retest":false},"percent":10,"amount":null,"max_discount":null,"min_order":null,"currency":"SAR","terms":[],"added":"2026-11-24","ends":null}
        ]}
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(3);
        assertThat(rows).allMatch(SourceRow.Rejected.class::isInstance);
        assertThat(((SourceRow.Rejected) rows.get(0)).reasons()).contains("EXPIRED");
        assertThat(((SourceRow.Rejected) rows.get(1)).reasons()).contains("PAUSED");
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).containsExactly("MISSING_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(2)).sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
    }

    @Test
    void malformed_json_and_non_object_error_the_stream() {
        Throwable malformed = catchThrowable(() -> adapter(stub("{not json")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(malformed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(malformed)).hasMessageContaining("not valid JSON");

        Throwable nonObject = catchThrowable(() -> adapter(stub("[]")).fetch().collectList().block());
        assertThat(Exceptions.unwrap(nonObject)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Exceptions.unwrap(nonObject)).hasMessageContaining("JSON object");
    }
}

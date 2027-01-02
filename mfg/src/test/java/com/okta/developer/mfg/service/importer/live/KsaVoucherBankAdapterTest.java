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

class KsaVoucherBankAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final String FEED_URL = "https://ksa-voucher.com/datasets/v1/bank-offers.json";
    private static final String ALMATAR_SOURCE =
        "https://www.bankalbilad.com.sa/en/personal/cards/offers/Pages/almatar-with-albilad-card.aspx";
    private static final String FARFETCH_SOURCE = "https://www.alrajhibank.com.sa/en/Personal/Offers/CardsOffers/farfetch";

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
        try (InputStream in = KsaVoucherBankAdapterTest.class.getResourceAsStream("/fixtures/offers/ksavoucher-bank.json")) {
            assertThat(in).as("ksavoucher-bank fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static FeedHttpClient stub(String body) {
        return (url, timeout, maxBytes) -> Mono.just(body);
    }

    private static KsaVoucherBankAdapter adapter(FeedHttpClient http) {
        return new KsaVoucherBankAdapter(config(), http, mapper(), CLOCK);
    }

    @Test
    void descriptor_uses_defaults_and_config_overrides() {
        SourceDescriptor defaults = adapter(stub("[]")).descriptor();
        assertThat(defaults.sourceId()).isEqualTo("KSA_VOUCHER_BANK");
        assertThat(defaults.displayName()).isEqualTo("KSA Voucher Bank Offers");
        assertThat(defaults.license()).isEqualTo("CC BY 4.0");
        assertThat(defaults.attributionUrl()).isEqualTo(URI.create("https://ksa-voucher.com/en/bank-offers/"));
        assertThat(defaults.priority()).isEqualTo(20);

        SourceConfig configured = config();
        configured.setLicense("MIT");
        configured.setAttributionUrl("https://example.test/attribution");
        configured.setPriority(15);
        SourceDescriptor overridden = new KsaVoucherBankAdapter(configured, stub("[]"), mapper(), CLOCK).descriptor();
        assertThat(overridden.license()).isEqualTo("MIT");
        assertThat(overridden.attributionUrl()).isEqualTo(URI.create("https://example.test/attribution"));
        assertThat(overridden.priority()).isEqualTo(15);
    }

    @Test
    void provider_exposes_type_and_creates_bank_adapter() {
        KsaVoucherBankSourceProvider provider = new KsaVoucherBankSourceProvider(stub(fixture()), mapper(), CLOCK);
        assertThat(provider.type()).isEqualTo("ksavoucherbank");
        assertThat(provider.create(config()).descriptor().sourceId()).isEqualTo("KSA_VOUCHER_BANK");
    }

    @Test
    void maps_fixture_rows_and_rejects_expired_offer() {
        List<SourceRow> rows = adapter(stub(fixture())).fetch().collectList().block();

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(SourceRow::rowNumber).containsExactly(1, 2, 3);

        assertThat(rows.get(0)).isInstanceOf(SourceRow.Valid.class);
        SourceRow.Valid almatar = (SourceRow.Valid) rows.get(0);
        OfferDraft almatarDraft = almatar.draft();
        assertThat(almatarDraft.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey(
                "KSA_VOUCHER_BANK",
                "albilad|Almatar|Albilad Travel Pass, Tamkeen Plus|BAB10|2026-12-31|" + ALMATAR_SOURCE
            )
        );
        assertThat(almatarDraft.offerKey()).matches("ksa-voucher-bank:[0-9a-f]{24}");
        assertThat(almatarDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(almatarDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(almatarDraft.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(almatarDraft.countryCode()).isEqualTo("SA");
        assertThat(almatarDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(almatarDraft.currency()).isEqualTo("SAR");
        assertThat(almatarDraft.promoCode()).isEqualTo("BAB10");
        assertThat(almatarDraft.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(almatarDraft.benefitValue()).isEqualByComparingTo("10");
        assertThat(almatarDraft.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(almatarDraft.cardKeys()).isEmpty();
        assertThat(almatarDraft.cardIssuers()).containsExactly("Bank Albilad");
        assertThat(almatarDraft.programmeKey()).isNull();
        assertThat(almatarDraft.eligibilityTextEn())
            .contains("Requires Bank Albilad card")
            .contains("Albilad Travel Pass, Tamkeen Plus")
            .contains("Apple Pay, Samsung Pay")
            .contains("Code BAB10");
        assertThat(almatarDraft.eligibilityTextAr()).isEqualTo(almatarDraft.eligibilityTextEn());
        assertThat(almatarDraft.validFrom()).isEqualTo(LocalDate.of(2026, 5, 13));
        assertThat(almatarDraft.validTo()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(almatarDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(almatarDraft.category()).isEqualTo(OfferCategory.TRAVEL);
        assertThat(almatarDraft.titleEn()).isEqualTo("Almatar: 10% off");
        assertThat(almatarDraft.titleAr()).isNull();
        assertThat(almatarDraft.summaryEn()).contains("Code BAB10");
        assertThat(almatarDraft.merchantSlug()).isEqualTo("almatar");
        assertThat(almatarDraft.merchantNameEn()).isEqualTo("Almatar");
        assertThat(almatarDraft.sourceUrl()).isEqualTo(URI.create(ALMATAR_SOURCE));
        assertThat(almatarDraft.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(almatar.warnings())
            .contains(WarningCode.CARD_WITHOUT_CARD_KEYS, WarningCode.MISSING_ARABIC)
            .doesNotContain(WarningCode.NON_SPECIFIC_SOURCE_URL);

        assertThat(rows.get(1)).isInstanceOf(SourceRow.Valid.class);
        SourceRow.Valid farfetch = (SourceRow.Valid) rows.get(1);
        OfferDraft farfetchDraft = farfetch.draft();
        assertThat(farfetchDraft.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey(
                "KSA_VOUCHER_BANK",
                "alrajhi|FARFETCH|All Al Rajhi credit cards|VISAME26|2027-01-31|" + FARFETCH_SOURCE
            )
        );
        assertThat(farfetchDraft.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(farfetchDraft.datasetTier()).isEqualTo(DatasetTier.CORE);
        assertThat(farfetchDraft.channel()).isEqualTo(OfferChannel.ONLINE);
        assertThat(farfetchDraft.countryCode()).isEqualTo("SA");
        assertThat(farfetchDraft.marketScope()).isEqualTo("COUNTRY");
        assertThat(farfetchDraft.currency()).isEqualTo("SAR");
        assertThat(farfetchDraft.merchantSlug()).isEqualTo("farfetch");
        assertThat(farfetchDraft.merchantNameEn()).isEqualTo("FARFETCH");
        assertThat(farfetchDraft.benefitType()).isEqualTo(OfferBenefitType.FIXED_AMOUNT);
        assertThat(farfetchDraft.benefitValue()).isEqualByComparingTo("500");
        assertThat(farfetchDraft.promoCode()).isEqualTo("VISAME26");
        assertThat(farfetchDraft.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(farfetchDraft.cardKeys()).isEmpty();
        assertThat(farfetchDraft.cardIssuers()).containsExactly("Al Rajhi Bank");
        assertThat(farfetchDraft.eligibilityTextEn())
            .contains("Requires Al Rajhi Bank card (All Al Rajhi credit cards)")
            .contains("SAR 1000 min");
        assertThat(farfetchDraft.validFrom()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(farfetchDraft.validTo()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(farfetchDraft.lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(farfetchDraft.category()).isEqualTo(OfferCategory.SHOPPING);
        assertThat(farfetchDraft.titleEn()).isEqualTo("FARFETCH: SAR 500 off");
        assertThat(farfetchDraft.sourceUrl()).isEqualTo(URI.create(FARFETCH_SOURCE));
        assertThat(farfetchDraft.confidence()).isEqualTo(OfferConfidence.HIGH);

        assertThat(rows.get(2)).isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected expired = (SourceRow.Rejected) rows.get(2);
        assertThat(expired.offerKey()).isEqualTo(
            OfferSourceSupport.stableOfferKey(
                "KSA_VOUCHER_BANK",
                "alinma|Old Deal|Alinma cards|OLD10|2025-12-31|https://www.alinma.com/en/offers/old"
            )
        );
        assertThat(expired.sourceTier()).isEqualTo(SourceTier.PUBLIC_FEED);
        assertThat(expired.reasons()).containsExactly("EXPIRED");
    }

    @Test
    void blank_or_missing_bank_name_yields_empty_card_issuers() {
        String body = """
        [
          {"bank":"albilad","bank_name":"  ","store":"almatar","store_name":"Almatar","card":"Albilad cards","code":"X1","percent":10,"ends":"2026-12-31","read_on":"2026-12-28","source":"https://www.bankalbilad.com/en/offers/x"},
          {"bank":"albilad","store":"almatar","store_name":"Almatar","card":"Albilad cards","code":"X2","percent":10,"ends":"2026-12-31","read_on":"2026-12-28","source":"https://www.bankalbilad.com/en/offers/y"}
        ]
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(2);
        assertThat(rows).allMatch(SourceRow.Valid.class::isInstance);
        for (SourceRow row : rows) {
            SourceRow.Valid valid = (SourceRow.Valid) row;
            assertThat(valid.draft().cardIssuers()).isEmpty();
            assertThat(valid.draft().cardKeys()).isEmpty();
            assertThat(valid.draft().eligibilityKind()).isEqualTo(EligibilityKind.CARD);
            assertThat(valid.warnings()).contains(WarningCode.CARD_WITHOUT_CARD_KEYS);
        }
    }

    @Test
    void non_specific_source_page_stays_background_with_warning_and_clamps_future_read_on() {
        String body = """
        [{"bank":"albilad","bank_name":"Bank Albilad","store":"almatar","store_name":"Almatar","card":"Albilad cards","code":"X1","percent":10,"amount_sar":null,"cap_sar":null,"min_order_sar":null,"wallets_excluded":null,"once_per_cardholder":false,"starts":"2026-05-13","ends":"2026-12-31","read_on":"2027-01-05","source":"https://www.bankalbilad.com/"}]
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(1);
        SourceRow.Valid valid = (SourceRow.Valid) rows.get(0);
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(valid.draft().lastVerifiedAt()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(valid.draft().confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(valid.warnings()).contains(WarningCode.NON_SPECIFIC_SOURCE_URL);
    }

    @Test
    void rejects_rows_with_missing_or_invalid_fields() {
        String body = """
        [
          {"bank":"albilad","bank_name":"Bank Albilad","store":"almatar","store_name":"Almatar","card":"Albilad cards","code":"X1","percent":10,"ends":"2026-12-31","read_on":"2026-12-28"},
          {"bank":"albilad","bank_name":"Bank Albilad","store":"x","store_name":"X","card":"Albilad cards","code":"X2","percent":10,"ends":"2026-12-31","read_on":"2026-12-28","source":"not a url"},
          {"bank":"albilad","bank_name":"Bank Albilad","store":"x","store_name":"X","card":"Albilad cards","code":"X3","percent":10,"ends":"2026-13-45","read_on":"2026-12-28","source":"https://www.bankalbilad.com/en/offers/x"},
          {"bank":"albilad","bank_name":"Bank Albilad","store":"x","card":"Albilad cards","code":"X4","percent":10,"ends":"2026-12-31","read_on":"2026-12-28","source":"https://www.bankalbilad.com/en/offers/y"}
        ]
        """;

        List<SourceRow> rows = adapter(stub(body)).fetch().collectList().block();

        assertThat(rows).hasSize(4);
        assertThat(rows).allMatch(SourceRow.Rejected.class::isInstance);
        assertThat(((SourceRow.Rejected) rows.get(0)).reasons()).containsExactly("MISSING_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(1)).reasons()).containsExactly("INVALID_SOURCE_URL");
        assertThat(((SourceRow.Rejected) rows.get(2)).reasons()).containsExactly("INVALID_DATE");
        assertThat(((SourceRow.Rejected) rows.get(3)).reasons()).containsExactly("MISSING_MERCHANT");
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

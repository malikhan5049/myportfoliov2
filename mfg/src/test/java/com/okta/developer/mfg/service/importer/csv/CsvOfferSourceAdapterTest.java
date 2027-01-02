package com.okta.developer.mfg.service.importer.csv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.WarningCode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvOfferSourceAdapterTest {

    @TempDir
    Path dir;

    private static final List<String> COLUMNS = List.of(
        "offer_key",
        "source_tier",
        "dataset_tier",
        "source_url",
        "last_verified_at",
        "merchant_slug",
        "merchant_name_en",
        "merchant_name_ar",
        "category",
        "channel",
        "title_en",
        "title_ar",
        "summary_en",
        "summary_ar",
        "condition",
        "price_sar",
        "original_price_sar",
        "flyer_url",
        "flyer_pages",
        "city",
        "address_en",
        "address_ar",
        "latitude",
        "longitude",
        "phone",
        "website",
        "app_url",
        "deep_link",
        "eligibility_kind",
        "card_keys",
        "card_issuers",
        "card_networks",
        "card_types",
        "programme_key",
        "eligibility_text_en",
        "eligibility_text_ar",
        "valid_from",
        "valid_to",
        "days_of_week",
        "start_time",
        "end_time",
        "timezone",
        "confidence",
        "notes"
    );

    private static final List<String> OPTIONAL_COLUMNS = List.of(
        "currency",
        "country_code",
        "market_scope",
        "promo_code",
        "benefit_type",
        "benefit_value"
    );

    private static final List<String> AFFILIATE_COLUMNS = List.of(
        "affiliate_merchant",
        "affiliate_program",
        "affiliate_destination_url",
        "affiliate_coupon_code",
        "affiliate_commission_type",
        "affiliate_commission_rate",
        "affiliate_cookie_window_days",
        "affiliate_disclosure",
        "affiliate_last_verified_at"
    );

    private static final String HEADER = String.join(",", COLUMNS) + "\n";

    private static final String HEADER_WITH_OPTIONAL =
        String.join(",", COLUMNS) + "," + String.join(",", OPTIONAL_COLUMNS) + "\n";

    private static final String HEADER_WITH_AFFILIATE =
        String.join(",", COLUMNS) + "," + String.join(",", AFFILIATE_COLUMNS) + "\n";

    private List<SourceRow> rowsOf(String content) throws Exception {
        Path file = dir.resolve("offers.csv");
        Files.writeString(file, HEADER + content, StandardCharsets.UTF_8);
        return new CsvOfferSourceAdapter(file).fetch().collectList().block();
    }

    private List<SourceRow> rowsOfWithOptionalHeader(String content) throws Exception {
        Path file = dir.resolve("offers-optional.csv");
        Files.writeString(file, HEADER_WITH_OPTIONAL + content, StandardCharsets.UTF_8);
        return new CsvOfferSourceAdapter(file).fetch().collectList().block();
    }

    private List<SourceRow> rowsOfWithAffiliateHeader(String content) throws Exception {
        Path file = dir.resolve("offers-affiliate.csv");
        Files.writeString(file, HEADER_WITH_AFFILIATE + content, StandardCharsets.UTF_8);
        return new CsvOfferSourceAdapter(file).fetch().collectList().block();
    }

    private static Row goodRow() {
        return new Row()
            .with("offer_key", "seed-a")
            .with("source_tier", "SEED")
            .with("source_url", "https://example.test/a")
            .with("last_verified_at", "2026-12-13")
            .with("merchant_slug", "merchant-a")
            .with("merchant_name_en", "Merchant A")
            .with("category", "DINING")
            .with("channel", "BOTH")
            .with("title_en", "25% off, all day")
            .with("summary_en", "A summary")
            .with("condition", "SERVICE")
            .with("eligibility_kind", "CARD")
            .with("eligibility_text_en", "Riyad Bank cards")
            .with("valid_from", "2026-12-01")
            .with("valid_to", "2027-12-01")
            .with("start_time", "18:00")
            .with("end_time", "23:00")
            .with("timezone", "Asia/Riyadh")
            .with("confidence", "HIGH")
            .with("notes", "note");
    }

    private static final class Row {

        private final Map<String, String> cells = new LinkedHashMap<>();

        Row with(String column, String value) {
            cells.put(column, value);
            return this;
        }

        String toCsv() {
            List<String> out = new ArrayList<>(COLUMNS.size());
            for (String column : COLUMNS) {
                String value = cells.getOrDefault(column, "");
                if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
                    value = "\"" + value.replace("\"", "\"\"") + "\"";
                }
                out.add(value);
            }
            return String.join(",", out) + "\n";
        }
    }

    @Test
    void reads_the_shipped_file_into_63_valid_and_one_rejected_row() throws Exception {
        List<CsvRow> csvRows = CsvTable.read(SeedPaths.DIR.resolve("offers.csv")).rows();
        List<SourceRow> rows = new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv")).fetch().collectList().block();
        assertThat(rows).hasSize(csvRows.size());

        List<SourceRow.Valid> valid = rows.stream().filter(r -> r instanceof SourceRow.Valid).map(r -> (SourceRow.Valid) r).toList();
        List<SourceRow.Rejected> rejected = rows
            .stream()
            .filter(r -> r instanceof SourceRow.Rejected)
            .map(r -> (SourceRow.Rejected) r)
            .toList();
        assertThat(valid.size() + rejected.size()).isEqualTo(csvRows.size());
        assertThat(rejected).hasSize(1);
        SourceRow.Rejected rejectedRow = rejected.getFirst();
        assertThat(rejectedRow.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1");
        assertThat(rejectedRow.reasons()).containsExactly("MISSING_CITY: city required when latitude/longitude are present");

        long expectedCore = csvRows.stream().filter(row -> "CORE".equals(row.get("dataset_tier").trim())).count();
        assertThat(valid.stream().filter(row -> row.draft().datasetTier() == DatasetTier.CORE).count()).isEqualTo(expectedCore);
        assertThat(valid.stream().filter(row -> row.draft().datasetTier() == DatasetTier.BACKGROUND).count())
            .isEqualTo(csvRows.size() - expectedCore - rejected.size());
        assertThat(valid.stream().filter(row -> row.warnings().contains(WarningCode.NON_SPECIFIC_SOURCE_URL)).count()).isGreaterThan(0);
    }

    @Test
    void maps_typed_fields_including_a_quoted_comma_and_a_pipe_list() throws Exception {
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(goodRow().toCsv()).getFirst()).draft();
        assertThat(draft.titleEn()).isEqualTo("25% off, all day");
        assertThat(draft.sourceTier()).isEqualTo(SourceTier.SEED);
        assertThat(draft.category()).isEqualTo(OfferCategory.DINING);
        assertThat(draft.channel()).isEqualTo(OfferChannel.BOTH);
        assertThat(draft.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(draft.validFrom()).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(draft.startTime()).isEqualTo(LocalTime.parse("18:00"));
        assertThat(draft.priceSar()).isNull();
    }

    @Test
    void an_empty_dataset_tier_defaults_to_background() throws Exception {
        SourceRow.Valid valid = (SourceRow.Valid) rowsOf(goodRow().toCsv()).getFirst();
        assertThat(valid.draft().datasetTier()).isEqualTo(DatasetTier.BACKGROUND);
        assertThat(valid.warnings()).isEmpty();
    }

    @Test
    void parses_a_core_dataset_tier() throws Exception {
        SourceRow row = (SourceRow.Valid) rowsOf(goodRow().with("dataset_tier", "CORE").toCsv()).getFirst();
        assertThat(((SourceRow.Valid) row).draft().datasetTier()).isEqualTo(DatasetTier.CORE);
    }

    @Test
    void rejects_an_unknown_dataset_tier() throws Exception {
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(goodRow().with("dataset_tier", "GOLD").toCsv()).getFirst();
        assertThat(rejected.reasons()).containsExactly("unknown dataset_tier 'GOLD'");
    }

    @Test
    void splits_card_keys_and_days_on_the_pipe() throws Exception {
        String row = goodRow()
            .with("card_keys", "sab-cashback-visa|sab-noon-visa")
            .with("days_of_week", "MON|WED")
            .toCsv();
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(row).getFirst()).draft();
        assertThat(draft.cardKeys()).containsExactly("sab-cashback-visa", "sab-noon-visa");
        assertThat(draft.daysOfWeek()).containsExactly("MON", "WED");
    }

    @Test
    void splits_all_three_card_scope_pipe_lists_with_trim_and_preserves_order() throws Exception {
        String row = goodRow()
            .with("card_issuers", " Saudi National Bank | Al Rajhi Bank | ")
            .with("card_networks", "Mada | Mastercard")
            .with("card_types", "credit|debit")
            .toCsv();
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(row).getFirst()).draft();
        assertThat(draft.cardIssuers()).containsExactly("Saudi National Bank", "Al Rajhi Bank");
        assertThat(draft.cardNetworks()).containsExactly("Mada", "Mastercard");
        assertThat(draft.cardTypes()).containsExactly("credit", "debit");
    }

    @Test
    void parses_flyer_fields_and_rejects_a_non_integer_page_count() throws Exception {
        String valid = goodRow()
            .with("flyer_url", "https://bank.example/flyers/coffee.pdf")
            .with("flyer_pages", "12")
            .toCsv();
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(valid).getFirst()).draft();
        assertThat(draft.flyerUrl()).isEqualTo("https://bank.example/flyers/coffee.pdf");
        assertThat(draft.flyerPages()).isEqualTo(12);

        String invalid = goodRow().with("flyer_pages", "twelve").toCsv();
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(invalid).getFirst();
        assertThat(rejected.reasons()).containsExactly("'twelve' is not a valid integer");
    }

    @Test
    void rejects_a_row_with_no_source_url() throws Exception {
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(goodRow().with("source_url", "").toCsv()).getFirst();
        assertThat(rejected.reasons()).containsExactly("source_url is required");
    }

    @Test
    void rejects_a_row_with_no_last_verified_at() throws Exception {
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(goodRow().with("last_verified_at", "").toCsv()).getFirst();
        assertThat(rejected.reasons()).containsExactly("last_verified_at is required");
    }

    @Test
    void rejects_a_programme_row_with_no_programme_key() throws Exception {
        String row = goodRow().with("eligibility_kind", "PROGRAMME").with("eligibility_text_en", "Membership").with("programme_key", "").toCsv();
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("programme_key required when eligibility_kind = PROGRAMME");
    }

    // A row that reaches the service is persisted, so these three columns have to be refused here: an empty
    // merchant_slug violates `slug NOT NULL` inside the stream and aborts the run mid-file, and an empty title_en
    // imports an ACTIVE offer with no title in either language.
    @Test
    void rejects_a_row_with_no_merchant_slug() throws Exception {
        List<SourceRow> rows = rowsOf(goodRow().with("merchant_slug", "").toCsv());
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.offerKey()).isEqualTo("seed-a");
        assertThat(rejected.reasons()).containsExactly("merchant_slug is required");
    }

    @Test
    void rejects_a_row_with_no_merchant_name_en() throws Exception {
        List<SourceRow> rows = rowsOf(goodRow().with("merchant_name_en", "").toCsv());
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.reasons()).containsExactly("merchant_name_en is required");
    }

    @Test
    void rejects_a_row_with_no_title_en() throws Exception {
        List<SourceRow> rows = rowsOf(goodRow().with("title_en", "").toCsv());
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.reasons()).containsExactly("title_en is required");
    }

    @Test
    void rejects_an_unknown_day_token() throws Exception {
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(goodRow().with("days_of_week", "MON|FUNDAY").toCsv()).getFirst();
        assertThat(rejected.reasons()).containsExactly("days_of_week token 'FUNDAY' is not MON..SUN");
    }

    @Test
    void rejects_coordinates_without_a_city_and_coordinates_without_a_pair() throws Exception {
        String noCity = goodRow()
            .with("latitude", "21.227739")
            .with("longitude", "40.421364")
            .with("city", "")
            .toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(noCity).getFirst()).reasons()).containsExactly(
            "MISSING_CITY: city required when latitude/longitude are present"
        );

        String loneLatitude = goodRow().with("latitude", "21.227739").with("longitude", "").toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(loneLatitude).getFirst()).reasons()).containsExactly(
            "latitude and longitude must both be present or both be empty"
        );
    }

    @Test
    void accepts_a_registry_city_with_coordinates() throws Exception {
        String row = goodRow()
            .with("city", "Mecca")
            .with("latitude", "21.3891")
            .with("longitude", "39.8579")
            .toCsv();
        SourceRow.Valid valid = (SourceRow.Valid) rowsOf(row).getFirst();
        assertThat(valid.draft().city()).isEqualTo("Mecca");
    }

    @Test
    void rejects_an_unknown_non_empty_city_with_or_without_coordinates() throws Exception {
        String withCoordinates = goodRow()
            .with("city", "Meccah")
            .with("latitude", "21.3891")
            .with("longitude", "39.8579")
            .toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(withCoordinates).getFirst()).reasons()).containsExactly(
            "UNKNOWN_CITY: city 'Meccah' is not in cities.csv"
        );

        String withoutCoordinates = goodRow().with("city", "Meccah").toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(withoutCoordinates).getFirst()).reasons()).containsExactly(
            "UNKNOWN_CITY: city 'Meccah' is not in cities.csv"
        );

        String wrongCase = goodRow().with("city", "riyadh").toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(wrongCase).getFirst()).reasons()).containsExactly(
            "UNKNOWN_CITY: city 'riyadh' is not in cities.csv"
        );
    }

    @Test
    void blank_city_stays_valid_for_merchant_wide_and_missing_city_for_coordinates() throws Exception {
        String merchantWide = goodRow().with("city", "").with("latitude", "").with("longitude", "").toCsv();
        SourceRow valid = rowsOf(merchantWide).getFirst();
        assertThat(valid).isInstanceOf(SourceRow.Valid.class);
        assertThat(((SourceRow.Valid) valid).draft().city()).isNull();

        String coordinates = goodRow().with("city", "").with("latitude", "21.227739").with("longitude", "40.421364").toCsv();
        assertThat(((SourceRow.Rejected) rowsOf(coordinates).getFirst()).reasons()).containsExactly(
            "MISSING_CITY: city required when latitude/longitude are present"
        );
    }

    @Test
    void core_row_with_an_index_source_url_is_rejected_but_background_imports_with_a_warning() throws Exception {
        String core = goodRow().with("dataset_tier", "CORE").with("source_url", "https://bank.example/offers/").toCsv();
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(core).getFirst();
        assertThat(rejected.reasons()).containsExactly("NON_SPECIFIC_SOURCE_URL: source_url must be a specific offer page");

        String background = goodRow().with("dataset_tier", "BACKGROUND").with("source_url", "https://bank.example/offers/").toCsv();
        SourceRow.Valid valid = (SourceRow.Valid) rowsOf(background).getFirst();
        assertThat(valid.warnings()).containsExactly(WarningCode.NON_SPECIFIC_SOURCE_URL);
    }

    @Test
    void core_row_without_a_discount_price_or_flyer_is_rejected_but_background_imports_with_a_warning() throws Exception {
        String core = goodRow().with("dataset_tier", "CORE").with("title_en", "Regular menu prices").with("summary_en", "See cafe for details").toCsv();
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(core).getFirst();
        assertThat(rejected.reasons()).containsExactly("NO_OFFER_CONTENT: CORE row needs a stated discount, price or flyer");

        String background = goodRow()
            .with("dataset_tier", "BACKGROUND")
            .with("title_en", "Regular menu prices")
            .with("summary_en", "See cafe for details")
            .toCsv();
        SourceRow.Valid valid = (SourceRow.Valid) rowsOf(background).getFirst();
        assertThat(valid.warnings()).containsExactly(WarningCode.NO_OFFER_CONTENT);
    }

    @Test
    void rejects_a_44_column_header_that_drops_a_required_contract_column() throws Exception {
        List<String> withoutTier = COLUMNS.stream().filter(column -> !column.equals("dataset_tier")).toList();
        Path file = dir.resolve("offers.csv");
        Files.writeString(file, String.join(",", withoutTier) + "\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> new CsvOfferSourceAdapter(file).fetch().collectList().block())
            .isInstanceOf(OfferCsvFormatException.class)
            .hasMessageContaining("dataset_tier");

        List<String> withoutFlyerPages = COLUMNS.stream().filter(column -> !column.equals("flyer_pages")).toList();
        Files.writeString(file, String.join(",", withoutFlyerPages) + "\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> new CsvOfferSourceAdapter(file).fetch().collectList().block())
            .isInstanceOf(OfferCsvFormatException.class)
            .hasMessageContaining("flyer_pages");
    }

    @Test
    void core_row_with_a_stated_price_or_flyer_has_offer_content() throws Exception {
        String priced = goodRow().with("dataset_tier", "CORE").with("title_en", "Breakfast platter").with("summary_en", "See cafe").with("price_sar", "15").toCsv();
        assertThat(rowsOf(priced).getFirst()).isInstanceOf(SourceRow.Valid.class);

        String flyered = goodRow()
            .with("dataset_tier", "CORE")
            .with("title_en", "Breakfast platter")
            .with("summary_en", "See cafe")
            .with("flyer_url", "https://bank.example/flyers/breakfast.pdf")
            .toCsv();
        assertThat(rowsOf(flyered).getFirst()).isInstanceOf(SourceRow.Valid.class);
    }

    @Test
    void core_row_with_bogo_or_half_price_wording_has_offer_content() throws Exception {
        List<String> statements = List.of(
            "BUY 1 GET 1 FREE — Main Menu Item",
            "Buy one get one free on large pizza",
            "BOGO dessert",
            "Half-price breakfast",
            "خصم على القائمة",
            "خصومات على القائمة"
        );
        for (String statement : statements) {
            String row = goodRow().with("dataset_tier", "CORE").with("title_en", statement).with("summary_en", "Terms apply").toCsv();
            assertThat(rowsOf(row).getFirst()).as("statement '%s'", statement).isInstanceOf(SourceRow.Valid.class);
        }
    }

    @Test
    void parses_optional_source_market_and_benefit_columns_when_present() throws Exception {
        String row = goodRow().toCsv().trim() + ",SAR,SA,COUNTRY,SAVE25,PERCENT,25.50\n";
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOfWithOptionalHeader(row).getFirst()).draft();
        assertThat(draft.currency()).isEqualTo("SAR");
        assertThat(draft.countryCode()).isEqualTo("SA");
        assertThat(draft.marketScope()).isEqualTo("COUNTRY");
        assertThat(draft.promoCode()).isEqualTo("SAVE25");
        assertThat(draft.benefitType()).isEqualTo(OfferBenefitType.PERCENT);
        assertThat(draft.benefitValue()).isEqualByComparingTo("25.50");
    }

    @Test
    void blank_optional_columns_leave_the_new_draft_fields_null() throws Exception {
        String row = goodRow().toCsv().trim() + ",,,,,,\n";
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOfWithOptionalHeader(row).getFirst()).draft();
        assertThat(draft.currency()).isNull();
        assertThat(draft.countryCode()).isNull();
        assertThat(draft.marketScope()).isNull();
        assertThat(draft.promoCode()).isNull();
        assertThat(draft.benefitType()).isNull();
        assertThat(draft.benefitValue()).isNull();
    }

    @Test
    void rejects_an_unknown_benefit_type_in_an_optional_column() throws Exception {
        String row = goodRow().toCsv().trim() + ",SAR,SA,COUNTRY,SAVE25,NOT_A_BENEFIT,\n";
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOfWithOptionalHeader(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("unknown benefit_type 'NOT_A_BENEFIT'");
    }

    @Test
    void parses_optional_affiliate_columns_when_present() throws Exception {
        String row =
            goodRow().toCsv().trim() +
            ",Acme Affiliate,Acme Rewards,https://example.test/affiliate/1,SAVE10,PERCENT,12.5,30,TRUE,2026-12-01\n";
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOfWithAffiliateHeader(row).getFirst()).draft();
        assertThat(draft.affiliateMerchant()).isEqualTo("Acme Affiliate");
        assertThat(draft.affiliateProgram()).isEqualTo("Acme Rewards");
        assertThat(draft.affiliateDestinationUrl()).hasToString("https://example.test/affiliate/1");
        assertThat(draft.affiliateCouponCode()).isEqualTo("SAVE10");
        assertThat(draft.affiliateCommissionType()).isEqualTo("PERCENT");
        assertThat(draft.affiliateCommissionRate()).isEqualByComparingTo("12.5");
        assertThat(draft.affiliateCookieWindowDays()).isEqualTo(30);
        assertThat(draft.affiliateDisclosure()).isTrue();
        assertThat(draft.affiliateLastVerifiedAt()).isEqualTo(LocalDate.parse("2026-12-01"));
    }

    @Test
    void blank_affiliate_columns_and_legacy_csv_without_them_leave_affiliate_fields_null() throws Exception {
        String withBlank = goodRow().toCsv().trim() + ",,,,,,,,,\n";
        OfferDraft blankDraft = (OfferDraft) ((SourceRow.Valid) rowsOfWithAffiliateHeader(withBlank).getFirst()).draft();
        assertThat(blankDraft.affiliateMerchant()).isNull();
        assertThat(blankDraft.affiliateProgram()).isNull();
        assertThat(blankDraft.affiliateDestinationUrl()).isNull();
        assertThat(blankDraft.affiliateCouponCode()).isNull();
        assertThat(blankDraft.affiliateCommissionType()).isNull();
        assertThat(blankDraft.affiliateCommissionRate()).isNull();
        assertThat(blankDraft.affiliateCookieWindowDays()).isNull();
        assertThat(blankDraft.affiliateDisclosure()).isNull();
        assertThat(blankDraft.affiliateLastVerifiedAt()).isNull();

        OfferDraft legacyDraft = (OfferDraft) ((SourceRow.Valid) rowsOf(goodRow().toCsv()).getFirst()).draft();
        assertThat(legacyDraft.affiliateMerchant()).isNull();
        assertThat(legacyDraft.affiliateDisclosure()).isNull();
        assertThat(legacyDraft.affiliateLastVerifiedAt()).isNull();
    }

    @Test
    void rejects_invalid_affiliate_values() throws Exception {
        String row =
            goodRow().toCsv().trim() +
            ",Acme Affiliate,Acme Rewards,ftp://example.test/affiliate,SAVE10,PERCENT,abc,-1,maybe,not-a-date\n";
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOfWithAffiliateHeader(row).getFirst();
        assertThat(rejected.reasons()).containsExactly(
            "'ftp://example.test/affiliate' is not a valid affiliate destination url",
            "'abc' is not a valid decimal",
            "affiliate_cookie_window_days must be >= 0",
            "unknown affiliate_disclosure 'maybe'",
            "'not-a-date' is not a valid date"
        );
    }
}

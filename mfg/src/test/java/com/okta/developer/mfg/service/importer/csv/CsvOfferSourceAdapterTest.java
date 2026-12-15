package com.okta.developer.mfg.service.importer.csv;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvOfferSourceAdapterTest {

    @TempDir
    Path dir;

    private List<SourceRow> rowsOf(String content) throws Exception {
        Path file = dir.resolve("offers.csv");
        Files.writeString(file, HEADER + content, StandardCharsets.UTF_8);
        return new CsvOfferSourceAdapter(file).fetch().collectList().block();
    }

    private static final String HEADER =
        "offer_key,source_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar," +
        "category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar," +
        "city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind," +
        "card_keys,programme_key,eligibility_text_en,eligibility_text_ar,valid_from,valid_to,days_of_week," +
        "start_time,end_time,timezone,confidence,notes\n";

    private static final String GOOD_ROW =
        "seed-a,SEED,https://example.test/a,2026-12-13,merchant-a,Merchant A,,DINING,BOTH," +
        "\"25% off, all day\",,A summary,,SERVICE,,,,,,,,,,,," +
        "CARD,,,Riyad Bank cards,,2026-12-01,2027-12-01,,\"18:00\",\"23:00\",Asia/Riyadh,HIGH,note\n";

    @Test
    void reads_the_shipped_file_into_55_valid_and_one_rejected_row() {
        List<SourceRow> rows = new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv")).fetch().collectList().block();
        assertThat(rows).hasSize(56);
        assertThat(
            rows
                .stream()
                .filter(r -> r instanceof SourceRow.Valid)
                .count()
        ).isEqualTo(55);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows
            .stream()
            .filter(r -> r instanceof SourceRow.Rejected)
            .findFirst()
            .orElseThrow();
        assertThat(rejected.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1");
        assertThat(rejected.reasons()).containsExactly("city required when latitude/longitude are present");
    }

    @Test
    void maps_typed_fields_including_a_quoted_comma_and_a_pipe_list() throws Exception {
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(GOOD_ROW).getFirst()).draft();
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
    void splits_card_keys_and_days_on_the_pipe() throws Exception {
        String row = GOOD_ROW.replace("CARD,,,Riyad Bank cards,", "CARD,sab-cashback-visa|sab-noon-visa,,Riyad Bank cards,").replace(
            "2027-12-01,,",
            "2027-12-01,MON|WED,"
        );
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(row).getFirst()).draft();
        assertThat(draft.cardKeys()).containsExactly("sab-cashback-visa", "sab-noon-visa");
        assertThat(draft.daysOfWeek()).containsExactly("MON", "WED");
    }

    @Test
    void rejects_a_row_with_no_source_url() throws Exception {
        String row = GOOD_ROW.replace("https://example.test/a", "");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("source_url is required");
    }

    @Test
    void rejects_a_row_with_no_last_verified_at() throws Exception {
        String row = GOOD_ROW.replace(",2026-12-13,merchant-a", ",,merchant-a");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("last_verified_at is required");
    }

    @Test
    void rejects_a_programme_row_with_no_programme_key() throws Exception {
        String row = GOOD_ROW.replace("CARD,,,Riyad Bank cards", "PROGRAMME,,,Membership");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("programme_key required when eligibility_kind = PROGRAMME");
    }

    // A row that reaches the service is persisted, so these three columns have to be refused here: an empty
    // merchant_slug violates `slug NOT NULL` inside the stream and aborts the run mid-file, and an empty title_en
    // imports an ACTIVE offer with no title in either language.
    @Test
    void rejects_a_row_with_no_merchant_slug() throws Exception {
        String row = GOOD_ROW.replace("2026-12-13,merchant-a,Merchant A", "2026-12-13,,Merchant A");
        List<SourceRow> rows = rowsOf(row);
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.offerKey()).isEqualTo("seed-a");
        assertThat(rejected.reasons()).containsExactly("merchant_slug is required");
    }

    @Test
    void rejects_a_row_with_no_merchant_name_en() throws Exception {
        String row = GOOD_ROW.replace("merchant-a,Merchant A,,DINING", "merchant-a,,,DINING");
        List<SourceRow> rows = rowsOf(row);
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.reasons()).containsExactly("merchant_name_en is required");
    }

    @Test
    void rejects_a_row_with_no_title_en() throws Exception {
        String row = GOOD_ROW.replace("BOTH,\"25% off, all day\",", "BOTH,,");
        List<SourceRow> rows = rowsOf(row);
        assertThat(rows).singleElement().isInstanceOf(SourceRow.Rejected.class);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.getFirst();
        assertThat(rejected.reasons()).containsExactly("title_en is required");
    }

    @Test
    void rejects_an_unknown_day_token() throws Exception {
        String row = GOOD_ROW.replace("2027-12-01,,", "2027-12-01,MON|FUNDAY,");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("days_of_week token 'FUNDAY' is not MON..SUN");
    }

    @Test
    void rejects_coordinates_without_a_city_and_coordinates_without_a_pair() throws Exception {
        String noCity = GOOD_ROW.replace("SERVICE,,,,,,,,,,,,CARD", "SERVICE,,,,,,21.227739,40.421364,,,,,CARD");
        assertThat(((SourceRow.Rejected) rowsOf(noCity).getFirst()).reasons()).containsExactly(
            "city required when latitude/longitude are present"
        );

        String loneLatitude = GOOD_ROW.replace("SERVICE,,,,,,,,,,,,CARD", "SERVICE,,,,,,21.227739,,,,,,CARD");
        assertThat(((SourceRow.Rejected) rowsOf(loneLatitude).getFirst()).reasons()).containsExactly(
            "latitude and longitude must both be present or both be empty"
        );
    }
}

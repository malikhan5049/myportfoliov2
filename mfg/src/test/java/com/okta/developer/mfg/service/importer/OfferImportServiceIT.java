package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;

@IntegrationTest
class OfferImportServiceIT {

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @TempDir
    Path dir;

    private long count(String table, String where) {
        return db.sql("SELECT count(*) FROM " + table + " WHERE " + where).map((r, md) -> r.get(0, Long.class)).one().block();
    }

    private long countByKey(String sql, String key) {
        return db.sql(sql).bind("key", key).map((r, md) -> r.get(0, Long.class)).one().block();
    }

    private String stringByKey(String sql, String key) {
        return db.sql(sql).bind("key", key).map((r, md) -> r.get(0, String.class)).one().block();
    }

    private Integer intByKey(String sql, String key) {
        return db.sql(sql).bind("key", key).map((r, md) -> r.get(0, Integer.class)).one().block();
    }

    private static final String SEED_OFFERS = "offer_key LIKE 'seed-%' OR offer_key LIKE 'entertainer-ksa-%'";
    private static final String SEED_CHILDREN = "offer_id IN (SELECT id FROM offer WHERE " + SEED_OFFERS + ")";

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
        "notes",
        "currency",
        "country_code",
        "market_scope",
        "promo_code",
        "benefit_type",
        "benefit_value"
    );

    private static final String HEADER = String.join(",", COLUMNS) + "\n";

    private static CsvRowBuilder row(String offerKey) {
        return new CsvRowBuilder(offerKey);
    }

    private static final class CsvRowBuilder {

        private final Map<String, String> cells = new LinkedHashMap<>();

        CsvRowBuilder(String offerKey) {
            cells.put("offer_key", offerKey);
            cells.put("source_tier", "SEED");
            cells.put("source_url", "https://example.test/offers/" + offerKey);
            cells.put("last_verified_at", "2026-12-13");
            cells.put("merchant_slug", "equal-cafe");
            cells.put("merchant_name_en", "Equal Cafe");
            cells.put("category", "DINING");
            cells.put("channel", "IN_STORE");
            cells.put("title_en", "25% off breakfast");
            cells.put("condition", "SERVICE");
            cells.put("eligibility_kind", "NONE");
            cells.put("confidence", "MEDIUM");
        }

        CsvRowBuilder with(String column, String value) {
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

    private ImportReport importRows(String fileName, CsvRowBuilder... rows) throws Exception {
        Path file = dir.resolve(fileName);
        StringBuilder content = new StringBuilder(HEADER);
        for (CsvRowBuilder row : rows) {
            content.append(row.toCsv());
        }
        Files.writeString(file, content.toString(), StandardCharsets.UTF_8);
        return offers.importOffers(new CsvOfferSourceAdapter(file)).block();
    }

    @BeforeEach
    void importRegistry() {
        // The Testcontainer is reused across runs and shared by every IT in one, so this class's absolute counts
        // are only exact from an empty feature schema: an ACTIVE row a prefix filter would leave behind is
        // correctly withdrawn by this run's tier-scoped pass, which would put an entry in `withdrawnByTier`.
        // The cleaner empties every table this feature owns - not just offers - and the registry is re-imported
        // on top of it, because the import rows below name merchants and programmes it creates.
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void imports_the_real_file_then_updates_it_without_creating_duplicates() {
        ImportReport first = offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        assertThat(first.rowsRead()).isEqualTo(64);
        assertThat(first.created()).isEqualTo(63);
        assertThat(first.updated()).isZero();
        assertThat(first.rejected()).isEqualTo(1);
        assertThat(first.rejections()).singleElement()
            .satisfies(r -> {
                assertThat(r.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1");
                assertThat(r.reasons()).containsExactly("MISSING_CITY: city required when latitude/longitude are present");
            });
        assertThat(first.withdrawnByTier()).isEmpty();
        // The curated 2026-12-18 seed has 15 CORE rows and 48 BACKGROUND rows. CARD rows are still keyless (scope is
        // separate from product keys), one CORE row carries Arabic, and every Entertainer BOGO row now has content.
        assertThat(first.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 62)
            .containsEntry(WarningCode.CARD_WITHOUT_CARD_KEYS, 41)
            .containsEntry(WarningCode.NON_SPECIFIC_SOURCE_URL, 23)
            .doesNotContainKey(WarningCode.NO_OFFER_CONTENT);
        assertThat(first.warnings().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(126);

        assertThat(count("offer", SEED_OFFERS)).isEqualTo(63);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(63);

        ImportReport second = offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(63);
        assertThat(count("offer", SEED_OFFERS)).isEqualTo(63);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(63);
    }

    @Test
    void writes_the_valid_to_boundary_as_an_exclusive_utc_end_of_day() {
        offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        // `valid_to` is `timestamp without time zone` holding the UTC wall clock, so formatting it directly is the
        // correct read; `AT TIME ZONE 'UTC'` would reinterpret it through the session zone instead.
        String boundary = db
            .sql("SELECT to_char(valid_to, 'YYYY-MM-DD HH24:MI:SS') FROM offer_window "
                + "WHERE offer_id = (SELECT id FROM offer WHERE offer_key = 'seed-equal-cafe-10-off')")
            .map((r, md) -> r.get(0, String.class))
            .one()
            .block();
        assertThat(boundary).isEqualTo("2027-12-02 00:00:00");
    }

    @Test
    void an_empty_arabic_title_imports_with_a_warning_and_stores_null() {
        ImportReport report = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("arabic-probe", SourceTier.SEED)))))
            .block();
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 1);
        assertThat(count("offer", "offer_key = 'arabic-probe' AND title_ar IS NULL")).isEqualTo(1);
    }

    @Test
    void an_offer_key_collides_only_within_its_own_source() {
        SourceDescriptor sourceA = new SourceDescriptor("SOURCE_A", "Source A", null, null, 40);
        SourceDescriptor sourceB = new SourceDescriptor("SOURCE_B", "Source B", null, null, 50);
        List<SourceRow> rows = List.of(new SourceRow.Valid(1, Drafts.of("source-probe", SourceTier.SEED)));

        ImportReport first = offers.importOffers(new ListSourceAdapter(rows, sourceA)).block();
        ImportReport second = offers.importOffers(new ListSourceAdapter(rows, sourceB)).block();

        assertThat(first.created()).isEqualTo(1);
        assertThat(second.created()).isEqualTo(1);
        assertThat(count("offer", "offer_key = 'source-probe'")).isEqualTo(2);
        assertThat(count("offer", "offer_key = 'source-probe' AND source_id IN ('SOURCE_A','SOURCE_B')")).isEqualTo(2);
    }

    @Test
    void source_metadata_and_priority_come_from_the_adapter_descriptor() {
        SourceDescriptor descriptor = new SourceDescriptor(
            "COUPONS_RADAR",
            "Coupons Radar",
            "CC BY 4.0",
            URI.create("https://couponsradar.example/license"),
            40
        );
        ImportReport report = offers
            .importOffers(
                new ListSourceAdapter(
                    List.of(new SourceRow.Valid(1, Drafts.of("descriptor-probe", SourceTier.SEED))),
                    descriptor
                )
            )
            .block();

        assertThat(report.created()).isEqualTo(1);
        assertThat(stringByKey("SELECT source_id FROM offer WHERE offer_key = :key", "descriptor-probe"))
            .isEqualTo("COUPONS_RADAR");
        assertThat(stringByKey("SELECT source_name FROM offer WHERE offer_key = :key", "descriptor-probe"))
            .isEqualTo("Coupons Radar");
        assertThat(stringByKey("SELECT source_license FROM offer WHERE offer_key = :key", "descriptor-probe"))
            .isEqualTo("CC BY 4.0");
        assertThat(stringByKey("SELECT source_attribution_url FROM offer WHERE offer_key = :key", "descriptor-probe"))
            .isEqualTo("https://couponsradar.example/license");
        assertThat(intByKey("SELECT source_priority FROM offer WHERE offer_key = :key", "descriptor-probe"))
            .isEqualTo(40);
    }

    @Test
    void currency_defaults_to_sar_and_preserves_a_supplied_currency() throws Exception {
        importRows("currency-default.csv", row("currency-default-probe"));
        importRows("currency-aed.csv", row("currency-aed-probe").with("currency", "AED"));

        assertThat(stringByKey("SELECT currency FROM offer WHERE offer_key = :key", "currency-default-probe")).isEqualTo("SAR");
        assertThat(stringByKey("SELECT currency FROM offer WHERE offer_key = :key", "currency-aed-probe")).isEqualTo("AED");
    }

    @Test
    void market_benefit_city_and_dedupe_fields_are_persisted_from_the_draft() throws Exception {
        importRows(
            "market-fields.csv",
            row("market-fields-probe")
                .with("city", "Riyadh")
                .with("country_code", "sa")
                .with("market_scope", "country")
                .with("promo_code", "SAVE25")
                .with("benefit_type", "PERCENT")
                .with("benefit_value", "25.50")
        );

        assertThat(stringByKey("SELECT country_code FROM offer WHERE offer_key = :key", "market-fields-probe"))
            .isEqualTo("SA");
        assertThat(stringByKey("SELECT market_scope FROM offer WHERE offer_key = :key", "market-fields-probe"))
            .isEqualTo("COUNTRY");
        assertThat(stringByKey("SELECT city_key FROM offer WHERE offer_key = :key", "market-fields-probe"))
            .isEqualTo("RIYADH");
        assertThat(stringByKey("SELECT promo_code FROM offer WHERE offer_key = :key", "market-fields-probe"))
            .isEqualTo("SAVE25");
        assertThat(stringByKey("SELECT benefit_type FROM offer WHERE offer_key = :key", "market-fields-probe"))
            .isEqualTo("PERCENT");
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer WHERE offer_key = :key AND benefit_value = 25.50 AND length(dedupe_key) = 64",
                "market-fields-probe"
            )
        ).isEqualTo(1);

        importRows(
            "market-defaults.csv",
            row("market-defaults-probe").with("country_code", "SAU").with("market_scope", "REGION")
        );
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer WHERE offer_key = :key AND country_code IS NULL AND city_key IS NULL",
                "market-defaults-probe"
            )
        ).isEqualTo(1);
        assertThat(stringByKey("SELECT market_scope FROM offer WHERE offer_key = :key", "market-defaults-probe"))
            .isEqualTo("GLOBAL");
        assertThat(
            countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND dedupe_key IS NOT NULL", "market-defaults-probe")
        ).isEqualTo(1);
    }

    @Test
    void rejects_a_duplicate_key_inside_one_run_and_a_dangling_card_key() {
        List<SourceRow> rows = List.of(
            new SourceRow.Valid(1, Drafts.of("dup-probe", SourceTier.SEED)),
            new SourceRow.Valid(2, Drafts.of("dup-probe", SourceTier.SEED)),
            new SourceRow.Valid(3, Drafts.withCardKey("bad-card-probe", "no-such-card"))
        );
        ImportReport report = offers.importOffers(new ListSourceAdapter(rows)).block();
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejections()).extracting(RowRejection::reasons)
            .containsExactly(
                List.of("duplicate (source_id, offer_key) in this run"),
                List.of("card key 'no-such-card' is not in card-products.csv")
            );
    }

    @Test
    void core_row_with_an_unknown_card_key_is_rejected() throws Exception {
        ImportReport report = importRows(
            "core-unknown-card.csv",
            row("core-unknown-card-probe")
                .with("dataset_tier", "CORE")
                .with("eligibility_kind", "CARD")
                .with("card_keys", "no-such-card")
        );
        assertThat(report.created()).isZero();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections())
            .singleElement()
            .satisfies(r -> {
                assertThat(r.offerKey()).isEqualTo("core-unknown-card-probe");
                assertThat(r.reasons()).containsExactly("card key 'no-such-card' is not in card-products.csv");
            });
        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "core-unknown-card-probe")).isZero();
    }

    @Test
    void core_row_with_an_unknown_programme_key_is_rejected() throws Exception {
        ImportReport report = importRows(
            "core-unknown-programme.csv",
            row("core-unknown-programme-probe")
                .with("dataset_tier", "CORE")
                .with("eligibility_kind", "PROGRAMME")
                .with("programme_key", "no-such-programme")
                .with("eligibility_text_en", "Members only")
        );
        assertThat(report.created()).isZero();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections())
            .singleElement()
            .satisfies(r -> {
                assertThat(r.offerKey()).isEqualTo("core-unknown-programme-probe");
                assertThat(r.reasons()).containsExactly("programme key 'no-such-programme' is not in membership-programmes.csv");
            });
        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "core-unknown-programme-probe")).isZero();
    }

    @Test
    void background_row_with_an_unknown_card_key_imports_text_only_with_a_warning() throws Exception {
        ImportReport report = importRows(
            "background-unknown-card.csv",
            row("background-unknown-card-probe")
                .with("dataset_tier", "BACKGROUND")
                .with("eligibility_kind", "CARD")
                .with("card_keys", "no-such-card")
        );
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings()).containsEntry(WarningCode.UNKNOWN_CARD_KEY, 1);
        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "background-unknown-card-probe")).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key) " +
                    "AND kind = 'CARD' AND card_product_id IS NULL AND programme_id IS NULL",
                "background-unknown-card-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key) " +
                    "AND card_product_id IS NOT NULL",
                "background-unknown-card-probe"
            )
        ).isZero();
    }

    @Test
    void background_row_with_an_unknown_programme_key_imports_with_a_null_programme_and_a_warning() throws Exception {
        ImportReport report = importRows(
            "background-unknown-programme.csv",
            row("background-unknown-programme-probe")
                .with("dataset_tier", "BACKGROUND")
                .with("eligibility_kind", "PROGRAMME")
                .with("programme_key", "no-such-programme")
                .with("eligibility_text_en", "Members only")
        );
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings()).containsEntry(WarningCode.UNKNOWN_PROGRAMME_KEY, 1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key) " +
                    "AND kind = 'PROGRAMME' AND programme_id IS NULL AND text_en = 'Members only'",
                "background-unknown-programme-probe"
            )
        ).isEqualTo(1);
    }

    @Test
    void core_row_persists_dataset_tier_flyer_and_scope_columns() throws Exception {
        ImportReport report = importRows(
            "core-scope.csv",
            row("core-scope-probe")
                .with("dataset_tier", "CORE")
                .with("flyer_url", "https://bank.example/flyers/coffee.pdf")
                .with("flyer_pages", "8")
                .with("eligibility_kind", "CARD")
                .with("card_issuers", " Saudi National Bank | Al Rajhi Bank ")
                .with("card_networks", "Mada|Mastercard")
                .with("card_types", "credit | debit")
                .with("eligibility_text_en", "Eligible bank cards")
        );
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(stringByKey("SELECT dataset_tier FROM offer WHERE offer_key = :key", "core-scope-probe")).isEqualTo("CORE");
        assertThat(stringByKey("SELECT flyer_url FROM offer WHERE offer_key = :key", "core-scope-probe")).isEqualTo(
            "https://bank.example/flyers/coffee.pdf"
        );
        assertThat(intByKey("SELECT flyer_pages FROM offer WHERE offer_key = :key", "core-scope-probe")).isEqualTo(8);
        assertThat(
            stringByKey(
                "SELECT card_issuer FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "core-scope-probe"
            )
        ).isEqualTo("Saudi National Bank|Al Rajhi Bank");
        assertThat(
            stringByKey(
                "SELECT card_network FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "core-scope-probe"
            )
        ).isEqualTo("Mada|Mastercard");
        assertThat(
            stringByKey(
                "SELECT card_type FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "core-scope-probe"
            )
        ).isEqualTo("credit|debit");
    }

    @Test
    void empty_dataset_tier_persists_the_background_default() throws Exception {
        ImportReport report = importRows("background-default.csv", row("background-default-probe"));
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(stringByKey("SELECT dataset_tier FROM offer WHERE offer_key = :key", "background-default-probe")).isEqualTo(
            "BACKGROUND"
        );
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key) " +
                    "AND card_issuer IS NULL AND card_network IS NULL AND card_type IS NULL",
                "background-default-probe"
            )
        ).isEqualTo(1);
    }

    @Test
    void failed_child_replacement_keeps_the_offers_previous_window_and_rule() throws Exception {
        ImportReport first = importRows(
            "transactional-child-first.csv",
            row("transactional-child-probe")
                .with("eligibility_text_en", "Original rule")
                .with("valid_from", "2026-12-01")
                .with("valid_to", "2027-12-01")
        );
        assertThat(first.created()).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_window WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "transactional-child-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "transactional-child-probe"
            )
        ).isEqualTo(1);

        // Re-importing the same key drops the window and then fails at `eligibility_rule.text_en` (varchar(255)),
        // after both deletes have already run.
        assertThatThrownBy(() ->
            importRows(
                "transactional-child-second.csv",
                row("transactional-child-probe").with("eligibility_text_en", "x".repeat(300))
            )
        ).isInstanceOf(DataAccessException.class);

        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_window WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "transactional-child-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "transactional-child-probe"
            )
        ).isEqualTo(1);
        assertThat(
            stringByKey(
                "SELECT text_en FROM eligibility_rule WHERE offer_id = (SELECT id FROM offer WHERE offer_key = :key)",
                "transactional-child-probe"
            )
        ).isEqualTo("Original rule");
        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "transactional-child-probe")).isEqualTo(1);
    }

    @Test
    void failed_child_replacement_rolls_back_a_new_offer_upsert() throws Exception {
        // A new offer has no previous window to fall back to: if the upsert and the child replacement were not one
        // transaction, the offer row would survive (active, with no window or rule) after the insert failed.
        assertThatThrownBy(() ->
            importRows(
                "failed-child-new-offer.csv",
                row("failed-child-new-offer-probe").with("eligibility_text_en", "x".repeat(300))
            )
        ).isInstanceOf(DataAccessException.class);

        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "failed-child-new-offer-probe")).isZero();
    }

    @Test
    void background_row_with_core_style_url_and_content_violations_persists_with_warnings() throws Exception {
        ImportReport report = importRows(
            "background-violations.csv",
            row("background-violations-probe")
                .with("source_url", "https://bank.example/offers/")
                .with("title_en", "Regular menu prices")
                .with("summary_en", "See cafe for details")
        );
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings())
            .containsEntry(WarningCode.NON_SPECIFIC_SOURCE_URL, 1)
            .containsEntry(WarningCode.NO_OFFER_CONTENT, 1);
        assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key", "background-violations-probe")).isEqualTo(1);
        assertThat(stringByKey("SELECT dataset_tier FROM offer WHERE offer_key = :key", "background-violations-probe")).isEqualTo(
            "BACKGROUND"
        );
        assertThat(stringByKey("SELECT source_url FROM offer WHERE offer_key = :key", "background-violations-probe")).isEqualTo(
            "https://bank.example/offers/"
        );
    }

    @Test
    void import_sets_last_seen_at_and_records_initial_history() throws Exception {
        importRows("lifecycle-initial.csv", row("lifecycle-history-probe"));
        assertThat(
            countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND last_seen_at IS NOT NULL", "lifecycle-history-probe")
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key " +
                    "AND h.from_status IS NULL AND h.to_status = 'ACTIVE' AND h.reason = 'IMPORT'",
                "lifecycle-history-probe"
            )
        ).isEqualTo(1);
    }

    @Test
    void reimport_of_an_active_offer_does_not_duplicate_history() throws Exception {
        importRows("lifecycle-active-first.csv", row("lifecycle-active-probe"));
        importRows("lifecycle-active-second.csv", row("lifecycle-active-probe"));

        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key",
                "lifecycle-active-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND last_seen_at IS NOT NULL", "lifecycle-active-probe")
        ).isEqualTo(1);
        assertThat(stringByKey("SELECT status FROM offer WHERE offer_key = :key", "lifecycle-active-probe")).isEqualTo("ACTIVE");
    }

    @Test
    void import_sets_last_observed_at_to_transaction_time_and_keeps_source_last_verified_at() throws Exception {
        Instant before = Instant.now();
        importRows("observation-time.csv", row("observation-time-probe").with("last_verified_at", "2026-11-01"));
        Instant after = Instant.now();

        LocalDateTime verified = db
            .sql("SELECT last_verified_at FROM offer WHERE offer_key = :key")
            .bind("key", "observation-time-probe")
            .map((r, md) -> r.get(0, LocalDateTime.class))
            .one()
            .block();
        LocalDateTime observed = db
            .sql("SELECT last_observed_at FROM offer WHERE offer_key = :key")
            .bind("key", "observation-time-probe")
            .map((r, md) -> r.get(0, LocalDateTime.class))
            .one()
            .block();

        assertThat(verified.toInstant(ZoneOffset.UTC)).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(observed).isNotNull();
        assertThat(observed.toInstant(ZoneOffset.UTC)).isBetween(
            before.minus(Duration.ofMinutes(5)),
            after.plus(Duration.ofMinutes(5))
        );
        assertThat(stringByKey("SELECT dedupe_key_v2 FROM offer WHERE offer_key = :key", "observation-time-probe"))
            .matches("[0-9a-f]{64}");
    }

    @Test
    void failed_adapter_import_never_advances_last_observed_at() throws Exception {
        importRows("observation-failed-first.csv", row("observation-failed-probe"));
        LocalDateTime recorded = LocalDateTime.of(2026, 11, 1, 0, 0);
        db.sql("UPDATE offer SET last_observed_at = :recorded WHERE offer_key = :key")
            .bind("recorded", recorded)
            .bind("key", "observation-failed-probe")
            .fetch()
            .rowsUpdated()
            .block();

        SourceAdapter failing = new SourceAdapter() {
            @Override
            public Flux<SourceRow> fetch() {
                return Flux.error(new RuntimeException("boom"));
            }
        };
        assertThatThrownBy(() -> offers.importOffers(failing).block()).hasMessageContaining("boom");

        LocalDateTime after = db
            .sql("SELECT last_observed_at FROM offer WHERE offer_key = :key")
            .bind("key", "observation-failed-probe")
            .map((r, md) -> r.get(0, LocalDateTime.class))
            .one()
            .block();
        assertThat(after).isEqualTo(recorded);
    }

    @Test
    void import_persists_distinct_dedupe_key_v2_for_different_titles_or_promos() throws Exception {
        importRows(
            "dedupe-v2.csv",
            row("dedupe-v2-title-a")
                .with("promo_code", "SAVE25")
                .with("benefit_type", "PERCENT")
                .with("benefit_value", "25")
                .with("title_en", "25% off breakfast"),
            row("dedupe-v2-title-b")
                .with("promo_code", "SAVE25")
                .with("benefit_type", "PERCENT")
                .with("benefit_value", "25")
                .with("title_en", "25% off lunch"),
            row("dedupe-v2-promo-c")
                .with("promo_code", "SAVE30")
                .with("benefit_type", "PERCENT")
                .with("benefit_value", "25")
                .with("title_en", "25% off breakfast")
        );

        String keyA = stringByKey("SELECT dedupe_key_v2 FROM offer WHERE offer_key = :key", "dedupe-v2-title-a");
        String keyB = stringByKey("SELECT dedupe_key_v2 FROM offer WHERE offer_key = :key", "dedupe-v2-title-b");
        String keyC = stringByKey("SELECT dedupe_key_v2 FROM offer WHERE offer_key = :key", "dedupe-v2-promo-c");
        assertThat(keyA).matches("[0-9a-f]{64}");
        assertThat(keyB).matches("[0-9a-f]{64}");
        assertThat(keyC).matches("[0-9a-f]{64}");
        assertThat(keyA).isNotEqualTo(keyB).isNotEqualTo(keyC);
        assertThat(keyB).isNotEqualTo(keyC);

        // The legacy key drops the title when both a promo code and a benefit type are present, so the two titles
        // share it while their v2 keys differ.
        String legacyA = stringByKey("SELECT dedupe_key FROM offer WHERE offer_key = :key", "dedupe-v2-title-a");
        String legacyB = stringByKey("SELECT dedupe_key FROM offer WHERE offer_key = :key", "dedupe-v2-title-b");
        assertThat(legacyA).isEqualTo(legacyB);
    }

    @Test
    void withdrawn_offer_reimport_records_reactivation_and_clears_timestamps() throws Exception {
        importRows("lifecycle-reactivation-first.csv", row("lifecycle-reactivation-probe"));
        importRows("lifecycle-reactivation-withdraw.csv", row("lifecycle-reactivation-other"));

        assertThat(stringByKey("SELECT status FROM offer WHERE offer_key = :key", "lifecycle-reactivation-probe")).isEqualTo(
            "WITHDRAWN"
        );
        assertThat(
            countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND withdrawn_at IS NOT NULL", "lifecycle-reactivation-probe")
        ).isEqualTo(1);
        // Simulate an expiry reconciliation stamp so the re-import has to clear both timestamps, not only withdrawn_at.
        db.sql("UPDATE offer SET expired_at = now() AT TIME ZONE 'UTC' WHERE offer_key = :key")
            .bind("key", "lifecycle-reactivation-probe")
            .fetch()
            .rowsUpdated()
            .block();

        importRows("lifecycle-reactivation-second.csv", row("lifecycle-reactivation-probe"));

        assertThat(stringByKey("SELECT status FROM offer WHERE offer_key = :key", "lifecycle-reactivation-probe")).isEqualTo(
            "ACTIVE"
        );
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer WHERE offer_key = :key AND withdrawn_at IS NULL AND expired_at IS NULL",
                "lifecycle-reactivation-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key " +
                    "AND h.from_status = 'ACTIVE' AND h.to_status = 'WITHDRAWN' AND h.reason = 'WITHDRAWN_MISSING'",
                "lifecycle-reactivation-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key " +
                    "AND h.from_status = 'WITHDRAWN' AND h.to_status = 'ACTIVE' AND h.reason = 'IMPORT'",
                "lifecycle-reactivation-probe"
            )
        ).isEqualTo(1);
    }
}

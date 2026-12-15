package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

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

    private long count(String table, String where) {
        return db.sql("SELECT count(*) FROM " + table + " WHERE " + where).map((r, md) -> r.get(0, Long.class)).one().block();
    }

    // The container is shared by every IT in the run, so counts are scoped to the seed key prefixes
    // and never to the whole table: a probe row from another class must not change these numbers.
    private static final String SEED_OFFERS = "offer_key LIKE 'seed-%' OR offer_key LIKE 'entertainer-ksa-%'";
    private static final String SEED_CHILDREN = "offer_id IN (SELECT id FROM offer WHERE " + SEED_OFFERS + ")";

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
        assertThat(first.rowsRead()).isEqualTo(56);
        assertThat(first.created()).isEqualTo(55);
        assertThat(first.updated()).isZero();
        assertThat(first.rejected()).isEqualTo(1);
        assertThat(first.rejections()).singleElement()
            .satisfies(r -> assertThat(r.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1"));
        assertThat(first.withdrawnByTier()).isEmpty();
        assertThat(first.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 55)
            .containsEntry(WarningCode.CARD_WITHOUT_CARD_KEYS, 41);
        assertThat(first.warnings().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(96);

        assertThat(count("offer", SEED_OFFERS)).isEqualTo(55);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(55);

        ImportReport second = offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(55);
        assertThat(count("offer", SEED_OFFERS)).isEqualTo(55);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(55);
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
    void an_offer_key_collides_only_within_its_own_source_tier() {
        List<SourceRow> rows = List.of(
            new SourceRow.Valid(1, Drafts.of("tier-probe", SourceTier.SEED)),
            new SourceRow.Valid(1, Drafts.of("tier-probe", SourceTier.AFFILIATE))
        );
        ImportReport report = offers.importOffers(new ListSourceAdapter(rows)).block();
        assertThat(report.created()).isEqualTo(2);
        assertThat(count("offer", "offer_key = 'tier-probe'")).isEqualTo(2);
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
                List.of("duplicate (source_tier, offer_key) in this run"),
                List.of("card key 'no-such-card' is not in card-products.csv")
            );
    }
}

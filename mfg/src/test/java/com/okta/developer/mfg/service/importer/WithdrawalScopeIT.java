package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.OfferRepository;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class WithdrawalScopeIT {

    @Autowired
    OfferImportService offers;

    @Autowired
    OfferRepository offerRepository;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    BranchRegistryImportService registry;

    @TempDir
    Path dir;

    private static final String HEADER =
        "offer_key,source_tier,dataset_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar," +
        "category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar,flyer_url,flyer_pages," +
        "city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind," +
        "card_keys,card_issuers,card_networks,card_types,programme_key,eligibility_text_en,eligibility_text_ar," +
        "valid_from,valid_to,days_of_week,start_time,end_time,timezone,confidence,notes\n";

    /** A merchant-wide SEED row that imports cleanly unless {@code days_of_week} is not a MON..SUN token. */
    private static String csvRow(String offerKey, String daysOfWeek) {
        String[] cells = {
            offerKey,
            "SEED",
            "",
            "https://example.test/" + offerKey,
            "2026-12-13",
            "equal-cafe",
            "Equal Cafe",
            "",
            "DINING",
            "IN_STORE",
            "Probe offer",
            "",
            "",
            "",
            "SERVICE",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "CARD",
            "",
            "",
            "",
            "",
            "",
            "Probe eligibility",
            "",
            "",
            "",
            daysOfWeek,
            "",
            "",
            "",
            "MEDIUM",
            "",
        };
        return String.join(",", cells) + "\n";
    }

    /**
     * This class counts withdrawals per tier, so it needs an offer set of its own and the registry its probes name:
     * the container is reused across runs and shared by every IT in one, and the probe merchant only resolves
     * because of the import below. Emptying beats retiring: a pre-retired row can never be counted twice.
     */
    @BeforeEach
    void purge_then_import_the_registry() {
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private OfferStatus statusOf(String key) {
        return offerRepository
            .findAll()
            .filter(o -> o.getOfferKey().equals(key))
            .collectList()
            .map(list -> list.get(0).getStatus())
            .block();
    }

    private OfferStatus statusOf(SourceTier tier, String key) {
        String status = db
            .sql("SELECT status FROM offer WHERE source_tier = :tier AND offer_key = :key")
            .bind("tier", tier.name())
            .bind("key", key)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
        return status == null ? null : OfferStatus.valueOf(status);
    }

    private long count(String key) {
        return db
            .sql("SELECT count(*) FROM offer WHERE offer_key = :key")
            .bind("key", key)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private long countByKey(String sql, String key) {
        return db.sql(sql).bind("key", key).map((row, metadata) -> row.get(0, Long.class)).one().block();
    }

    @Test
    void an_affiliate_run_never_withdraws_a_seed_row_with_the_same_key() {
        List<SourceRow> twoAffiliate = List.of(
            new SourceRow.Valid(1, Drafts.of("shared-key", SourceTier.AFFILIATE)),
            new SourceRow.Valid(2, Drafts.of("affiliate-only", SourceTier.AFFILIATE))
        );
        offers.importOffers(new ListSourceAdapter(twoAffiliate)).block();

        ImportReport shrunk = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("shared-key", SourceTier.AFFILIATE)))))
            .block();

        assertThat(shrunk.withdrawnByTier()).containsExactlyInAnyOrderEntriesOf(Map.of(SourceTier.AFFILIATE, 1));
        assertThat(statusOf("affiliate-only")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(statusOf("shared-key")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_seed_run_never_withdraws_an_affiliate_row() {
        offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("seed-side", SourceTier.SEED))))).block();
        offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("affiliate-side", SourceTier.AFFILIATE)))))
            .block();

        ImportReport report = offers.importOffers(new ListSourceAdapter(List.of())).block();

        assertThat(report.withdrawnByTier()).isEmpty();
        assertThat(statusOf("seed-side")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("affiliate-side")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_seed_run_withdraws_only_the_seed_row_missing_from_the_run() {
        offers
            .importOffers(
                new ListSourceAdapter(
                    List.of(
                        new SourceRow.Valid(1, Drafts.of("seed-keep", SourceTier.SEED)),
                        new SourceRow.Valid(2, Drafts.of("seed-drop", SourceTier.SEED)),
                        new SourceRow.Valid(3, Drafts.of("affiliate-keep", SourceTier.AFFILIATE))
                    )
                )
            )
            .block();

        ImportReport report = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("seed-keep", SourceTier.SEED)))))
            .block();

        assertThat(report.withdrawnByTier()).containsExactlyInAnyOrderEntriesOf(Map.of(SourceTier.SEED, 1));
        assertThat(statusOf(SourceTier.SEED, "seed-drop")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(statusOf(SourceTier.SEED, "seed-keep")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf(SourceTier.AFFILIATE, "affiliate-keep")).isEqualTo(OfferStatus.ACTIVE);
        // Nothing is deleted: the withdrawn row is still there, with a status change only.
        assertThat(count("seed-drop")).isEqualTo(1);
    }

    @Test
    void a_repeated_identical_import_withdraws_nothing() {
        List<SourceRow> rows = List.of(
            new SourceRow.Valid(1, Drafts.of("repeat-a", SourceTier.SEED)),
            new SourceRow.Valid(2, Drafts.of("repeat-b", SourceTier.SEED))
        );
        offers.importOffers(new ListSourceAdapter(rows)).block();
        ImportReport second = offers.importOffers(new ListSourceAdapter(rows)).block();

        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(2);
        assertThat(second.withdrawnByTier()).isEmpty();
        assertThat(statusOf("repeat-a")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("repeat-b")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_withdrawn_row_returns_to_active_when_it_reappears() {
        List<SourceRow> one = List.of(new SourceRow.Valid(1, Drafts.of("comeback", SourceTier.SEED)));
        offers.importOffers(new ListSourceAdapter(one)).block();
        offers.importOffers(new ListSourceAdapter(List.of())).block();
        assertThat(statusOf("comeback")).isEqualTo(OfferStatus.ACTIVE);
        offers.importOffers(new ListSourceAdapter(one)).block();
        assertThat(statusOf("comeback")).isEqualTo(OfferStatus.ACTIVE);
    }

    /**
     * A rejected row is present in the file, so it must not be read as "missing from the run": the report shows a
     * rejection, and a withdrawal beside it would be a second, invisible status change of the same key. The run
     * ships one accepted row as well, because a tier with no accepted row is never withdrawn from at all - that
     * scoping rule is what would otherwise mask the defect.
     */
    @Test
    void a_rejected_row_does_not_withdraw_the_offer_it_names() throws Exception {
        offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("rejected-keeps-status", SourceTier.SEED)))))
            .block();
        assertThat(statusOf(SourceTier.SEED, "rejected-keeps-status")).isEqualTo(OfferStatus.ACTIVE);

        Path file = dir.resolve("offers.csv");
        Files.writeString(
            file,
            HEADER + csvRow("rejected-survivor", "") + csvRow("rejected-keeps-status", "FUNDAY"),
            StandardCharsets.UTF_8
        );

        ImportReport report = offers.importOffers(new CsvOfferSourceAdapter(file)).block();

        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections())
            .singleElement()
            .satisfies(r -> assertThat(r.offerKey()).isEqualTo("rejected-keeps-status"));
        assertThat(report.withdrawnByTier()).isEmpty();
        assertThat(statusOf(SourceTier.SEED, "rejected-keeps-status")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(count("rejected-keeps-status")).isEqualTo(1);
    }

    @Test
    void withdrawal_stamps_withdrawn_at_and_records_history() {
        offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("withdrawn-history-probe", SourceTier.SEED)))))
            .block();
        offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("withdrawn-history-keeper", SourceTier.SEED)))))
            .block();

        assertThat(statusOf(SourceTier.SEED, "withdrawn-history-probe")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(
            countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND withdrawn_at IS NOT NULL", "withdrawn-history-probe")
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key " +
                    "AND h.from_status = 'ACTIVE' AND h.to_status = 'WITHDRAWN' AND h.reason = 'WITHDRAWN_MISSING'",
                "withdrawn-history-probe"
            )
        ).isEqualTo(1);
        assertThat(
            countByKey(
                "SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key",
                "withdrawn-history-probe"
            )
        ).isEqualTo(2);
    }
}

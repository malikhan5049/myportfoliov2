package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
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
import reactor.core.publisher.Flux;

/**
 * Withdrawal is scoped by source identity ({@code source_id}), not by source tier: two sources can publish the
 * same tier and each keeps its own offer lifecycle. The probes deliberately share {@code PUBLIC_FEED} across
 * sources to prove the scope never leaks between them.
 */
@IntegrationTest
class WithdrawalScopeIT {

    @Autowired
    OfferImportService offers;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    BranchRegistryImportService registry;

    @TempDir
    Path dir;

    private static final SourceDescriptor SOURCE_A = new SourceDescriptor("SOURCE_A", "Source A", null, null, 100);
    private static final SourceDescriptor SOURCE_B = new SourceDescriptor("SOURCE_B", "Source B", null, null, 100);
    private static final SourceDescriptor SEED_SOURCE = SourceDescriptor.seed();

    private static final String HEADER =
        "offer_key,source_tier,dataset_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar," +
        "category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar,flyer_url,flyer_pages," +
        "city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind," +
        "card_keys,card_issuers,card_networks,card_types,programme_key,eligibility_text_en,eligibility_text_ar," +
        "valid_from,valid_to,days_of_week,start_time,end_time,timezone,confidence,notes\n";

    /** A merchant-wide SEED row that imports cleanly unless {@code days_of_week} is not a MON..SUN token. */
    private static String csvRow(String offerKey, String daysOfWeek) {
        String[] cells = {
            offerKey, "SEED", "", "https://example.test/" + offerKey, "2026-12-13", "equal-cafe", "Equal Cafe",
            "", "DINING", "IN_STORE", "Probe offer", "", "", "", "SERVICE", "", "", "", "", "", "", "", "", "",
            "", "", "", "", "CARD", "", "", "", "", "", "Probe eligibility", "", "", "", daysOfWeek, "", "", "",
            "MEDIUM", "",
        };
        return String.join(",", cells) + "\n";
    }
    @BeforeEach
    void purge_then_import_the_registry() {
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private static ListSourceAdapter adapter(SourceDescriptor descriptor, SourceRow... rows) {
        return new ListSourceAdapter(List.of(rows), descriptor);
    }

    private static SourceRow valid(String key, SourceTier tier) {
        return new SourceRow.Valid(1, Drafts.of(key, tier));
    }

    private OfferStatus statusOf(String sourceId, String key) {
        String status = db
            .sql("SELECT status FROM offer WHERE source_id = :sourceId AND offer_key = :key")
            .bind("sourceId", sourceId)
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
    void a_source_run_withdraws_only_its_own_missing_rows_even_on_the_same_tier() {
        offers
            .importOffers(
                adapter(SOURCE_A, valid("shared-key", SourceTier.PUBLIC_FEED), valid("a-only", SourceTier.PUBLIC_FEED),
                    valid("same-key", SourceTier.PUBLIC_FEED))
            )
            .block();
        offers
            .importOffers(
                adapter(SOURCE_B, valid("shared-key", SourceTier.PUBLIC_FEED), valid("b-only", SourceTier.PUBLIC_FEED),
                    valid("same-key", SourceTier.PUBLIC_FEED))
            )
            .block();
        assertThat(count("same-key")).isEqualTo(2);

        ImportReport report = offers
            .importOffers(adapter(SOURCE_A, valid("shared-key", SourceTier.PUBLIC_FEED), valid("same-key", SourceTier.PUBLIC_FEED)))
            .block();

        assertThat(report.withdrawnByTier()).containsExactlyInAnyOrderEntriesOf(Map.of(SourceTier.PUBLIC_FEED, 1));
        assertThat(statusOf("SOURCE_A", "a-only")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(statusOf("SOURCE_A", "shared-key")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_A", "same-key")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_B", "b-only")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_B", "shared-key")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_B", "same-key")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(count("same-key")).isEqualTo(2);
        assertThat(count("shared-key")).isEqualTo(2);
    }
    @Test
    void empty_rejected_only_and_failing_runs_withdraw_nothing() {
        offers.importOffers(adapter(SOURCE_A, valid("keep-me", SourceTier.SEED))).block();

        ImportReport empty = offers.importOffers(adapter(SOURCE_A)).block();
        assertThat(empty.withdrawnByTier()).isEmpty();
        assertThat(statusOf("SOURCE_A", "keep-me")).isEqualTo(OfferStatus.ACTIVE);

        ImportReport rejectedOnly = offers
            .importOffers(
                adapter(
                    SOURCE_A,
                    new SourceRow.Rejected(1, "keep-me", SourceTier.SEED, List.of("deliberate rejection"))
                )
            )
            .block();
        assertThat(rejectedOnly.rejected()).isEqualTo(1);
        assertThat(rejectedOnly.withdrawnByTier()).isEmpty();
        assertThat(statusOf("SOURCE_A", "keep-me")).isEqualTo(OfferStatus.ACTIVE);

        SourceAdapter failing = new SourceAdapter() {
            @Override
            public Flux<SourceRow> fetch() {
                return Flux.error(new IllegalStateException("boom"));
            }

            @Override
            public SourceDescriptor descriptor() {
                return SOURCE_A;
            }
        };
        assertThatThrownBy(() -> offers.importOffers(failing).block()).hasMessageContaining("boom");
        assertThat(statusOf("SOURCE_A", "keep-me")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_seed_run_withdraws_only_the_seed_row_missing_from_the_run() {
        offers
            .importOffers(
                adapter(SEED_SOURCE, valid("seed-keep", SourceTier.SEED), valid("seed-drop", SourceTier.SEED))
            )
            .block();
        offers.importOffers(adapter(SOURCE_B, valid("other-keep", SourceTier.PUBLIC_FEED))).block();

        ImportReport report = offers.importOffers(adapter(SEED_SOURCE, valid("seed-keep", SourceTier.SEED))).block();

        assertThat(report.withdrawnByTier()).containsExactlyInAnyOrderEntriesOf(Map.of(SourceTier.SEED, 1));
        assertThat(statusOf("SEED", "seed-drop")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(statusOf("SEED", "seed-keep")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_B", "other-keep")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(count("seed-drop")).isEqualTo(1);
    }
    @Test
    void a_repeated_identical_import_withdraws_nothing() {
        ListSourceAdapter repeated = adapter(
            SOURCE_A,
            valid("repeat-a", SourceTier.SEED),
            valid("repeat-b", SourceTier.SEED)
        );
        offers.importOffers(repeated).block();
        ImportReport second = offers.importOffers(repeated).block();

        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(2);
        assertThat(second.withdrawnByTier()).isEmpty();
        assertThat(statusOf("SOURCE_A", "repeat-a")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("SOURCE_A", "repeat-b")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_withdrawn_row_returns_to_active_when_it_reappears() {
        offers.importOffers(adapter(SOURCE_A, valid("comeback", SourceTier.SEED))).block();
        offers.importOffers(adapter(SOURCE_A, valid("comeback-keeper", SourceTier.SEED))).block();
        assertThat(statusOf("SOURCE_A", "comeback")).isEqualTo(OfferStatus.WITHDRAWN);
        offers.importOffers(adapter(SOURCE_A, valid("comeback", SourceTier.SEED))).block();
        assertThat(statusOf("SOURCE_A", "comeback")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_rejected_row_does_not_withdraw_the_offer_it_names() throws Exception {
        offers.importOffers(adapter(SEED_SOURCE, valid("rejected-keeps-status", SourceTier.SEED))).block();
        assertThat(statusOf("SEED", "rejected-keeps-status")).isEqualTo(OfferStatus.ACTIVE);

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
        assertThat(statusOf("SEED", "rejected-keeps-status")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(count("rejected-keeps-status")).isEqualTo(1);
    }

    @Test
    void withdrawal_stamps_withdrawn_at_and_records_history() {
        offers.importOffers(adapter(SOURCE_A, valid("withdrawn-history-probe", SourceTier.SEED))).block();
        offers.importOffers(adapter(SOURCE_A, valid("withdrawn-history-keeper", SourceTier.SEED))).block();

        assertThat(statusOf("SOURCE_A", "withdrawn-history-probe")).isEqualTo(OfferStatus.WITHDRAWN);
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

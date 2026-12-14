package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.OfferRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

    /**
     * The container is shared by every IT in the run, so an earlier class may have left ACTIVE offers in either
     * tier. Retiring them here keeps this class's per-tier withdrawal counts exact without deleting anything:
     * withdrawal only touches {@code ACTIVE} rows, so a pre-retired row can never be counted twice.
     */
    @BeforeEach
    void retire_rows_left_by_other_classes() {
        db.sql("UPDATE offer SET status = 'WITHDRAWN' WHERE status = 'ACTIVE'").fetch().rowsUpdated().block();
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
        offers.importOffers(
            new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("seed-side", SourceTier.SEED))))
        ).block();
        offers.importOffers(
            new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("affiliate-side", SourceTier.AFFILIATE))))
        ).block();

        ImportReport report = offers.importOffers(new ListSourceAdapter(List.of())).block();

        assertThat(report.withdrawnByTier()).isEmpty();
        assertThat(statusOf("seed-side")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("affiliate-side")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_seed_run_withdraws_only_the_seed_row_missing_from_the_run() {
        offers.importOffers(
            new ListSourceAdapter(
                List.of(
                    new SourceRow.Valid(1, Drafts.of("seed-keep", SourceTier.SEED)),
                    new SourceRow.Valid(2, Drafts.of("seed-drop", SourceTier.SEED)),
                    new SourceRow.Valid(3, Drafts.of("affiliate-keep", SourceTier.AFFILIATE))
                )
            )
        ).block();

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
}

package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class ImportContractIT {

    @Autowired
    OfferImportService offers;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    BranchRegistryImportService registry;

    @BeforeEach
    void purgeThenImportTheRegistry() {
        // The probes below name a merchant from the registry, so emptying the tables and then re-importing it is
        // what keeps them resolvable; a stale merchant from a previous class would otherwise decide the outcome.
        cleaner.purgeAll().block();
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private long count(String sql, String key) {
        return db.sql(sql).bind("key", key).map((row, metadata) -> row.get(0, Long.class)).one().block();
    }

    private OfferStatus statusOf(String key) {
        String status = db
            .sql("SELECT status FROM offer WHERE offer_key = :key")
            .bind("key", key)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
        return status == null ? null : OfferStatus.valueOf(status);
    }

    @Test
    void no_offer_is_servable_without_a_source_url_and_a_verification_date() {
        offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        long unservable = db
            .sql("SELECT count(*) FROM offer WHERE source_url IS NULL OR btrim(source_url) = '' OR last_verified_at IS NULL")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(unservable).isZero();

        ImportReport report = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.withSourceUrl("no-url-probe", "")))))
            .block();
        assertThat(report.created()).isZero();
        assertThat(report.rejections())
            .singleElement()
            .satisfies(r -> assertThat(r.reasons()).containsExactly("source_url is required"));
        assertThat(count("SELECT count(*) FROM offer WHERE offer_key = :key", "no-url-probe")).isZero();
    }

    @Test
    void a_missing_verification_date_is_rejected_before_the_database() {
        ImportReport report = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.withVerifiedAt("no-date-probe", null)))))
            .block();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections().get(0).reasons()).containsExactly("last_verified_at is required");
        assertThat(count("SELECT count(*) FROM offer WHERE offer_key = :key", "no-date-probe")).isZero();
    }

    /**
     * Expiry is a read-time computation over {@code offer_window.valid_to}; the row is never deleted and
     * {@code status} never becomes {@code EXPIRED}. The predicate is stated here for the search side to consume:
     * {@code valid_to} is a naive UTC wall clock, so it is compared against {@code now() AT TIME ZONE 'UTC'} - an
     * unqualified {@code now()} would shift by the host's +03 offset and change the result.
     */
    @Test
    void a_passed_valid_to_is_expired_at_read_time_and_the_row_is_kept() {
        LocalDate passed = LocalDate.now(ZoneOffset.UTC).minusDays(2);
        offers
            .importOffers(
                new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.withValidTo("expired-probe", passed))))
            )
            .block();

        assertThat(statusOf("expired-probe")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(count("SELECT count(*) FROM offer WHERE offer_key = :key", "expired-probe")).isEqualTo(1);

        String expiry =
            "SELECT count(*) FROM offer o JOIN offer_window w ON w.offer_id = o.id " +
            "WHERE o.offer_key = :key AND o.status = 'ACTIVE' AND ";
        long servable = count(expiry + "w.valid_to > (now() AT TIME ZONE 'UTC')", "expired-probe");
        long expired = count(expiry + "w.valid_to <= (now() AT TIME ZONE 'UTC')", "expired-probe");
        assertThat(servable).isZero();
        assertThat(expired).isEqualTo(1);
    }

    @Test
    void an_offer_written_by_the_importer_always_carries_both_servability_fields() {
        offers
            .importOffers(
                new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("servable-probe", SourceTier.SEED))))
            )
            .block();

        long unservable = db
            .sql(
                "SELECT count(*) FROM offer WHERE offer_key = :key AND " +
                    "(source_url IS NULL OR btrim(source_url) = '' OR last_verified_at IS NULL)"
            )
            .bind("key", "servable-probe")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(unservable).isZero();
    }
}

package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.Drafts;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;
import reactor.core.publisher.Flux;

@IntegrationTest
@TestPropertySource(properties = { "mfg.lifecycle.max-attempts=3", "mfg.lifecycle.retry-backoff=PT0.01S" })
class OfferIngestionServiceIT {

    private static final String SUCCEEDING_OFFER_KEY = "ingest-probe";

    @Autowired
    OfferIngestionService ingestion;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_then_import_registry() {
        cleaner.purgeAll().block();
        // The probe draft names the seed merchant and programme, so the registry must exist before a row can persist.
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private record RunRow(
        String sourceName,
        String status,
        LocalDateTime finishedAt,
        int rowsRead,
        int offersCreated,
        int offersUpdated,
        int offersWithdrawn,
        int rowsRejected,
        int attempts,
        String errorMessage
    ) {}

    private RunRow loadRun(long runId) {
        return db
            .sql(
                "SELECT source_name, status, finished_at, rows_read, offers_created, offers_updated, " +
                    "offers_withdrawn, rows_rejected, attempts, error_message FROM import_run WHERE id = :id"
            )
            .bind("id", runId)
            .map((row, metadata) ->
                new RunRow(
                    row.get(0, String.class),
                    row.get(1, String.class),
                    row.get(2, LocalDateTime.class),
                    row.get(3, Integer.class),
                    row.get(4, Integer.class),
                    row.get(5, Integer.class),
                    row.get(6, Integer.class),
                    row.get(7, Integer.class),
                    row.get(8, Integer.class),
                    row.get(9, String.class)
                )
            )
            .one()
            .block();
    }

    private long runCount() {
        return db.sql("SELECT count(*) FROM import_run").map((row, metadata) -> row.get(0, Long.class)).one().block();
    }

    private long rejectedCount() {
        return db
            .sql("SELECT count(*) FROM import_rejected_row")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private List<String> rejectedReasons(long runId) {
        return db
            .sql("SELECT reasons FROM import_rejected_row WHERE run_id = :runId ORDER BY row_number")
            .bind("runId", runId)
            .map((row, metadata) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    /** Counts every subscription to {@link SourceAdapter#fetch()} and delegates each attempt to {@code response}. */
    private static SourceAdapter adapterCounting(AtomicInteger subscriptions, IntFunction<Flux<SourceRow>> response) {
        return () ->
            Flux.defer(() -> {
                int attempt = subscriptions.incrementAndGet();
                return response.apply(attempt);
            });
    }

    @Test
    void a_successful_ingestion_persists_the_run_counts_and_rejections() {
        ListSourceAdapter adapter = new ListSourceAdapter(
            List.of(
                new SourceRow.Valid(1, Drafts.of(SUCCEEDING_OFFER_KEY, SourceTier.SEED)),
                new SourceRow.Rejected(2, "ingest-bad", SourceTier.SEED, List.of("missing city", "bad url"))
            )
        );

        ImportRunOutcome outcome = ingestion.ingest(adapter, "seed.csv").block();

        assertThat(outcome).isNotNull();
        assertThat(outcome.status()).isEqualTo(ImportRunStatus.SUCCEEDED);
        assertThat(outcome.attempts()).isEqualTo(1);
        assertThat(outcome.errorMessage()).isNull();
        assertThat(outcome.report()).isNotNull();
        assertThat(outcome.report().rowsRead()).isEqualTo(2);
        assertThat(outcome.report().created()).isEqualTo(1);
        assertThat(outcome.report().rejected()).isEqualTo(1);

        assertThat(runCount()).isEqualTo(1);
        RunRow run = loadRun(outcome.runId());
        assertThat(run.sourceName()).isEqualTo("seed.csv");
        assertThat(run.status()).isEqualTo("SUCCEEDED");
        assertThat(run.finishedAt()).isNotNull();
        assertThat(run.rowsRead()).isEqualTo(2);
        assertThat(run.offersCreated()).isEqualTo(1);
        assertThat(run.offersUpdated()).isZero();
        assertThat(run.offersWithdrawn()).isZero();
        assertThat(run.rowsRejected()).isEqualTo(1);
        assertThat(run.attempts()).isEqualTo(1);
        assertThat(run.errorMessage()).isNull();

        assertThat(rejectedReasons(outcome.runId())).containsExactly("missing city | bad url");
    }

    @Test
    void a_transient_failure_is_retried_and_succeeds_on_the_second_attempt() {
        AtomicInteger subscriptions = new AtomicInteger();
        SourceAdapter adapter = adapterCounting(subscriptions, attempt -> {
            if (attempt == 1) {
                return Flux.error(new IllegalStateException("transient csv read failure"));
            }
            return Flux.just(new SourceRow.Valid(1, Drafts.of(SUCCEEDING_OFFER_KEY, SourceTier.SEED)));
        });

        ImportRunOutcome outcome = ingestion.ingest(adapter, "flaky.csv").block();

        assertThat(outcome).isNotNull();
        assertThat(outcome.status()).isEqualTo(ImportRunStatus.SUCCEEDED);
        assertThat(outcome.attempts()).isEqualTo(2);
        assertThat(outcome.errorMessage()).isNull();
        assertThat(outcome.report()).isNotNull();
        assertThat(outcome.report().created()).isEqualTo(1);
        assertThat(subscriptions.get()).isEqualTo(2);

        assertThat(runCount()).isEqualTo(1);
        RunRow run = loadRun(outcome.runId());
        assertThat(run.sourceName()).isEqualTo("flaky.csv");
        assertThat(run.status()).isEqualTo("SUCCEEDED");
        assertThat(run.finishedAt()).isNotNull();
        assertThat(run.offersCreated()).isEqualTo(1);
        assertThat(run.rowsRejected()).isZero();
        assertThat(run.attempts()).isEqualTo(2);
        assertThat(run.errorMessage()).isNull();
        assertThat(rejectedCount()).isZero();
    }

    @Test
    void an_always_failing_adapter_records_a_failed_run_after_max_attempts_without_throwing() {
        AtomicInteger subscriptions = new AtomicInteger();
        String longMessage = "boom ".repeat(400);
        SourceAdapter adapter = adapterCounting(subscriptions, attempt ->
            Flux.error(new IllegalStateException(longMessage))
        );

        ImportRunOutcome outcome = ingestion.ingest(adapter, "broken.csv").block();

        assertThat(outcome).isNotNull();
        assertThat(outcome.status()).isEqualTo(ImportRunStatus.FAILED);
        assertThat(outcome.attempts()).isEqualTo(3);
        assertThat(outcome.report()).isNull();
        assertThat(outcome.errorMessage()).isNotNull().hasSize(1024);
        assertThat(subscriptions.get()).isEqualTo(3);

        assertThat(runCount()).isEqualTo(1);
        RunRow run = loadRun(outcome.runId());
        assertThat(run.sourceName()).isEqualTo("broken.csv");
        assertThat(run.status()).isEqualTo("FAILED");
        assertThat(run.finishedAt()).isNotNull();
        assertThat(run.rowsRead()).isZero();
        assertThat(run.offersCreated()).isZero();
        assertThat(run.offersUpdated()).isZero();
        assertThat(run.offersWithdrawn()).isZero();
        assertThat(run.rowsRejected()).isZero();
        assertThat(run.attempts()).isEqualTo(3);
        assertThat(run.errorMessage()).isNotNull().hasSize(1024);
        assertThat(rejectedCount()).isZero();
    }
}

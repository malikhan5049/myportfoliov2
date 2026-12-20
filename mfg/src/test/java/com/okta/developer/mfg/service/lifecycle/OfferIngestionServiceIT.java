package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.ImportRunRepository;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.Drafts;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.time.Duration;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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

    @MockitoSpyBean
    ImportRunRepository runs;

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

    private long runCountWithStatus(String status) {
        return db
            .sql("SELECT count(*) FROM import_run WHERE status = :status")
            .bind("status", status)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private long offerCount(String offerKey) {
        return db
            .sql("SELECT count(*) FROM offer WHERE offer_key = :key")
            .bind("key", offerKey)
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

    @Test
    void a_rejected_row_persistence_failure_rolls_back_the_succeeded_run_row() {
        doReturn(Mono.error(new IllegalStateException("rejected row insert failed")))
            .when(runs)
            .insertRejectedRow(anyLong(), anyInt(), any(), anyList());
        ListSourceAdapter adapter = new ListSourceAdapter(
            List.of(
                new SourceRow.Valid(1, Drafts.of(SUCCEEDING_OFFER_KEY, SourceTier.SEED)),
                new SourceRow.Rejected(2, "ingest-bad", SourceTier.SEED, List.of("missing city"))
            )
        );

        assertThatThrownBy(() -> ingestion.ingest(adapter, "reject-fail.csv").block())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("rejected row insert failed");

        assertThat(runCount()).isEqualTo(1);
        assertThat(runCountWithStatus("SUCCEEDED")).isZero();
        assertThat(runCountWithStatus("RUNNING")).isEqualTo(1);
        assertThat(rejectedCount()).isZero();
    }

    @Test
    void final_attempt_counts_cover_only_the_final_attempt_when_an_earlier_attempt_committed_an_offer() {
        AtomicInteger subscriptions = new AtomicInteger();
        SourceAdapter adapter = adapterCounting(subscriptions, attempt -> {
            if (attempt == 1) {
                // Let the first row commit before the stream fails, as a mid-file read failure would after a slow row.
                return Flux.concat(
                    Flux.just(new SourceRow.Valid(1, Drafts.of("earlier-attempt-offer", SourceTier.SEED))),
                    Mono
                        .delay(Duration.ofMillis(500))
                        .thenMany(Flux.<SourceRow>error(new IllegalStateException("failure after first offer committed")))
                );
            }
            return Flux.just(new SourceRow.Valid(1, Drafts.of("final-attempt-offer", SourceTier.SEED)));
        });

        ImportRunOutcome outcome = ingestion.ingest(adapter, "retry-after-partial.csv").block();

        assertThat(outcome).isNotNull();
        assertThat(outcome.status()).isEqualTo(ImportRunStatus.SUCCEEDED);
        assertThat(outcome.attempts()).isEqualTo(2);
        assertThat(offerCount("earlier-attempt-offer")).isEqualTo(1);
        assertThat(offerCount("final-attempt-offer")).isEqualTo(1);
        RunRow run = loadRun(outcome.runId());
        assertThat(run.status()).isEqualTo("SUCCEEDED");
        assertThat(run.rowsRead()).isEqualTo(1);
        assertThat(run.offersCreated()).isEqualTo(1);
        assertThat(run.offersUpdated()).isZero();
        assertThat(run.attempts()).isEqualTo(2);
    }

    @Test
    void an_earlier_failed_attempt_can_commit_an_offer_while_the_failed_run_reports_zero_counts() {
        AtomicInteger subscriptions = new AtomicInteger();
        SourceAdapter adapter = adapterCounting(subscriptions, attempt -> {
            if (attempt == 1) {
                // Let the first row commit before the stream fails, as a mid-file read failure would after a slow row.
                return Flux.concat(
                    Flux.just(new SourceRow.Valid(1, Drafts.of("failed-attempt-committed", SourceTier.SEED))),
                    Mono
                        .delay(Duration.ofMillis(500))
                        .thenMany(Flux.<SourceRow>error(new IllegalStateException("failure after first offer committed")))
                );
            }
            return Flux.error(new IllegalStateException("still failing"));
        });

        ImportRunOutcome outcome = ingestion.ingest(adapter, "always-failing.csv").block();

        assertThat(outcome).isNotNull();
        assertThat(outcome.status()).isEqualTo(ImportRunStatus.FAILED);
        assertThat(outcome.attempts()).isEqualTo(3);
        assertThat(offerCount("failed-attempt-committed")).isEqualTo(1);
        RunRow run = loadRun(outcome.runId());
        assertThat(run.status()).isEqualTo("FAILED");
        assertThat(run.rowsRead()).isZero();
        assertThat(run.offersCreated()).isZero();
    }
}

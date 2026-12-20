package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class ImportRunRepositoryIT {

    private static final Instant STARTED_AT = Instant.parse("2026-12-20T10:15:30Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-12-20T10:16:00Z");

    @Autowired
    ImportRunRepository runs;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    private record RunRow(
        String sourceName,
        String status,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        int rowsRead,
        int offersCreated,
        int offersUpdated,
        int offersWithdrawn,
        int rowsRejected,
        int attempts,
        String errorMessage
    ) {}

    private record RejectedRow(int rowNumber, String offerKey, String reasons) {}

    private RunRow loadRun(long runId) {
        return db
            .sql(
                "SELECT source_name, status, started_at, finished_at, rows_read, offers_created, offers_updated, " +
                    "offers_withdrawn, rows_rejected, attempts, error_message FROM import_run WHERE id = :id"
            )
            .bind("id", runId)
            .map((row, metadata) ->
                new RunRow(
                    row.get(0, String.class),
                    row.get(1, String.class),
                    row.get(2, LocalDateTime.class),
                    row.get(3, LocalDateTime.class),
                    row.get(4, Integer.class),
                    row.get(5, Integer.class),
                    row.get(6, Integer.class),
                    row.get(7, Integer.class),
                    row.get(8, Integer.class),
                    row.get(9, Integer.class),
                    row.get(10, String.class)
                )
            )
            .one()
            .block();
    }

    private List<RejectedRow> rejectedRows(long runId) {
        return db
            .sql("SELECT row_number, offer_key, reasons FROM import_rejected_row WHERE run_id = :runId ORDER BY row_number")
            .bind("runId", runId)
            .map((row, metadata) ->
                new RejectedRow(row.get(0, Integer.class), row.get(1, String.class), row.get(2, String.class))
            )
            .all()
            .collectList()
            .block();
    }

    @Test
    void start_and_finish_succeeded_persists_counts_and_rejected_rows() {
        Long runId = runs.startRun("seed.csv", STARTED_AT).block();
        assertThat(runId).isNotNull();

        RunRow running = loadRun(runId);
        assertThat(running.sourceName()).isEqualTo("seed.csv");
        assertThat(running.status()).isEqualTo("RUNNING");
        assertThat(running.startedAt()).isEqualTo(LocalDateTime.ofInstant(STARTED_AT, ZoneOffset.UTC));
        assertThat(running.finishedAt()).isNull();
        assertThat(running.rowsRead()).isZero();
        assertThat(running.offersCreated()).isZero();
        assertThat(running.offersUpdated()).isZero();
        assertThat(running.offersWithdrawn()).isZero();
        assertThat(running.rowsRejected()).isZero();
        assertThat(running.attempts()).isZero();
        assertThat(running.errorMessage()).isNull();

        runs.finishRun(runId, ImportRunStatus.SUCCEEDED, FINISHED_AT, 5, 2, 1, 1, 1, 2, null).block();
        runs.insertRejectedRow(runId, 3, "seed-bad", List.of("missing city", "bad url")).block();

        RunRow finished = loadRun(runId);
        assertThat(finished.status()).isEqualTo("SUCCEEDED");
        assertThat(finished.finishedAt()).isEqualTo(LocalDateTime.ofInstant(FINISHED_AT, ZoneOffset.UTC));
        assertThat(finished.rowsRead()).isEqualTo(5);
        assertThat(finished.offersCreated()).isEqualTo(2);
        assertThat(finished.offersUpdated()).isEqualTo(1);
        assertThat(finished.offersWithdrawn()).isEqualTo(1);
        assertThat(finished.rowsRejected()).isEqualTo(1);
        assertThat(finished.attempts()).isEqualTo(2);
        assertThat(finished.errorMessage()).isNull();

        assertThat(rejectedRows(runId))
            .singleElement()
            .satisfies(row -> {
                assertThat(row.rowNumber()).isEqualTo(3);
                assertThat(row.offerKey()).isEqualTo("seed-bad");
                assertThat(row.reasons()).isEqualTo("missing city | bad url");
            });
    }

    @Test
    void finish_failed_stores_the_error_message_and_zero_counts() {
        Long runId = runs.startRun("broken.csv", STARTED_AT).block();
        assertThat(runId).isNotNull();

        runs
            .finishRun(runId, ImportRunStatus.FAILED, FINISHED_AT, 0, 0, 0, 0, 0, 3, "IllegalStateException: boom")
            .block();

        RunRow failed = loadRun(runId);
        assertThat(failed.sourceName()).isEqualTo("broken.csv");
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(failed.finishedAt()).isEqualTo(LocalDateTime.ofInstant(FINISHED_AT, ZoneOffset.UTC));
        assertThat(failed.rowsRead()).isZero();
        assertThat(failed.offersCreated()).isZero();
        assertThat(failed.offersUpdated()).isZero();
        assertThat(failed.offersWithdrawn()).isZero();
        assertThat(failed.rowsRejected()).isZero();
        assertThat(failed.attempts()).isEqualTo(3);
        assertThat(failed.errorMessage()).isEqualTo("IllegalStateException: boom");
        assertThat(rejectedRows(runId)).isEmpty();
    }

    @Test
    void insert_rejected_row_truncates_oversized_offer_key_and_reasons_to_column_limits() {
        Long runId = runs.startRun("oversized.csv", STARTED_AT).block();
        assertThat(runId).isNotNull();

        String offerKey = "k".repeat(400);
        String firstReason = "r".repeat(1500);
        String secondReason = "s".repeat(1500);
        runs.insertRejectedRow(runId, 1, offerKey, List.of(firstReason, secondReason)).block();

        assertThat(rejectedRows(runId))
            .singleElement()
            .satisfies(row -> {
                assertThat(row.offerKey()).hasSize(255).isEqualTo("k".repeat(255));
                assertThat(row.reasons())
                    .hasSize(2048)
                    .isEqualTo((firstReason + " | " + secondReason).substring(0, 2048));
            });
    }
}

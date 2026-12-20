package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Persists offer ingestion runs and the rows an import rejected, so every admin, CLI and scheduled trigger leaves
 * an auditable trace in {@code import_run} and {@code import_rejected_row}.
 *
 * <p>Timestamps are naive UTC wall clocks, matching every other timestamp column in this schema: an {@link Instant}
 * is bound as a UTC {@link LocalDateTime}, and the status is bound as its enum name.
 */
@Repository
public class ImportRunRepository {

    private static final String START_RUN_SQL =
        "INSERT INTO import_run (source_name, status, started_at) VALUES (:sourceName, :status, :startedAt) RETURNING id";

    private static final String FINISH_RUN_SQL =
        "UPDATE import_run SET status = :status, finished_at = :finishedAt, rows_read = :rowsRead, " +
        "offers_created = :offersCreated, offers_updated = :offersUpdated, offers_withdrawn = :offersWithdrawn, " +
        "rows_rejected = :rowsRejected, attempts = :attempts, error_message = :errorMessage WHERE id = :runId";

    private static final String INSERT_REJECTED_ROW_SQL =
        "INSERT INTO import_rejected_row (run_id, row_number, offer_key, reasons) " +
        "VALUES (:runId, :rowNumber, :offerKey, :reasons)";

    private final DatabaseClient db;

    public ImportRunRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Inserts a {@code RUNNING} run and returns its generated id. */
    public Mono<Long> startRun(String sourceName, Instant startedAt) {
        return db
            .sql(START_RUN_SQL)
            .bind("sourceName", sourceName)
            .bind("status", ImportRunStatus.RUNNING.name())
            .bind("startedAt", utc(startedAt))
            .map((row, metadata) -> row.get(0, Long.class))
            .one();
    }

    /** Completes a run with its final status, counts and optional error message. */
    public Mono<Void> finishRun(
        long runId,
        ImportRunStatus status,
        Instant finishedAt,
        int rowsRead,
        int offersCreated,
        int offersUpdated,
        int offersWithdrawn,
        int rowsRejected,
        int attempts,
        String errorMessage
    ) {
        GenericExecuteSpec spec = db
            .sql(FINISH_RUN_SQL)
            .bind("status", status.name())
            .bind("finishedAt", utc(finishedAt))
            .bind("rowsRead", rowsRead)
            .bind("offersCreated", offersCreated)
            .bind("offersUpdated", offersUpdated)
            .bind("offersWithdrawn", offersWithdrawn)
            .bind("rowsRejected", rowsRejected)
            .bind("attempts", attempts)
            .bind("runId", runId);
        spec = errorMessage == null ? spec.bindNull("errorMessage", String.class) : spec.bind("errorMessage", errorMessage);
        return spec.fetch().rowsUpdated().then();
    }

    /** Stores one rejected row of a run; its reasons are joined with {@code " | "}. */
    public Mono<Void> insertRejectedRow(long runId, int rowNumber, String offerKey, List<String> reasons) {
        GenericExecuteSpec spec = db
            .sql(INSERT_REJECTED_ROW_SQL)
            .bind("runId", runId)
            .bind("rowNumber", rowNumber)
            .bind("reasons", String.join(" | ", reasons));
        spec = offerKey == null ? spec.bindNull("offerKey", String.class) : spec.bind("offerKey", offerKey);
        return spec.fetch().rowsUpdated().then();
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

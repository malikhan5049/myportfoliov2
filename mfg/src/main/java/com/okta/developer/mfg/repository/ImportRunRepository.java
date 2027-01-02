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
 * Persists offer ingestion runs and the rows an import rejected for the scheduled lifecycle ingestion path
 * ({@code OfferIngestionService}), which writes an auditable trace in {@code import_run} and
 * {@code import_rejected_row}. Admin and CLI imports call {@code OfferImportService} directly and are not persisted
 * here.
 *
 * <p>Run counts describe the final attempt only: imports commit per offer, so an earlier failed attempt may already
 * have committed per-offer effects that the final run's counts do not include.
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

    private static final String ABANDON_RUN_IF_RUNNING_SQL =
        "UPDATE import_run SET status = :status, finished_at = :finishedAt, attempts = :attempts, " +
        "error_message = :errorMessage WHERE id = :runId AND status = 'RUNNING'";

    private static final String ABANDON_STALE_RUNS_SQL =
        "UPDATE import_run SET status = :status, finished_at = :finishedAt, error_message = :errorMessage " +
        "WHERE status = 'RUNNING' AND started_at < :cutoff";

    private static final String INSERT_REJECTED_ROW_SQL =
        "INSERT INTO import_rejected_row (run_id, row_number, offer_key, reasons) " +
        "VALUES (:runId, :rowNumber, :offerKey, :reasons)";

    private static final int MAX_OFFER_KEY_LENGTH = 255;
    private static final int MAX_REASONS_LENGTH = 2048;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 1024;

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

    /**
     * Marks one run {@code ABANDONED} only while it is still {@code RUNNING}, returning how many rows were updated
     * (0 or 1). Used when an ingestion subscription is cancelled externally, so a run that already reached a terminal
     * status is never overwritten. The error message is truncated to the column limit.
     */
    public Mono<Integer> abandonRunIfRunning(long runId, int attempts, Instant finishedAt, String errorMessage) {
        GenericExecuteSpec spec = db
            .sql(ABANDON_RUN_IF_RUNNING_SQL)
            .bind("status", ImportRunStatus.ABANDONED.name())
            .bind("finishedAt", utc(finishedAt))
            .bind("attempts", attempts)
            .bind("runId", runId);
        spec = bindErrorMessage(spec, errorMessage);
        return spec.fetch().rowsUpdated().map(Math::toIntExact);
    }

    /**
     * Marks every run still {@code RUNNING} whose {@code started_at} is before {@code cutoff} as {@code ABANDONED},
     * stamping {@code finished_at} with {@code now}. Returns the number of recovered rows.
     */
    public Mono<Integer> abandonStaleRuns(Instant cutoff, Instant now, String message) {
        GenericExecuteSpec spec = db
            .sql(ABANDON_STALE_RUNS_SQL)
            .bind("status", ImportRunStatus.ABANDONED.name())
            .bind("finishedAt", utc(now))
            .bind("cutoff", utc(cutoff));
        spec = bindErrorMessage(spec, message);
        return spec.fetch().rowsUpdated().map(Math::toIntExact);
    }

    private static GenericExecuteSpec bindErrorMessage(GenericExecuteSpec spec, String errorMessage) {
        if (errorMessage == null) {
            return spec.bindNull("errorMessage", String.class);
        }
        return spec.bind("errorMessage", truncate(errorMessage, MAX_ERROR_MESSAGE_LENGTH));
    }

    /**
     * Stores one rejected row of a run; its reasons are joined with {@code " | "}. The key and joined reasons are
     * truncated to the column limits (255 and 2048 characters) so oversized malformed data never fails the insert.
     */
    public Mono<Void> insertRejectedRow(long runId, int rowNumber, String offerKey, List<String> reasons) {
        GenericExecuteSpec spec = db
            .sql(INSERT_REJECTED_ROW_SQL)
            .bind("runId", runId)
            .bind("rowNumber", rowNumber)
            .bind("reasons", truncate(String.join(" | ", reasons), MAX_REASONS_LENGTH));
        String boundedOfferKey = offerKey == null ? null : truncate(offerKey, MAX_OFFER_KEY_LENGTH);
        spec = boundedOfferKey == null ? spec.bindNull("offerKey", String.class) : spec.bind("offerKey", boundedOfferKey);
        return spec.fetch().rowsUpdated().then();
    }

    /** Truncates to {@code maxLength} characters without splitting a surrogate pair at the cut. */
    private static String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        int end = maxLength;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

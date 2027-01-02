package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.repository.ImportRunRepository;
import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.Exceptions;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Runs one offer import as a persisted {@code import_run}, retrying transient failures with a fixed backoff.
 *
 * <p>Every attempt is a fresh subscription to {@link OfferImportService#importOffers(SourceAdapter)}, so the attempt
 * count equals the number of times the adapter was invoked. A failed attempt is retried until
 * {@code mfg.lifecycle.max-attempts} total attempts have been made; the final failure is recorded on the run row and
 * returned to the caller instead of thrown, so the scheduler keeps running after a broken file.
 *
 * <p>Counts on the run row describe the <strong>final attempt only</strong>. Imports commit per offer, so an earlier
 * failed attempt may already have committed per-offer effects (created, updated or withdrawn rows) that the final
 * attempt's report does not include - a {@code FAILED} run can therefore report zero counts while offers from its
 * first attempt exist in the database.
 *
 * <p>On a successful attempt the {@code SUCCEEDED} run completion and every rejected-row insert commit in one
 * transaction, so a failure persisting a rejection rolls back the run row rather than leaving a {@code SUCCEEDED} run
 * with missing rejections.
 */
@Service
public class OfferIngestionService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferIngestionService.class);
    private static final int MAX_ERROR_MESSAGE_LENGTH = 1024;
    private static final String ABANDONED_CANCELLED_MESSAGE = "Abandoned cancelled import run";
    private static final String ABANDONED_STALE_MESSAGE = "Abandoned stale RUNNING import run";

    private final OfferImportService imports;
    private final ImportRunRepository runs;
    private final OfferLifecycleProperties properties;
    private final TransactionalOperator tx;

    public OfferIngestionService(
        OfferImportService imports,
        ImportRunRepository runs,
        OfferLifecycleProperties properties,
        TransactionalOperator tx
    ) {
        this.imports = imports;
        this.runs = runs;
        this.properties = properties;
        this.tx = tx;
    }

    /**
     * Starts a run for {@code adapter}'s source, naming the run with the adapter's stable source id (the design's
     * {@code import_run.source_name} contract), and imports up to {@code maxAttempts} times.
     */
    public Mono<ImportRunOutcome> ingest(SourceAdapter adapter) {
        return ingest(adapter, adapter.descriptor().sourceId());
    }

    /**
     * Starts a run, imports up to {@code maxAttempts} times, and records the outcome on the run row.
     *
     * <p>The import attempt is bounded by {@code mfg.lifecycle.source-timeout}; a timed-out attempt is recorded as a
     * terminal {@code FAILED} run immediately without retrying. If an outer subscriber cancels the ingestion
     * subscription (for example an outer safety timeout or shutdown), the active run is best-effort marked
     * {@code ABANDONED} while still {@code RUNNING} so the row cannot stay {@code RUNNING} forever.
     */
    public Mono<ImportRunOutcome> ingest(SourceAdapter adapter, String sourceName) {
        Instant startedAt = Instant.now();
        return Mono.defer(() -> {
            AtomicLong activeRunId = new AtomicLong(-1L);
            AtomicInteger activeAttempts = new AtomicInteger(1);
            return runs
                .startRun(sourceName, startedAt)
                .flatMap(runId -> {
                    activeRunId.set(runId);
                    return attempt(adapter, runId, 1, activeAttempts);
                })
                .doOnCancel(() -> abandonCancelledRun(activeRunId.get(), activeAttempts.get()));
        });
    }

    /**
     * Marks stale {@code RUNNING} import runs older than {@code mfg.lifecycle.stale-run-threshold} as
     * {@code ABANDONED} and returns how many rows were recovered.
     */
    public Mono<Integer> recoverStaleRuns(Instant now) {
        Duration threshold = properties.staleRunThreshold();
        return runs
            .abandonStaleRuns(now.minus(threshold), now, ABANDONED_STALE_MESSAGE)
            .doOnNext(count -> {
                if (count != null && count > 0) {
                    LOG.info("offer ingestion: abandoned {} stale RUNNING import run(s) older than {}", count, threshold);
                }
            });
    }

    private void abandonCancelledRun(long runId, int attempts) {
        if (runId < 0) {
            return;
        }
        runs
            .abandonRunIfRunning(runId, attempts, Instant.now(), ABANDONED_CANCELLED_MESSAGE)
            .subscribeOn(Schedulers.boundedElastic())
            .subscribe(
                updated -> {},
                error -> LOG.warn("offer ingestion: could not abandon cancelled import run {}", runId, error)
            );
    }

    private Mono<ImportRunOutcome> attempt(SourceAdapter adapter, long runId, int attemptNumber, AtomicInteger activeAttempts) {
        activeAttempts.set(attemptNumber);
        return Mono
            .defer(() -> imports.importOffers(adapter))
            // CsvOfferSourceAdapter parses the file synchronously during subscription, so keep the import attempt off
            // the caller's thread and off the R2DBC event loop.
            .subscribeOn(Schedulers.boundedElastic())
            .timeout(properties.sourceTimeout())
            .map(Attempt::succeeded)
            .onErrorResume(error -> Mono.just(Attempt.failed(error)))
            .flatMap(result -> {
                if (result.report() != null) {
                    return succeed(runId, result.report(), attemptNumber);
                }
                if (isTimeout(result.error())) {
                    // A hung source already consumed the whole source timeout; fail terminally instead of retrying.
                    return fail(runId, attemptNumber, result.error());
                }
                if (attemptNumber < properties.maxAttempts()) {
                    return Mono
                        .delay(properties.retryBackoff())
                        .then(Mono.defer(() -> attempt(adapter, runId, attemptNumber + 1, activeAttempts)));
                }
                return fail(runId, attemptNumber, result.error());
            });
    }

    private static boolean isTimeout(Throwable error) {
        Throwable unwrapped = Exceptions.unwrap(error);
        if (unwrapped instanceof TimeoutException) {
            return true;
        }
        for (Throwable cause = unwrapped.getCause(); cause != null && cause != cause.getCause(); cause = cause.getCause()) {
            if (cause instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    private Mono<ImportRunOutcome> succeed(long runId, ImportReport report, int attempts) {
        Mono<Void> finish = runs.finishRun(
            runId,
            ImportRunStatus.SUCCEEDED,
            Instant.now(),
            report.rowsRead(),
            report.created(),
            report.updated(),
            withdrawn(report),
            report.rejected(),
            attempts,
            null
        );
        Mono<Void> rejected = Flux
            .fromIterable(report.rejections())
            .concatMap(rejection ->
                runs.insertRejectedRow(runId, rejection.rowNumber(), rejection.offerKey(), rejection.reasons())
            )
            .then();
        return tx
            .transactional(finish.then(rejected))
            .thenReturn(new ImportRunOutcome(runId, ImportRunStatus.SUCCEEDED, attempts, report, null));
    }

    private Mono<ImportRunOutcome> fail(long runId, int attempts, Throwable error) {
        String message = errorMessage(error);
        return runs
            .finishRun(runId, ImportRunStatus.FAILED, Instant.now(), 0, 0, 0, 0, 0, attempts, message)
            .thenReturn(new ImportRunOutcome(runId, ImportRunStatus.FAILED, attempts, null, message));
    }

    private static int withdrawn(ImportReport report) {
        return report
            .withdrawnByTier()
            .values()
            .stream()
            .filter(Objects::nonNull)
            .mapToInt(Integer::intValue)
            .sum();
    }

    private static String errorMessage(Throwable error) {
        String detail = error.getMessage();
        String message = detail == null || detail.isBlank()
            ? error.getClass().getSimpleName()
            : error.getClass().getSimpleName() + ": " + detail;
        return message.length() <= MAX_ERROR_MESSAGE_LENGTH ? message : message.substring(0, MAX_ERROR_MESSAGE_LENGTH);
    }

    /** Outcome of one import attempt, kept apart so a failure after a successful import is never retried. */
    private record Attempt(ImportReport report, Throwable error) {
        static Attempt succeeded(ImportReport report) {
            return new Attempt(report, null);
        }

        static Attempt failed(Throwable error) {
            return new Attempt(null, error);
        }
    }
}

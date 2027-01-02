package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.repository.ImportRunRepository;
import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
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

    private static final int MAX_ERROR_MESSAGE_LENGTH = 1024;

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

    /** Starts a run, imports up to {@code maxAttempts} times, and records the outcome on the run row. */
    public Mono<ImportRunOutcome> ingest(SourceAdapter adapter, String sourceName) {
        Instant startedAt = Instant.now();
        return runs.startRun(sourceName, startedAt).flatMap(runId -> attempt(adapter, runId, 1));
    }

    private Mono<ImportRunOutcome> attempt(SourceAdapter adapter, long runId, int attemptNumber) {
        return Mono
            .defer(() -> imports.importOffers(adapter))
            // CsvOfferSourceAdapter parses the file synchronously during subscription, so keep the import attempt off
            // the caller's thread and off the R2DBC event loop.
            .subscribeOn(Schedulers.boundedElastic())
            .map(Attempt::succeeded)
            .onErrorResume(error -> Mono.just(Attempt.failed(error)))
            .flatMap(result -> {
                if (result.report() != null) {
                    return succeed(runId, result.report(), attemptNumber);
                }
                if (attemptNumber < properties.maxAttempts()) {
                    return Mono
                        .delay(properties.retryBackoff())
                        .then(Mono.defer(() -> attempt(adapter, runId, attemptNumber + 1)));
                }
                return fail(runId, attemptNumber, result.error());
            });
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

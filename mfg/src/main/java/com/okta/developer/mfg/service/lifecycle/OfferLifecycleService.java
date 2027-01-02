package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.importer.live.SourceAdapterFactory;
import com.okta.developer.mfg.service.matching.ReferenceDataMaintenanceService;
import com.okta.developer.mfg.service.search.OfferInsightsSnapshotService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.Exceptions;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * One lifecycle pass under the scheduler advisory lock: ingest {@code offers.csv} from the configured drop directory
 * once its {@code offers.csv.ready} marker exists, then run each enabled configured offer source sequentially, then
 * reconcile expired and withdrawn offers. The lock is always released - on success, error and cancellation - and a
 * failed ingestion outcome, or an error thrown by ingestion or one configured source, never prevents the remaining
 * sources or reconciliation. The file-drop ingestion error still surfaces to the caller, while a configured source
 * error is logged, recorded as a failed run and skipped.
 *
 * <p>File drops are handed off atomically: the writer stages {@code offers.csv} and only when it is complete creates
 * {@code offers.csv.ready}. The scheduler ingests only when both are regular files; a {@code SUCCEEDED} outcome
 * deletes the ready marker (keeping {@code offers.csv}) so the same file is not imported hourly, while a
 * {@code FAILED} outcome or an ingestion error keeps the marker in place for the next retry.
 *
 * <p>At the start of each locked pass stale {@code RUNNING} import runs are recovered through
 * {@link OfferIngestionService#recoverStaleRuns(Instant)}; a recovery failure is logged and never blocks the pass.
 * Before ingestion the pass refreshes the bundled reference data through
 * {@link ReferenceDataMaintenanceService}; a refresh failure is logged and never blocks ingestion or reconciliation.
 */
@Service
public class OfferLifecycleService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferLifecycleService.class);
    static final Duration SLOW_RUN_THRESHOLD = Duration.ofSeconds(60);
    private static final long SAFETY_TIMEOUT_MARGIN_MILLIS = 500;

    private final OfferLifecycleProperties properties;
    private final LifecycleLockRepository locks;
    private final OfferIngestionService ingestion;
    private final OfferReconciliationService reconciliation;
    private final OfferLifecycleMetrics metrics;
    private final SourceAdapterFactory sourceAdapterFactory;
    private final ReferenceDataMaintenanceService referenceData;
    private final OfferBackfillService backfill;
    private final OfferInsightsSnapshotService insightsSnapshots;

    public OfferLifecycleService(
        OfferLifecycleProperties properties,
        LifecycleLockRepository locks,
        OfferIngestionService ingestion,
        OfferReconciliationService reconciliation,
        OfferLifecycleMetrics metrics,
        SourceAdapterFactory sourceAdapterFactory,
        ReferenceDataMaintenanceService referenceData,
        OfferBackfillService backfill,
        OfferInsightsSnapshotService insightsSnapshots
    ) {
        this.properties = properties;
        this.locks = locks;
        this.ingestion = ingestion;
        this.reconciliation = reconciliation;
        this.metrics = metrics;
        this.sourceAdapterFactory = sourceAdapterFactory;
        this.referenceData = referenceData;
        this.backfill = backfill;
        this.insightsSnapshots = insightsSnapshots;
    }

    /**
     * Runs one locked lifecycle pass. When {@code tryAcquire} is empty another instance holds the scheduler lock, so
     * ingestion and reconciliation are skipped and the empty report is returned; any empty result from the locked work
     * itself is not mistaken for lock contention.
     */
    public Mono<LifecycleRunSummary> runOnce(Instant now) {
        return locks
            .tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)
            .<Optional<LifecycleLockRepository.LockHandle>>map(Optional::of)
            .defaultIfEmpty(Optional.empty())
            .flatMap(acquired -> {
                if (acquired.isEmpty()) {
                    metrics.recordIngestionSkipped("LOCKED");
                    return Mono.just(new LifecycleRunSummary(false, false, null, new ReconciliationReport(0, 0)));
                }
                LifecycleLockRepository.LockHandle handle = acquired.get();
                return Mono.usingWhen(
                    Mono.just(handle),
                    locked -> runLocked(now),
                    locks::release,
                    (locked, error) -> locks.release(locked),
                    locks::release
                );
            });
    }

    private Mono<LifecycleRunSummary> runLocked(Instant now) {
        long startNanos = System.nanoTime();
        return recoverStaleRuns(now)
            .then(refreshReferenceData())
            .then(Mono.defer(this::ingestIfPresent))
            .onErrorResume(error -> {
                metrics.recordIngestion("FAILED", null);
                return Mono.just(IngestionResult.failed(error));
            })
            .flatMap(result -> ingestConfiguredSources().then(Mono.defer(() -> reconcileThen(now, result))))
            .flatMap(summary -> {
                recordRunDuration(startNanos);
                return Mono.just(summary);
            })
            .doOnError(error -> recordRunDuration(startNanos));
    }

    /** Recovers stale RUNNING import runs first; any error is logged and never blocks the rest of the pass. */
    private Mono<Void> recoverStaleRuns(Instant now) {
        return Mono.defer(() -> ingestion.recoverStaleRuns(now))
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: stale import run recovery failed", error);
                return Mono.empty();
            })
            .then();
    }

    /** Records the whole locked pass duration and warns when it exceeds the slow-run threshold. */
    private void recordRunDuration(long startNanos) {
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startNanos);
        metrics.recordRun(elapsed);
        if (elapsed.compareTo(SLOW_RUN_THRESHOLD) > 0) {
            LOG.warn("offer lifecycle: locked pass took {}ms (threshold {}s)", elapsed.toMillis(), SLOW_RUN_THRESHOLD.toSeconds());
        }
    }

    /** Refreshes bundled reference data first; any error is logged and never blocks the rest of the pass. */
    private Mono<Void> refreshReferenceData() {
        return Mono.defer(referenceData::refresh)
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: reference data refresh failed", error);
                return Mono.empty();
            })
            .then();
    }

    /** Runs each enabled configured source in order; a failing source is logged and never stops the next one. */
    private Mono<Void> ingestConfiguredSources() {
        return Mono.fromCallable(sourceAdapterFactory::enabledAdapters)
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: could not resolve configured sources", error);
                return Mono.just(List.of());
            })
            .flatMapMany(Flux::fromIterable)
            .concatMap(this::ingestConfiguredSource)
            .then();
    }

    private Mono<Void> ingestConfiguredSource(SourceAdapter adapter) {
        Duration sourceTimeout = properties.sourceTimeout();
        // Give ingestion's own source timeout priority so it finalizes the run row; this outer timeout is only a
        // safety net for an ingestion that never settles, and cancellation marks the active run ABANDONED.
        Duration safetyTimeout = sourceTimeout.plusMillis(SAFETY_TIMEOUT_MARGIN_MILLIS);
        return Mono.defer(() -> ingestion.ingest(adapter))
            .timeout(safetyTimeout)
            .doOnNext(outcome -> metrics.recordIngestion(outcome.status().name(), outcome.report()))
            .onErrorResume(error -> {
                if (isTimeout(error)) {
                    LOG.warn("offer lifecycle: configured source {} timed out after {}", adapter.descriptor().sourceId(), safetyTimeout);
                } else {
                    LOG.warn("offer lifecycle: configured source {} failed", adapter.descriptor().sourceId(), error);
                }
                metrics.recordIngestion("FAILED", null);
                return Mono.empty();
            })
            .then();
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

    private Mono<LifecycleRunSummary> reconcileThen(Instant now, IngestionResult result) {
        Mono<ReconciliationReport> reconciled = reconciliation.reconcile(now).doOnNext(metrics::recordReconciliation);
        if (result.error() != null) {
            // Reconciliation still runs after an ingestion error; the original ingestion error is what the caller
            // sees, with a reconciliation failure attached as suppressed instead of masking it.
            return reconciled
                .flatMap(report -> backfillSafely().then(refreshInsightsSafely()).thenReturn(report))
                .onErrorResume(reconcileError -> {
                    result.error().addSuppressed(reconcileError);
                    return Mono.empty();
                })
                .then(Mono.<LifecycleRunSummary>error(result.error()));
        }
        return reconciled.flatMap(report ->
            backfillSafely()
                .then(refreshInsightsSafely())
                .thenReturn(new LifecycleRunSummary(true, result.ran(), result.outcome(), report))
        );
    }

    /** Rebuilds the insights snapshots after reconciliation and backfill; errors are logged, never propagated. */
    private Mono<Void> refreshInsightsSafely() {
        return Mono.defer(insightsSnapshots::refresh)
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: insights snapshot refresh failed", error);
                return Mono.empty();
            })
            .then();
    }

    /** Runs the backfill inside the locked pass after reconciliation; a backfill error is logged, never propagated. */
    private Mono<Void> backfillSafely() {
        return Mono.defer(() -> {
            long startNanos = System.nanoTime();
            return Mono.defer(backfill::recomputeAll)
                .flatMap(report -> {
                    metrics.recordBackfill(Duration.ofNanos(System.nanoTime() - startNanos));
                    return Mono.just(report);
                })
                .doOnError(error -> metrics.recordBackfill(Duration.ofNanos(System.nanoTime() - startNanos)));
        })
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: backfill failed", error);
                return Mono.empty();
            })
            .then();
    }

    private Mono<IngestionResult> ingestIfPresent() {
        return Mono.defer(() ->
            Mono.fromCallable(() -> Optional.ofNullable(resolveDropFiles())).subscribeOn(Schedulers.boundedElastic())
        ).flatMap(maybeDropFiles -> {
            if (maybeDropFiles.isEmpty()) {
                metrics.recordIngestionSkipped("SKIPPED");
                return Mono.just(IngestionResult.skipped());
            }
            DropFiles dropFiles = maybeDropFiles.get();
            return ingestion
                .ingest(new CsvOfferSourceAdapter(dropFiles.offersCsv(), "FILE_DROP_CSV"), "FILE_DROP_CSV")
                .doOnNext(outcome -> metrics.recordIngestion(outcome.status().name(), outcome.report()))
                .flatMap(outcome -> {
                    if (outcome.status() == ImportRunStatus.SUCCEEDED) {
                        return clearReadyMarker(dropFiles.readyMarker()).thenReturn(IngestionResult.completed(outcome));
                    }
                    return Mono.just(IngestionResult.completed(outcome));
                });
        });
    }

    /** Deletes the ready marker after a successful ingest; failure is logged and never fails the lifecycle pass. */
    private Mono<Void> clearReadyMarker(Path readyMarker) {
        return Mono.fromCallable(() -> Files.deleteIfExists(readyMarker))
            .subscribeOn(Schedulers.boundedElastic())
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: could not delete ready marker {}", readyMarker, error);
                return Mono.just(false);
            })
            .then();
    }

    /** Blocking filesystem probe; always invoked on the bounded elastic scheduler, never on the event loop. */
    private DropFiles resolveDropFiles() {
        String dropDirectory = properties.dropDirectory();
        if (dropDirectory == null || dropDirectory.isBlank()) {
            return null;
        }
        Path directory = Path.of(dropDirectory);
        Path offersCsv = directory.resolve("offers.csv");
        Path readyMarker = directory.resolve("offers.csv.ready");
        return Files.isRegularFile(offersCsv) && Files.isRegularFile(readyMarker) ? new DropFiles(offersCsv, readyMarker) : null;
    }

    private record DropFiles(Path offersCsv, Path readyMarker) {}

    private record IngestionResult(boolean ran, ImportRunOutcome outcome, Throwable error) {
        static IngestionResult skipped() {
            return new IngestionResult(false, null, null);
        }

        static IngestionResult completed(ImportRunOutcome outcome) {
            return new IngestionResult(true, outcome, null);
        }

        static IngestionResult failed(Throwable error) {
            return new IngestionResult(true, null, error);
        }
    }
}

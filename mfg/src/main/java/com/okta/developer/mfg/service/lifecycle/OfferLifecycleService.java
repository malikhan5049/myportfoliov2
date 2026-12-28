package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * One lifecycle pass under the scheduler advisory lock: ingest {@code offers.csv} from the configured drop directory
 * once its {@code offers.csv.ready} marker exists, then reconcile expired and withdrawn offers. The lock is always
 * released - on success, error and cancellation - and a failed ingestion outcome, or an error thrown by ingestion,
 * never prevents reconciliation.
 *
 * <p>File drops are handed off atomically: the writer stages {@code offers.csv} and only when it is complete creates
 * {@code offers.csv.ready}. The scheduler ingests only when both are regular files; a {@code SUCCEEDED} outcome
 * deletes the ready marker (keeping {@code offers.csv}) so the same file is not imported hourly, while a
 * {@code FAILED} outcome or an ingestion error keeps the marker in place for the next retry.
 */
@Service
public class OfferLifecycleService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferLifecycleService.class);

    private final OfferLifecycleProperties properties;
    private final LifecycleLockRepository locks;
    private final OfferIngestionService ingestion;
    private final OfferReconciliationService reconciliation;
    private final OfferLifecycleMetrics metrics;

    public OfferLifecycleService(
        OfferLifecycleProperties properties,
        LifecycleLockRepository locks,
        OfferIngestionService ingestion,
        OfferReconciliationService reconciliation,
        OfferLifecycleMetrics metrics
    ) {
        this.properties = properties;
        this.locks = locks;
        this.ingestion = ingestion;
        this.reconciliation = reconciliation;
        this.metrics = metrics;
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
        return ingestIfPresent()
            .onErrorResume(error -> {
                metrics.recordIngestion("FAILED", null);
                return Mono.just(IngestionResult.failed(error));
            })
            .flatMap(result -> reconcileThen(now, result));
    }

    private Mono<LifecycleRunSummary> reconcileThen(Instant now, IngestionResult result) {
        Mono<ReconciliationReport> reconciled = reconciliation.reconcile(now).doOnNext(metrics::recordReconciliation);
        if (result.error() != null) {
            // Reconciliation still runs after an ingestion error; the original ingestion error is what the caller
            // sees, with a reconciliation failure attached as suppressed instead of masking it.
            return reconciled
                .onErrorResume(reconcileError -> {
                    result.error().addSuppressed(reconcileError);
                    return Mono.empty();
                })
                .then(Mono.<LifecycleRunSummary>error(result.error()));
        }
        return reconciled.map(report -> new LifecycleRunSummary(true, result.ran(), result.outcome(), report));
    }

    private Mono<IngestionResult> ingestIfPresent() {
        DropFiles dropFiles = dropFiles();
        if (dropFiles == null) {
            metrics.recordIngestionSkipped("SKIPPED");
            return Mono.just(IngestionResult.skipped());
        }
        return ingestion
            .ingest(new CsvOfferSourceAdapter(dropFiles.offersCsv(), "FILE_DROP_CSV"), "FILE_DROP_CSV")
            .doOnNext(outcome -> metrics.recordIngestion(outcome.status().name(), outcome.report()))
            .flatMap(outcome -> {
                if (outcome.status() == ImportRunStatus.SUCCEEDED) {
                    return clearReadyMarker(dropFiles.readyMarker()).thenReturn(IngestionResult.completed(outcome));
                }
                return Mono.just(IngestionResult.completed(outcome));
            });
    }

    /** Deletes the ready marker after a successful ingest; failure is logged and never fails the lifecycle pass. */
    private Mono<Void> clearReadyMarker(Path readyMarker) {
        return Mono
            .fromCallable(() -> Files.deleteIfExists(readyMarker))
            .subscribeOn(Schedulers.boundedElastic())
            .onErrorResume(error -> {
                LOG.warn("offer lifecycle: could not delete ready marker {}", readyMarker, error);
                return Mono.just(false);
            })
            .then();
    }

    private DropFiles dropFiles() {
        String dropDirectory = properties.dropDirectory();
        if (dropDirectory == null || dropDirectory.isBlank()) {
            return null;
        }
        Path directory = Path.of(dropDirectory);
        Path offersCsv = directory.resolve("offers.csv");
        Path readyMarker = directory.resolve("offers.csv.ready");
        return Files.isRegularFile(offersCsv) && Files.isRegularFile(readyMarker)
            ? new DropFiles(offersCsv, readyMarker)
            : null;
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

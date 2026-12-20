package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * One lifecycle pass under the scheduler advisory lock: ingest {@code offers.csv} from the configured drop directory
 * when it exists, then reconcile expired and withdrawn offers. The lock is always released - on success, error and
 * cancellation - and a failed ingestion outcome never prevents reconciliation.
 */
@Service
public class OfferLifecycleService {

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
     * Runs one locked lifecycle pass. An empty {@code tryAcquire} means another instance holds the scheduler lock, so
     * ingestion and reconciliation are skipped and the empty report is returned.
     */
    public Mono<LifecycleRunSummary> runOnce(Instant now) {
        return Mono.usingWhen(
            locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY),
            handle -> runLocked(now),
            locks::release,
            (handle, error) -> locks.release(handle),
            locks::release
        ).switchIfEmpty(
            Mono.fromSupplier(() -> {
                metrics.recordIngestionSkipped("LOCKED");
                return new LifecycleRunSummary(false, false, null, new ReconciliationReport(0, 0));
            })
        );
    }

    private Mono<LifecycleRunSummary> runLocked(Instant now) {
        return ingestIfPresent().flatMap(ingestionResult ->
            reconciliation
                .reconcile(now)
                .doOnNext(metrics::recordReconciliation)
                .map(report -> new LifecycleRunSummary(true, ingestionResult.ran(), ingestionResult.outcome(), report))
        );
    }

    private Mono<IngestionResult> ingestIfPresent() {
        Path offersCsv = offersCsv();
        if (offersCsv == null) {
            metrics.recordIngestionSkipped("SKIPPED");
            return Mono.just(new IngestionResult(false, null));
        }
        return ingestion
            .ingest(new CsvOfferSourceAdapter(offersCsv), "FILE_DROP_CSV")
            .doOnNext(outcome -> metrics.recordIngestion(outcome.status().name(), outcome.report()))
            .map(outcome -> new IngestionResult(true, outcome));
    }

    private Path offersCsv() {
        String dropDirectory = properties.dropDirectory();
        if (dropDirectory == null || dropDirectory.isBlank()) {
            return null;
        }
        Path offersCsv = Path.of(dropDirectory).resolve("offers.csv");
        return Files.isRegularFile(offersCsv) ? offersCsv : null;
    }

    private record IngestionResult(boolean ran, ImportRunOutcome outcome) {}
}

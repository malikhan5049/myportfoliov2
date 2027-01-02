package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.service.importer.ImportReport;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Records the lifecycle counters and timers for the scheduled lifecycle path: file-drop ingestion runs by outcome,
 * the offers each run touched, the work each reconciliation pass did, and the durations of the locked lifecycle pass
 * and the backfill. Admin and CLI imports call {@code OfferImportService} directly and do not record these meters.
 */
@Component
public class OfferLifecycleMetrics {

    static final String INGEST_RUNS = "mfg.lifecycle.ingest.runs";
    static final String INGEST_OFFERS = "mfg.lifecycle.ingest.offers";
    static final String RECONCILE_OFFERS = "mfg.lifecycle.reconcile.offers";
    static final String RUN_DURATION = "mfg.lifecycle.run.duration";
    static final String BACKFILL_DURATION = "mfg.lifecycle.backfill.duration";

    private final MeterRegistry registry;

    public OfferLifecycleMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Counts one ingestion run; a non-null report also adds the offers it created, updated, withdrew or rejected,
     * with withdrawals summed across source tiers.
     */
    public void recordIngestion(String outcome, ImportReport report) {
        increment(INGEST_RUNS, outcome, 1);
        if (report == null) {
            return;
        }
        increment(INGEST_OFFERS, "created", report.created());
        increment(INGEST_OFFERS, "updated", report.updated());
        increment(INGEST_OFFERS, "withdrawn", withdrawn(report));
        increment(INGEST_OFFERS, "rejected", report.rejected());
    }

    /** Counts an ingestion invocation that never started an import because of a skip or a held lock. */
    public void recordIngestionSkipped(String outcome) {
        increment(INGEST_RUNS, outcome, 1);
    }

    /** Counts the offers one reconciliation pass expired and stamped as withdrawn. */
    public void recordReconciliation(ReconciliationReport report) {
        if (report == null) {
            return;
        }
        increment(RECONCILE_OFFERS, "expired", report.expired());
        increment(RECONCILE_OFFERS, "withdrawn_stamped", report.withdrawnStamped());
    }

    /** Records the duration of one locked lifecycle pass. */
    public void recordRun(Duration duration) {
        recordDuration(RUN_DURATION, duration);
    }

    /** Records the duration of one backfill run inside the lifecycle pass. */
    public void recordBackfill(Duration duration) {
        recordDuration(BACKFILL_DURATION, duration);
    }

    private void recordDuration(String name, Duration duration) {
        if (duration == null || duration.isNegative()) {
            return;
        }
        Timer.builder(name).register(registry).record(duration);
    }

    private void increment(String name, String outcome, int amount) {
        Counter.builder(name).tag("outcome", outcome).register(registry).increment(amount);
    }

    private static int withdrawn(ImportReport report) {
        return report.withdrawnByTier().values().stream().filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
    }
}

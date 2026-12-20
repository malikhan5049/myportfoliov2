package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.ImportReport;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OfferLifecycleMetricsTest {

    private static final String INGEST_RUNS = "mfg.lifecycle.ingest.runs";
    private static final String INGEST_OFFERS = "mfg.lifecycle.ingest.offers";
    private static final String RECONCILE_OFFERS = "mfg.lifecycle.reconcile.offers";

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final OfferLifecycleMetrics metrics = new OfferLifecycleMetrics(registry);

    private Double count(String name, String outcome) {
        var counter = registry.get(name).tag("outcome", outcome).counter();
        return counter == null ? null : counter.count();
    }

    @Test
    void records_ingestion_skips_and_reconciliation_with_the_exact_meters_and_tags() {
        metrics.recordIngestion(
            "SUCCEEDED",
            new ImportReport(3, 1, 1, Map.of(SourceTier.SEED, 2), 1, List.of(), Map.of())
        );
        metrics.recordIngestionSkipped("LOCKED");
        metrics.recordReconciliation(new ReconciliationReport(2, 1));

        assertThat(count(INGEST_RUNS, "SUCCEEDED")).isEqualTo(1.0);
        assertThat(count(INGEST_RUNS, "LOCKED")).isEqualTo(1.0);
        assertThat(count(INGEST_OFFERS, "created")).isEqualTo(1.0);
        assertThat(count(INGEST_OFFERS, "updated")).isEqualTo(1.0);
        assertThat(count(INGEST_OFFERS, "withdrawn")).isEqualTo(2.0);
        assertThat(count(INGEST_OFFERS, "rejected")).isEqualTo(1.0);
        assertThat(count(RECONCILE_OFFERS, "expired")).isEqualTo(2.0);
        assertThat(count(RECONCILE_OFFERS, "withdrawn_stamped")).isEqualTo(1.0);
    }

    @Test
    void a_failed_ingestion_without_a_report_counts_only_the_run() {
        metrics.recordIngestion("FAILED", null);
        metrics.recordIngestionSkipped("SKIPPED");

        assertThat(count(INGEST_RUNS, "FAILED")).isEqualTo(1.0);
        assertThat(count(INGEST_RUNS, "SKIPPED")).isEqualTo(1.0);
        assertThat(registry.find(INGEST_OFFERS).counters()).isEmpty();
    }

    @Test
    void withdrawn_offers_are_summed_across_source_tiers() {
        metrics.recordIngestion(
            "SUCCEEDED",
            new ImportReport(4, 0, 0, Map.of(SourceTier.SEED, 2, SourceTier.AFFILIATE, 3), 0, List.of(), Map.of())
        );

        assertThat(count(INGEST_RUNS, "SUCCEEDED")).isEqualTo(1.0);
        assertThat(count(INGEST_OFFERS, "withdrawn")).isEqualTo(5.0);
    }
}

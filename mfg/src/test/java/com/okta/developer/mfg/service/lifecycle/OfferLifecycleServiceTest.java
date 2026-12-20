package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;

class OfferLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    @TempDir
    Path dir;

    private final LifecycleLockRepository locks = mock(LifecycleLockRepository.class);
    private final OfferIngestionService ingestion = mock(OfferIngestionService.class);
    private final OfferReconciliationService reconciliation = mock(OfferReconciliationService.class);
    private final OfferLifecycleMetrics metrics = mock(OfferLifecycleMetrics.class);

    private LifecycleLockRepository.LockHandle handle;
    private OfferLifecycleService service;

    @BeforeEach
    void setUp() throws IOException {
        handle = mock(LifecycleLockRepository.LockHandle.class);
        Files.writeString(dir.resolve("offers.csv"), "offer_key\n");
        Files.writeString(dir.resolve("offers.csv.ready"), "");
        when(locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)).thenReturn(Mono.just(handle));
        when(locks.release(handle)).thenReturn(Mono.empty());
        when(reconciliation.reconcile(any())).thenReturn(Mono.just(new ReconciliationReport(2, 1)));
        OfferLifecycleProperties properties = new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            dir.toString(),
            7,
            3,
            Duration.ofSeconds(30)
        );
        service = new OfferLifecycleService(properties, locks, ingestion, reconciliation, metrics);
    }

    private static ImportReport report() {
        return new ImportReport(3, 1, 1, Map.of(SourceTier.SEED, 1), 1, List.of(), Map.of());
    }

    @Test
    void a_successful_run_ingests_the_drop_file_reconciles_and_releases_the_lock() {
        ImportReport report = report();
        ImportRunOutcome outcome = new ImportRunOutcome(42L, ImportRunStatus.SUCCEEDED, 1, report, null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestionRan()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(outcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        ArgumentCaptor<SourceAdapter> adapter = ArgumentCaptor.forClass(SourceAdapter.class);
        verify(ingestion).ingest(adapter.capture(), eq("FILE_DROP_CSV"));
        assertThat(adapter.getValue()).isInstanceOf(CsvOfferSourceAdapter.class);

        verify(metrics).recordIngestion("SUCCEEDED", report);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
        verify(metrics, never()).recordIngestionSkipped(anyString());
        assertThat(Files.exists(dir.resolve("offers.csv.ready"))).isFalse();
        assertThat(Files.exists(dir.resolve("offers.csv"))).isTrue();
    }

    @Test
    void a_failed_ingestion_outcome_still_reconciles_and_releases_the_lock() {
        ImportRunOutcome outcome = new ImportRunOutcome(43L, ImportRunStatus.FAILED, 3, null, "boom");
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestionRan()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(outcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(metrics).recordIngestion(eq("FAILED"), isNull());
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
        assertThat(Files.exists(dir.resolve("offers.csv.ready"))).isTrue();
    }

    @Test
    void an_ingestion_error_still_reconciles_releases_the_lock_and_propagates_the_original_error() {
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.error(new IllegalStateException("ingest boom")));

        assertThatThrownBy(() -> service.runOnce(NOW).block())
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("ingest boom");

        verify(metrics).recordIngestion("FAILED", null);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
        assertThat(Files.exists(dir.resolve("offers.csv.ready"))).isTrue();
    }

    @Test
    void a_drop_file_without_the_ready_marker_skips_ingestion_and_withdrawal() throws IOException {
        // A truncated-looking offers.csv is present, but no writer finished signalling it with the ready marker.
        Files.delete(dir.resolve("offers.csv.ready"));
        Files.writeString(dir.resolve("offers.csv"), "offer_key\n");

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestionRan()).isFalse();
        assertThat(summary.ingestion()).isNull();
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(metrics).recordIngestionSkipped("SKIPPED");
        verifyNoInteractions(ingestion);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
    }

    @Test
    void a_reconciliation_error_still_releases_the_lock() {
        ImportRunOutcome outcome = new ImportRunOutcome(44L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));
        when(reconciliation.reconcile(any())).thenReturn(Mono.error(new IllegalStateException("db down")));

        assertThatThrownBy(() -> service.runOnce(NOW).block())
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("db down");

        verify(locks).release(handle);
        verify(metrics, never()).recordReconciliation(any());
    }

    @Test
    void a_reconciliation_error_after_an_ingestion_error_keeps_the_original_ingestion_error() {
        IllegalStateException ingestionError = new IllegalStateException("ingest boom");
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.error(ingestionError));
        IllegalStateException reconciliationError = new IllegalStateException("db down");
        when(reconciliation.reconcile(any())).thenReturn(Mono.error(reconciliationError));

        assertThatThrownBy(() -> service.runOnce(NOW).block()).isSameAs(ingestionError);

        assertThat(ingestionError.getSuppressed()).contains(reconciliationError);
        verify(locks).release(handle);
    }

    @Test
    void a_held_lock_skips_the_whole_pass_without_reconciling() {
        when(locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)).thenReturn(Mono.empty());

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isFalse();
        assertThat(summary.ingestionRan()).isFalse();
        assertThat(summary.ingestion()).isNull();
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(0, 0));

        verify(metrics).recordIngestionSkipped("LOCKED");
        verifyNoInteractions(ingestion, reconciliation);
        verify(locks, never()).release(any());
    }

    @Test
    void a_missing_drop_file_skips_ingestion_but_still_reconciles_and_releases_the_lock() throws IOException {
        Files.delete(dir.resolve("offers.csv"));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestionRan()).isFalse();
        assertThat(summary.ingestion()).isNull();
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(metrics).recordIngestionSkipped("SKIPPED");
        verifyNoInteractions(ingestion);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
    }
}

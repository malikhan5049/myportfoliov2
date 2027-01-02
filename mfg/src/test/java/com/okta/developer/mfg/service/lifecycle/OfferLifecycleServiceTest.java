package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import com.okta.developer.mfg.service.importer.live.SourceAdapterFactory;
import com.okta.developer.mfg.service.matching.ReferenceDataMaintenanceReport;
import com.okta.developer.mfg.service.matching.ReferenceDataMaintenanceService;
import com.okta.developer.mfg.service.search.OfferInsightsSnapshotService;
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
import org.mockito.InOrder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class OfferLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    @TempDir
    Path dir;

    private final LifecycleLockRepository locks = mock(LifecycleLockRepository.class);
    private final OfferIngestionService ingestion = mock(OfferIngestionService.class);
    private final OfferReconciliationService reconciliation = mock(OfferReconciliationService.class);
    private final OfferLifecycleMetrics metrics = mock(OfferLifecycleMetrics.class);
    private final SourceAdapterFactory sourceAdapterFactory = mock(SourceAdapterFactory.class);
    private final ReferenceDataMaintenanceService referenceData = mock(ReferenceDataMaintenanceService.class);
    private final OfferBackfillService backfill = mock(OfferBackfillService.class);
    private final OfferInsightsSnapshotService insightsSnapshots = mock(OfferInsightsSnapshotService.class);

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
        when(ingestion.recoverStaleRuns(any())).thenReturn(Mono.just(0));
        when(sourceAdapterFactory.enabledAdapters()).thenReturn(List.of());
        when(referenceData.refresh()).thenReturn(Mono.just(new ReferenceDataMaintenanceReport(20, 42, 8)));
        when(backfill.recomputeAll()).thenReturn(Mono.just(new OfferBackfillService.BackfillReport(0, 0, 0, 0)));
        when(insightsSnapshots.refresh()).thenReturn(Mono.empty());
        OfferLifecycleProperties properties = new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            dir.toString(),
            7,
            3,
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            200,
            Duration.ofMinutes(2)
        );
        service = new OfferLifecycleService(
            properties,
            locks,
            ingestion,
            reconciliation,
            metrics,
            sourceAdapterFactory,
            referenceData,
            backfill,
            insightsSnapshots
        );
    }

    private static ImportReport report() {
        return new ImportReport(3, 1, 1, Map.of(SourceTier.SEED, 1), 1, List.of(), Map.of());
    }

    private static ImportReport otherReport() {
        return new ImportReport(5, 2, 0, Map.of(SourceTier.SEED, 0), 0, List.of(), Map.of());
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
        verify(ingestion, never()).ingest(any(SourceAdapter.class));
        verify(ingestion, never()).ingest(any(SourceAdapter.class), anyString());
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
        verifyNoInteractions(ingestion, reconciliation, backfill, insightsSnapshots);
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
        verify(ingestion, never()).ingest(any(SourceAdapter.class));
        verify(ingestion, never()).ingest(any(SourceAdapter.class), anyString());
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
    }

    @Test
    void file_drop_and_configured_sources_are_ingested_in_order_then_reconciled_once() {
        SourceAdapter first = () -> Flux.empty();
        SourceAdapter second = () -> Flux.empty();
        ImportRunOutcome dropOutcome = new ImportRunOutcome(45L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        ImportReport firstReport = otherReport();
        ImportRunOutcome firstOutcome = new ImportRunOutcome(46L, ImportRunStatus.SUCCEEDED, 1, firstReport, null);
        ImportRunOutcome secondOutcome = new ImportRunOutcome(47L, ImportRunStatus.FAILED, 3, null, "bad feed");
        when(sourceAdapterFactory.enabledAdapters()).thenReturn(List.of(first, second));
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(dropOutcome));
        when(ingestion.ingest(first)).thenReturn(Mono.just(firstOutcome));
        when(ingestion.ingest(second)).thenReturn(Mono.just(secondOutcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(dropOutcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        InOrder order = inOrder(ingestion, reconciliation);
        order.verify(ingestion).ingest(any(SourceAdapter.class), eq("FILE_DROP_CSV"));
        order.verify(ingestion).ingest(first);
        order.verify(ingestion).ingest(second);
        order.verify(reconciliation).reconcile(NOW);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordIngestion("SUCCEEDED", dropOutcome.report());
        verify(metrics).recordIngestion("SUCCEEDED", firstReport);
        verify(metrics).recordIngestion(eq("FAILED"), isNull());
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
        assertThat(Files.exists(dir.resolve("offers.csv.ready"))).isFalse();
    }

    @Test
    void a_failing_configured_source_does_not_block_the_next_source_or_reconciliation() {
        SourceAdapter failing = () -> Flux.empty();
        SourceAdapter succeeding = () -> Flux.empty();
        ImportRunOutcome dropOutcome = new ImportRunOutcome(48L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        ImportReport okReport = otherReport();
        ImportRunOutcome okOutcome = new ImportRunOutcome(49L, ImportRunStatus.SUCCEEDED, 1, okReport, null);
        when(sourceAdapterFactory.enabledAdapters()).thenReturn(List.of(failing, succeeding));
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(dropOutcome));
        when(ingestion.ingest(failing)).thenReturn(Mono.error(new IllegalStateException("feed down")));
        when(ingestion.ingest(succeeding)).thenReturn(Mono.just(okOutcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(dropOutcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(ingestion).ingest(failing);
        verify(ingestion).ingest(succeeding);
        verify(metrics).recordIngestion(eq("FAILED"), isNull());
        verify(metrics).recordIngestion("SUCCEEDED", dropOutcome.report());
        verify(metrics).recordIngestion("SUCCEEDED", okReport);
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
        assertThat(Files.exists(dir.resolve("offers.csv.ready"))).isFalse();
    }

    @Test
    void reference_data_refresh_runs_before_sources() {
        ImportRunOutcome outcome = new ImportRunOutcome(51L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        InOrder order = inOrder(referenceData, locks, ingestion, reconciliation);
        order.verify(locks).tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY);
        order.verify(referenceData).refresh();
        order.verify(ingestion).ingest(any(SourceAdapter.class), eq("FILE_DROP_CSV"));
        order.verify(reconciliation).reconcile(NOW);
        order.verify(locks).release(handle);
    }

    @Test
    void reference_data_refresh_failure_does_not_block_ingestion_or_reconciliation() {
        ImportRunOutcome outcome = new ImportRunOutcome(52L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(referenceData.refresh()).thenReturn(Mono.error(new IllegalStateException("reference refresh boom")));
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestionRan()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(outcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));
        verify(referenceData).refresh();
        verify(ingestion).ingest(any(SourceAdapter.class), eq("FILE_DROP_CSV"));
        verify(reconciliation).reconcile(NOW);
        verify(locks).release(handle);
    }

    @Test
    void reference_data_refresh_is_not_called_when_the_lock_is_held() {
        when(locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)).thenReturn(Mono.empty());

        service.runOnce(NOW).block();

        verifyNoInteractions(referenceData);
    }

    @Test
    void an_empty_source_factory_keeps_file_drop_only_behavior() {
        ImportRunOutcome dropOutcome = new ImportRunOutcome(50L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(sourceAdapterFactory.enabledAdapters()).thenReturn(List.of());
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(dropOutcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(dropOutcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(ingestion).ingest(any(SourceAdapter.class), eq("FILE_DROP_CSV"));
        verify(ingestion, never()).ingest(any(SourceAdapter.class));
        verify(reconciliation).reconcile(NOW);
        verify(metrics).recordReconciliation(new ReconciliationReport(2, 1));
        verify(locks).release(handle);
    }

    @Test
    void backfill_runs_after_reconciliation_and_a_backfill_error_does_not_fail_the_pass() throws IOException {
        ImportRunOutcome outcome = new ImportRunOutcome(53L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));
        InOrder order = inOrder(reconciliation, backfill, locks);
        order.verify(reconciliation).reconcile(NOW);
        order.verify(backfill).recomputeAll();
        order.verify(locks).release(handle);

        Files.writeString(dir.resolve("offers.csv.ready"), "");
        when(backfill.recomputeAll()).thenReturn(Mono.error(new IllegalStateException("backfill boom")));

        LifecycleRunSummary afterBackfillError = service.runOnce(NOW).block();

        assertThat(afterBackfillError).isNotNull();
        assertThat(afterBackfillError.acquiredLock()).isTrue();
        assertThat(afterBackfillError.ingestionRan()).isTrue();
        assertThat(afterBackfillError.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));
        verify(backfill, times(2)).recomputeAll();
        verify(locks, times(2)).release(handle);
    }

    @Test
    void a_timed_out_configured_source_is_marked_failed_and_the_next_source_and_reconciliation_still_run() {
        SourceAdapter hanging = () -> Flux.empty();
        SourceAdapter succeeding = () -> Flux.empty();
        ImportRunOutcome dropOutcome = new ImportRunOutcome(60L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        ImportReport okReport = otherReport();
        ImportRunOutcome okOutcome = new ImportRunOutcome(61L, ImportRunStatus.SUCCEEDED, 1, okReport, null);
        when(sourceAdapterFactory.enabledAdapters()).thenReturn(List.of(hanging, succeeding));
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(dropOutcome));
        when(ingestion.ingest(hanging)).thenReturn(Mono.never());
        when(ingestion.ingest(succeeding)).thenReturn(Mono.just(okOutcome));
        OfferLifecycleProperties shortTimeout = new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            dir.toString(),
            7,
            3,
            Duration.ofSeconds(30),
            Duration.ofMillis(50),
            Duration.ofMinutes(10),
            200,
            Duration.ofMinutes(2)
        );
        OfferLifecycleService timeoutService = new OfferLifecycleService(
            shortTimeout,
            locks,
            ingestion,
            reconciliation,
            metrics,
            sourceAdapterFactory,
            referenceData,
            backfill,
            insightsSnapshots
        );

        LifecycleRunSummary summary = timeoutService.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.ingestion()).isEqualTo(dropOutcome);
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));

        verify(ingestion).ingest(hanging);
        verify(ingestion).ingest(succeeding);
        verify(metrics).recordIngestion(eq("FAILED"), isNull());
        verify(metrics).recordIngestion("SUCCEEDED", okReport);
        verify(reconciliation).reconcile(NOW);
        verify(locks).release(handle);
    }

    @Test
    void lifecycle_run_and_backfill_durations_are_recorded() {
        ImportRunOutcome outcome = new ImportRunOutcome(62L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        verify(metrics).recordRun(any(Duration.class));
        verify(metrics).recordBackfill(any(Duration.class));
    }

    @Test
    void a_held_lock_does_not_record_a_run_or_backfill_duration() {
        when(locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)).thenReturn(Mono.empty());

        service.runOnce(NOW).block();

        verify(metrics, never()).recordRun(any());
        verify(metrics, never()).recordBackfill(any());
        verify(insightsSnapshots, never()).refresh();
    }

    @Test
    void insights_snapshot_refresh_runs_after_backfill_in_a_successful_pass() {
        ImportRunOutcome outcome = new ImportRunOutcome(70L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        InOrder order = inOrder(reconciliation, backfill, insightsSnapshots);
        order.verify(reconciliation).reconcile(NOW);
        order.verify(backfill).recomputeAll();
        order.verify(insightsSnapshots).refresh();
    }

    @Test
    void insights_snapshot_refresh_runs_after_an_ingestion_error_with_reconciliation() {
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.error(new IllegalStateException("ingest boom")));

        assertThatThrownBy(() -> service.runOnce(NOW).block())
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("ingest boom");

        InOrder order = inOrder(reconciliation, backfill, insightsSnapshots);
        order.verify(reconciliation).reconcile(NOW);
        order.verify(backfill).recomputeAll();
        order.verify(insightsSnapshots).refresh();
    }

    @Test
    void an_insights_snapshot_refresh_error_is_logged_and_swallowed() {
        ImportRunOutcome outcome = new ImportRunOutcome(71L, ImportRunStatus.SUCCEEDED, 1, report(), null);
        when(ingestion.ingest(any(), anyString())).thenReturn(Mono.just(outcome));
        when(insightsSnapshots.refresh()).thenReturn(Mono.error(new IllegalStateException("snapshot store down")));

        LifecycleRunSummary summary = service.runOnce(NOW).block();

        assertThat(summary).isNotNull();
        assertThat(summary.acquiredLock()).isTrue();
        assertThat(summary.reconciliation()).isEqualTo(new ReconciliationReport(2, 1));
        verify(insightsSnapshots).refresh();
        verify(locks).release(handle);
    }
}

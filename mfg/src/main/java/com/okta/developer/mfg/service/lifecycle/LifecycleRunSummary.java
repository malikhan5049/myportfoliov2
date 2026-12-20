package com.okta.developer.mfg.service.lifecycle;

/**
 * What one scheduled lifecycle pass did: whether the scheduler lock was taken, whether a file-drop ingestion ran and
 * its outcome (null when skipped), and the reconciliation report. When the lock is held elsewhere, {@code
 * reconciliation} is an empty report and nothing was touched.
 */
public record LifecycleRunSummary(
    boolean acquiredLock,
    boolean ingestionRan,
    ImportRunOutcome ingestion,
    ReconciliationReport reconciliation
) {}

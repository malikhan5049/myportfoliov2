package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.domain.enumeration.ImportRunStatus;
import com.okta.developer.mfg.service.importer.ImportReport;

/**
 * Result of one ingestion invocation: the persisted run id, its final status, how many attempts it took, the import
 * report on success and the failure message on failure. {@code report} is null when the run failed.
 */
public record ImportRunOutcome(long runId, ImportRunStatus status, int attempts, ImportReport report, String errorMessage) {}

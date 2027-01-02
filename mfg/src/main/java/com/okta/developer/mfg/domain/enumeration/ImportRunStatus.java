package com.okta.developer.mfg.domain.enumeration;

/** Lifecycle state of one persisted offer ingestion run. */
public enum ImportRunStatus {
    RUNNING,
    SUCCEEDED,
    FAILED,
    ABANDONED,
}

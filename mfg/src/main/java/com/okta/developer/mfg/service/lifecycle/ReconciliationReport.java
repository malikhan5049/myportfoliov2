package com.okta.developer.mfg.service.lifecycle;

/** Outcome of one reconciliation pass: offers expired and withdrawn offers stamped. */
public record ReconciliationReport(int expired, int withdrawnStamped) {}

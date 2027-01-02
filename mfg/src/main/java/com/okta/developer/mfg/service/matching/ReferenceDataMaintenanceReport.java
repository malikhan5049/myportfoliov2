package com.okta.developer.mfg.service.matching;

/** Counts of the reference rows refreshed by one maintenance pass. */
public record ReferenceDataMaintenanceReport(int brands, int aliases, int boundaries) {}

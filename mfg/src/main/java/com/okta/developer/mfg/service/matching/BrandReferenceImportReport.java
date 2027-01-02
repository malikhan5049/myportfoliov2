package com.okta.developer.mfg.service.matching;

/** Counts of the brand reference rows upserted by a bundled import. */
public record BrandReferenceImportReport(int brands, int aliases) {}

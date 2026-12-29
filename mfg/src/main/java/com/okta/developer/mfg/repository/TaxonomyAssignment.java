package com.okta.developer.mfg.repository;

import java.math.BigDecimal;

/**
 * One taxonomy term assigned to an offer. {@code derivedBy} is {@code SOURCE}, {@code RULES} or
 * {@code BACKFILL}; the classifier emits {@code RULES}.
 */
public record TaxonomyAssignment(String termCode, BigDecimal confidence, String derivedBy, int taxonomyVersion, boolean primary) {}

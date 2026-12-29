package com.okta.developer.mfg.repository;

/** One normalised search term extracted from an offer for business matching. */
public record OfferMatchTermRow(String termNorm, String termType, int weight, String sourceField) {}

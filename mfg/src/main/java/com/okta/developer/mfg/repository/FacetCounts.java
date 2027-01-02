package com.okta.developer.mfg.repository;

import java.util.List;

/** Facet counts for a search, split by taxonomy domain and offer type. */
public record FacetCounts(List<FacetEntry> domain, List<FacetEntry> offerType) {}

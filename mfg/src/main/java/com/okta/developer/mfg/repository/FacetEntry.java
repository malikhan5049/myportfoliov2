package com.okta.developer.mfg.repository;

/** One facet bucket: a term code and the number of matching offers. */
public record FacetEntry(String code, long count) {}

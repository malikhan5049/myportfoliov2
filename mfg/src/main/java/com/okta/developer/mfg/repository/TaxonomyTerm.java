package com.okta.developer.mfg.repository;

/** One row of the v1 taxonomy catalogue: a DOMAIN or OFFER_TYPE term. */
public record TaxonomyTerm(String code, String dimension, String parentCode, String labelEn, String labelAr, int sortOrder, boolean active) {}

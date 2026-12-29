package com.okta.developer.mfg.repository;

import java.math.BigDecimal;

/** One taxonomy term assigned to an offer in a given dimension; populated by later taxonomy tasks. */
public record OfferCategoryTerm(String code, String dimension, BigDecimal confidence, boolean isPrimary) {}

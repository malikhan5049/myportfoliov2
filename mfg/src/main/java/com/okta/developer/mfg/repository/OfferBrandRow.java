package com.okta.developer.mfg.repository;

import java.math.BigDecimal;

/** One brand attached to an offer, with the evidence and confidence the matcher recorded. */
public record OfferBrandRow(String brandKey, String evidence, BigDecimal confidence) {}

package com.okta.developer.mfg.repository;

/** One issuer row of the global insights aggregate: counted offers and distinct linked card products. */
public record BankInsightRow(String issuer, long offerCount, long cardCount) {}

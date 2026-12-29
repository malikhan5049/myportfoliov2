package com.okta.developer.mfg.repository;

/** One normalised brand alias used to match raw merchant or place names to a registry brand. */
public record BrandAliasRow(String brandKey, String aliasNorm, String locale, String matchType, int priority) {}

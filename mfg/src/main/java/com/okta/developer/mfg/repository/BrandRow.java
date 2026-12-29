package com.okta.developer.mfg.repository;

/** One canonical brand of the brand registry. */
public record BrandRow(String brandKey, String canonicalNameEn, String canonicalNameAr, String categoryCode, boolean active) {}

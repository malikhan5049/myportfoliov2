package com.okta.developer.mfg.repository;

/**
 * One store group of the global insights aggregate: canonical brand key when present, otherwise the merchant row,
 * represented by the lowest merchant id in the group and canonical brand names when available.
 */
public record StoreInsightRow(Long merchantId, String merchantSlug, String brandKey, String nameEn, String nameAr, long offerCount) {}

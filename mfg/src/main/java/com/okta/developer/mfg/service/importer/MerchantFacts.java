package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;

/**
 * The merchant columns a seed row carries, gathered into the input of {@link BranchRegistryService#upsertMerchant}.
 * Values are already trimmed by the caller; a blank optional value is {@code null} rather than an empty string.
 */
public record MerchantFacts(
    String slug,
    String nameEn,
    String nameAr,
    OfferCategory category,
    String phone,
    String website,
    String appUrl
) {}

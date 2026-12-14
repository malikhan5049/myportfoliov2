package com.okta.developer.mfg.service.importer;

import java.time.Instant;

/**
 * The branch columns a seed row carries, gathered into the input of {@link BranchRegistryService#upsertBranch}.
 * Latitude, longitude and city are required: a branch that cannot be placed cannot serve a radius search.
 */
public record BranchFacts(
    Long merchantId,
    String city,
    String addressEn,
    String addressAr,
    Double latitude,
    Double longitude,
    String placeId,
    String hours,
    Instant verifiedAt
) {}

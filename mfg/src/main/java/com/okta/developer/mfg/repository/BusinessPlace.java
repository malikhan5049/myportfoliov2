package com.okta.developer.mfg.repository;

/**
 * One nearby business place row used by business matching. {@code branchId} is set only for rows linked to an
 * internal branch; {@code distanceMetres} is populated by proximity queries and is null when the row is read by key.
 */
public record BusinessPlace(
    Long id,
    Long branchId,
    String osmType,
    Long osmId,
    String nameEn,
    String nameAr,
    String normalizedName,
    String brandKey,
    String categoryCode,
    String websiteHost,
    String addressText,
    String cityKey,
    Double latitude,
    Double longitude,
    String source,
    Double distanceMetres
) {}

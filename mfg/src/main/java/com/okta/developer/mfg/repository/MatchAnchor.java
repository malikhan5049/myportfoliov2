package com.okta.developer.mfg.repository;

/** The business place or city an offer was anchored to by nearby business matching. */
public record MatchAnchor(
    String type,
    Long businessPlaceId,
    String nameEn,
    String nameAr,
    Double latitude,
    Double longitude,
    String source
) {}

package com.okta.developer.mfg.repository;

/** One raw place returned by the OpenStreetMap overlays provider before it is matched or persisted. */
public record OsmPlaceRow(
    String osmType,
    Long osmId,
    String name,
    String nameEn,
    String nameAr,
    String website,
    String addressText,
    String categoryCode,
    double latitude,
    double longitude
) {}

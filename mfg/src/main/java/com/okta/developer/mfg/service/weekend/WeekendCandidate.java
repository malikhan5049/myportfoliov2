package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.repository.OfferSummary;
import java.math.BigDecimal;

/**
 * One classified, window-valid live offer with its computed pricing and location, ready for plan generation. The
 * generator is pure and reads only these fields, so unit tests can build candidates without Spring or a database.
 */
public record WeekendCandidate(
    OfferSummary offer,
    WeekendCategory category,
    BigDecimal estimatedCost,
    BigDecimal estimatedSaving,
    String currency,
    boolean expiresDuringWindow,
    double latitude,
    double longitude,
    Integer distanceFromUserMetres
) {}

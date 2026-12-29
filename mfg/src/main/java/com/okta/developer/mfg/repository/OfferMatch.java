package com.okta.developer.mfg.repository;

import java.math.BigDecimal;

/** How an offer matched the query: its method, reason, confidence, restriction and anchor. */
public record OfferMatch(
    String method,
    String reasonCode,
    BigDecimal confidence,
    String restriction,
    String restrictionMatch,
    MatchAnchor anchor,
    Integer distanceMetres
) {}

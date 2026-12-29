package com.okta.developer.mfg.repository;

import java.util.List;

/** Global aggregate over the canonical servable-active offers, without follow-up queries. */
public record OfferInsightsAggregate(
    long totalOffers,
    List<BankInsightRow> banks,
    List<StoreInsightRow> stores,
    List<FacetEntry> categories,
    List<FacetEntry> offerTypes
) {}

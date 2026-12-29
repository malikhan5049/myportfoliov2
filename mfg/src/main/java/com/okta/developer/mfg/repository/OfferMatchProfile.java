package com.okta.developer.mfg.repository;

import java.util.List;

/** The matching inputs of one offer: its brand, category, merchant website host and normalised terms. */
public record OfferMatchProfile(
    Long offerId,
    String brandKey,
    String brandCategoryCode,
    String merchantWebsiteHost,
    List<OfferMatchTermRow> terms
) {}

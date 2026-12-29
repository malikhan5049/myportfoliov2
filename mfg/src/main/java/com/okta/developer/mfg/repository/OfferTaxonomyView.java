package com.okta.developer.mfg.repository;

import java.util.List;

/**
 * The taxonomy assigned to one offer: root-to-leaf domain code paths, the DOMAIN terms themselves and the
 * OFFER_TYPE codes. An offer without taxonomy rows exposes the empty view.
 */
public record OfferTaxonomyView(List<List<String>> categoryPaths, List<OfferCategoryTerm> categoryTerms, List<String> offerTypes) {
    public static OfferTaxonomyView empty() {
        return new OfferTaxonomyView(List.of(), List.of(), List.of());
    }
}

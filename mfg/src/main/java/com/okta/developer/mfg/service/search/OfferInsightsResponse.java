package com.okta.developer.mfg.service.search;

import java.time.Instant;
import java.util.List;

/** Global offer insights over all servable-active offers, independent of location, filters and pagination. */
public record OfferInsightsResponse(
    String scope,
    Instant asOf,
    long totalOffers,
    long totalStores,
    long totalIssuers,
    List<BankInsight> banks,
    List<StoreInsight> stores,
    List<TermInsight> categories,
    List<TermInsight> offerTypes
) {
    public record BankInsight(String issuer, long offerCount, long cardCount) {}

    public record StoreInsight(Long merchantId, String merchantSlug, String brandKey, String nameEn, String nameAr, long offerCount) {}

    public record TermInsight(String code, long offerCount) {}
}

package com.okta.developer.mfg.repository;

/**
 * Minimal projection used by the outbound redirect endpoint: the offer's URLs and affiliate metadata plus the
 * merchant slug. Affiliate destinations are never exposed through the public {@code OfferDetail} JSON.
 */
public record OfferRedirectTarget(
    Long id,
    String offerKey,
    String sourceUrl,
    String deepLink,
    String affiliateMerchant,
    String affiliateProgram,
    String affiliateDestinationUrl,
    String merchantSlug
) {}

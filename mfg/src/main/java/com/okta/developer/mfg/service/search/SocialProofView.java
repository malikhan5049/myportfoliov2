package com.okta.developer.mfg.service.search;

/**
 * Public aggregate social proof for one offer. Below the k-threshold {@code distinctSavers} is {@code null} so a
 * low count is never exposed; {@code demoData} marks SEED offers whose activity is not real.
 */
public record SocialProofView(Long offerId, Long distinctSavers, Integer threshold, boolean visible, boolean demoData) {}

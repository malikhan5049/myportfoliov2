package com.okta.developer.mfg.service.browse;

/**
 * The public card-product catalogue view: display fields only. No PAN, holder, user link or rule data is exposed.
 * {@code nameAr} is null because the card_product table stores a single name column.
 */
public record CardProductView(
    Long id,
    String issuer,
    String nameEn,
    String nameAr,
    String network,
    String type,
    String tier,
    String imageUrl
) {}

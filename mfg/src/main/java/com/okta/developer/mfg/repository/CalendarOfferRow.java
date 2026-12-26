package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One servable offer row of the calendar month query, with the nearest eligible branch distance (null for an
 * {@code ONLINE} offer) and the primary eligibility rule text.
 */
public record CalendarOfferRow(
    Long id,
    String offerKey,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    OfferCategory category,
    OfferChannel channel,
    BigDecimal price,
    BigDecimal originalPrice,
    String currency,
    String merchantNameEn,
    String merchantNameAr,
    String branchCity,
    String eligibilityTextEn,
    String eligibilityTextAr,
    String sourceUrl,
    Instant lastVerifiedAt,
    OfferConfidence confidence,
    Long branchId,
    Double distanceMetres
) {}

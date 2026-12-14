package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One row of a nearby search result. A branch-specific or merchant-wide offer carries the branch it resolved
 * through and its distance; an online-only entry carries null for {@code branchId}, {@code branchAddressEn},
 * {@code branchCity} and {@code distanceMetres}, because it has no place to be near.
 *
 * <p>Eligibility rules are deliberately absent: the filter is applied in SQL and the detail view loads the rules
 * per offer.
 */
public record OfferSummary(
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
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    Long branchId,
    String branchAddressEn,
    String branchCity,
    Double distanceMetres,
    String sourceUrl,
    Instant lastVerifiedAt,
    OfferConfidence confidence,
    String deepLink
) {}

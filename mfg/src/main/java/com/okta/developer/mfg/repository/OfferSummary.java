package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * One row of a nearby or online search result. A branch-specific or merchant-wide offer carries the branch it
 * resolved through and its distance; an online-only entry carries null for {@code branchId},
 * {@code branchAddressEn}, {@code branchCity}, {@code distanceMetres}, {@code branchLatitude} and
 * {@code branchLongitude}, because it has no place to be near.
 *
 * <p>The primary eligibility rule (CARD before PROGRAMME before NONE, lowest id) is flattened onto the row so a
 * browse card can show its unlock kind and text without a second query. {@code validFrom}/{@code validTo} are the
 * stored window bounds spanned by the offer's windows, null when the offer has no window.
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
    OfferCondition condition,
    BigDecimal price,
    BigDecimal originalPrice,
    String currency,
    String flyerUrl,
    Integer flyerPages,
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
    String deepLink,
    EligibilityKind eligibilityKind,
    String eligibilityTextEn,
    String eligibilityTextAr,
    LocalDate validFrom,
    LocalDate validTo,
    Double branchLatitude,
    Double branchLongitude,
    String promoCode,
    OfferBenefitType benefitType,
    BigDecimal benefitValue,
    String countryCode,
    String marketScope,
    String cityKey,
    String sourceName,
    String sourceLicense,
    String sourceAttributionUrl,
    Integer sourcePriority,
    String dedupeKey,
    Instant lastObservedAt,
    String sourceId,
    List<List<String>> categoryPaths,
    List<OfferCategoryTerm> categoryTerms,
    List<String> offerTypes,
    String brandKey,
    OfferMatch match,
    String anchorType,
    String affiliateProgram,
    boolean affiliateDisclosure
) {}

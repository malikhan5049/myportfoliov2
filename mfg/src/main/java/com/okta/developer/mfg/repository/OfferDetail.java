package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The consumer-facing detail of one servable offer: CORE + ACTIVE + not expired. Eligibility rules and windows are
 * loaded inline so a detail screen needs no follow-up request.
 *
 * <p>Lives in the persistence package alongside {@code OfferSummary} and {@code NearbyQuery}: the ArchUnit layering
 * rule forbids repository from depending on service, and the detail repository returns this record.
 */
public record OfferDetail(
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
    String sourceUrl,
    Instant lastVerifiedAt,
    String deepLink,
    OfferConfidence confidence,
    Long merchantId,
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    String merchantWebsite,
    String merchantPhone,
    String merchantAppUrl,
    String merchantLogoUrl,
    Long branchId,
    String branchCity,
    String branchAddressEn,
    String branchAddressAr,
    String branchHours,
    Double branchLatitude,
    Double branchLongitude,
    List<EligibilityRuleView> eligibility,
    List<OfferWindowView> windows,
    String promoCode,
    OfferBenefitType benefitType,
    BigDecimal benefitValue,
    String countryCode,
    String marketScope,
    String cityKey,
    String sourceName,
    String sourceLicense,
    String sourceAttributionUrl,
    Instant lastObservedAt,
    List<List<String>> categoryPaths,
    List<OfferCategoryTerm> categoryTerms,
    List<String> offerTypes,
    String brandKey,
    OfferMatch match,
    String anchorType,
    Double distanceMetres,
    String affiliateProgram,
    boolean affiliateDisclosure
) {}

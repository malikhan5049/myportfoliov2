package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;

/** Raw offer facts the match-term extractor derives brands and normalised terms from. */
public record MatchDerivationInput(
    Long offerId,
    Long merchantId,
    OfferCategory category,
    OfferChannel channel,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    String promoCode,
    OfferBenefitType benefitType,
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    String merchantWebsite,
    String countryCode,
    String cityKey
) {}

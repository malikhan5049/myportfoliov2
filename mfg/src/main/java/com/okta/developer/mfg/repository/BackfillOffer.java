package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One stale offer row plus the stored children the backfill needs to recompute its dedupe fingerprint, taxonomy and
 * match derivation: the owning merchant's identity, the offer's first eligibility kind and card-scope fingerprint
 * (derived from {@code eligibility_rule} and its card product) and the span/earliest schedule of its
 * {@code offer_window} rows.
 */
public record BackfillOffer(
    Long id,
    Long merchantId,
    String sourceId,
    String offerKey,
    OfferCategory category,
    OfferChannel channel,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    OfferBenefitType benefitType,
    BigDecimal benefitValue,
    String promoCode,
    EligibilityKind eligibilityKind,
    String countryCode,
    String marketScope,
    String cityKey,
    LocalDate validFrom,
    LocalDate validTo,
    String daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String cardFingerprint,
    boolean hasCardProduct,
    boolean hasProgramme,
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    String merchantWebsite,
    Integer taxonomyVersion,
    String dedupeKeyV2,
    Integer matchDerivedVersion
) {}

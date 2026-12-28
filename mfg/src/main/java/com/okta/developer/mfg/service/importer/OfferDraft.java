package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * One validated offer row, typed, in `offers.csv` column order. An empty cell becomes {@code null} (or an empty
 * list) rather than {@code ""}, so an absent Arabic column cannot masquerade as a translation.
 */
public record OfferDraft(
    String offerKey,
    SourceTier sourceTier,
    DatasetTier datasetTier,
    URI sourceUrl,
    LocalDate lastVerifiedAt,
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    OfferCategory category,
    OfferChannel channel,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    OfferCondition condition,
    BigDecimal priceSar,
    BigDecimal originalPriceSar,
    String flyerUrl,
    Integer flyerPages,
    String city,
    String addressEn,
    String addressAr,
    Double latitude,
    Double longitude,
    String phone,
    String website,
    String appUrl,
    String deepLink,
    EligibilityKind eligibilityKind,
    List<String> cardKeys,
    List<String> cardIssuers,
    List<String> cardNetworks,
    List<String> cardTypes,
    String programmeKey,
    String eligibilityTextEn,
    String eligibilityTextAr,
    LocalDate validFrom,
    LocalDate validTo,
    List<String> daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String timezone,
    OfferConfidence confidence,
    String notes,
    String currency,
    String countryCode,
    String marketScope,
    String promoCode,
    OfferBenefitType benefitType,
    BigDecimal benefitValue
) {
    /**
     * Legacy 44-column CSV constructor: the source/market and benefit columns stay {@code null} for callers that
     * predate them.
     */
    public OfferDraft(
        String offerKey,
        SourceTier sourceTier,
        DatasetTier datasetTier,
        URI sourceUrl,
        LocalDate lastVerifiedAt,
        String merchantSlug,
        String merchantNameEn,
        String merchantNameAr,
        OfferCategory category,
        OfferChannel channel,
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        OfferCondition condition,
        BigDecimal priceSar,
        BigDecimal originalPriceSar,
        String flyerUrl,
        Integer flyerPages,
        String city,
        String addressEn,
        String addressAr,
        Double latitude,
        Double longitude,
        String phone,
        String website,
        String appUrl,
        String deepLink,
        EligibilityKind eligibilityKind,
        List<String> cardKeys,
        List<String> cardIssuers,
        List<String> cardNetworks,
        List<String> cardTypes,
        String programmeKey,
        String eligibilityTextEn,
        String eligibilityTextAr,
        LocalDate validFrom,
        LocalDate validTo,
        List<String> daysOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        String timezone,
        OfferConfidence confidence,
        String notes
    ) {
        this(
            offerKey,
            sourceTier,
            datasetTier,
            sourceUrl,
            lastVerifiedAt,
            merchantSlug,
            merchantNameEn,
            merchantNameAr,
            category,
            channel,
            titleEn,
            titleAr,
            summaryEn,
            summaryAr,
            condition,
            priceSar,
            originalPriceSar,
            flyerUrl,
            flyerPages,
            city,
            addressEn,
            addressAr,
            latitude,
            longitude,
            phone,
            website,
            appUrl,
            deepLink,
            eligibilityKind,
            cardKeys,
            cardIssuers,
            cardNetworks,
            cardTypes,
            programmeKey,
            eligibilityTextEn,
            eligibilityTextAr,
            validFrom,
            validTo,
            daysOfWeek,
            startTime,
            endTime,
            timezone,
            confidence,
            notes,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }
}
